'use strict';

const test = require('node:test');
const assert = require('node:assert/strict');
const { detectReportRequest } = require('../src/report-intent');
const { periodBounds, calculateBalance, calculateCashFlow, formatReport } = require('../src/reports');
const { createBotHandler } = require('../src/bot');

test('perintah dan pertanyaan laporan terdeteksi tanpa menangkap kalimat transaksi', () => {
  for (const [text, expected] of [
    ['/saldo', 'saldo'], ['/saldo@genggam_bot', 'saldo'],
    ['Saldo aku berapa?', 'saldo'], ['berapa sisa saldo saya sekarang', 'saldo'],
    ['cek total saldo dong', 'saldo'], ['/harian', 'harian'],
    ['laporan harian', 'harian'], ['pengeluaran hari ini berapa?', 'harian'],
    ['cek pemasukan aku hari ini', 'harian'], ['ringkasan arus kas hari ini', 'harian'],
    ['/bulanan', 'bulanan'], ['rekap bulanan', 'bulanan'],
    ['total belanja saya bulan ini berapa?', 'bulanan'], ['bulan ini transaksi aku berapa', 'bulanan'],
  ]) assert.equal(detectReportRequest(text), expected, text);

  for (const text of [
    'Beli makan 10rb', 'Hari ini aku belanja 10rb buat makan', 'Beli saldo pulsa 25rb',
    'Pengeluaran hari ini beli kopi 15rb', 'Transfer BCA ke Cash 50rb', 'Bulan ini dapat gaji 5jt',
    '/akun', '/riwayat',
  ]) assert.equal(detectReportRequest(text), null, text);
});

test('batas harian dan bulanan memakai Asia/Jakarta termasuk pergantian tahun', () => {
  const daily = periodBounds('harian', new Date('2026-01-31T17:00:00Z')); // 2026-02-01 00:00 WIB
  assert.equal(daily.start.toISOString(), '2026-01-31T17:00:00.000Z');
  assert.equal(daily.end.toISOString(), '2026-02-01T17:00:00.000Z');
  const monthly = periodBounds('bulanan', new Date('2026-12-31T17:30:00Z')); // 2027-01-01 00:30 WIB
  assert.equal(monthly.start.toISOString(), '2026-12-31T17:00:00.000Z');
  assert.equal(monthly.end.toISOString(), '2027-01-31T17:00:00.000Z');
  assert.match(monthly.label, /Januari 2027 WIB/);
  assert.equal(periodBounds('bulanan', new Date('2028-02-10T05:00:00Z')).end.toISOString(), '2028-02-29T17:00:00.000Z');
});

test('rumus saldo identik dengan Android termasuk arsip, transfer, saldo negatif, dan presisi Long', () => {
  const wallets = [
    { id: 'cash', name: 'Cash', type: 'cash', active: true, openingBalance: 100_000n },
    { id: 'bca', name: 'BCA', type: 'bank', active: true, openingBalance: 9_007_199_254_740_993n },
    { id: 'ovo', name: 'OVO', type: 'ewallet', active: false, openingBalance: 50_000n },
  ];
  const balance = calculateBalance(wallets, [
    { type: 'transfer', walletId: 'bca', destinationWalletId: 'cash', amount: 25_000n },
    { type: 'expense', walletId: 'ovo', amount: 80_000n },
    { type: 'income', walletId: 'bca', amount: 1n },
  ]);
  assert.equal(balance.cash, 125_000n);
  assert.equal(balance.digital, 9_007_199_254_740_993n + 1n - 25_000n - 30_000n);
  assert.equal(balance.total, 9_007_199_254_810_994n);
  assert.match(formatReport('saldo', balance).join('\n'), /OVO \(arsip\): -Rp 30\.000/);
  assert.throws(() => calculateBalance([wallets[0]], [{ type: 'income', walletId: 'cash', amount: 9_223_372_036_854_775_807n }]), RangeError);
  assert.throws(() => calculateBalance([wallets[0]], [{ type: 'transfer', walletId: 'cash', destinationWalletId: 'bca', amount: 1n }]));
});

test('arus kas mengabaikan transfer dan memformat kategori serta halaman panjang', () => {
  const report = calculateCashFlow([
    { type: 'income', amount: 500_000n, categoryId: 'salary' },
    { type: 'expense', amount: 120_000n, categoryId: 'food' },
    { type: 'expense', amount: 80_000n, categoryId: 'custom_coffee' },
    { type: 'expense', amount: 30_000n, categoryId: 'custom_missing' },
    { type: 'transfer', amount: 999_000n, categoryId: '' },
  ], new Map([['custom_coffee', 'Kopi']]));
  assert.deepEqual(report, {
    income: 500_000n, expense: 230_000n, difference: 270_000n, count: 4,
    categories: [{ name: 'Makan', amount: 120_000n }, { name: 'Kopi', amount: 80_000n }, { name: 'Kategori tidak tersedia', amount: 30_000n }],
  });
  const text = formatReport('harian', { ...report, label: '1 Februari 2026 WIB' })[0];
  assert.match(text, /Pemasukan: Rp 500\.000\nPengeluaran: Rp 230\.000\nSelisih: Rp 270\.000\nJumlah transaksi \(tanpa transfer\): 4/);
  const pages = formatReport('harian', { ...report, label: '1 Februari 2026 WIB',
    categories: Array.from({ length: 180 }, (_, i) => ({ name: `Kategori ${i}`, amount: 1_000n })) });
  assert.ok(pages.length > 1 && pages.every((page) => page.length <= 4000));
});

test('pertanyaan laporan bekerja di mode hanya baca tanpa membuka draf', async () => {
  const sent = [];
  const calls = [];
  const chat = { id: 101, type: 'private' };
  const bot = createBotHandler({
    telegram: { async sendMessage(_id, text) { sent.push(text); } },
    allowedChatIds: new Set(['101']),
    accountService: {
      writesEnabled: false,
      async readAccount() { return { uid: 'u1', displayName: 'A', wallets: [] }; },
      async report(kind, _chat, _from, now) {
        calls.push([kind, now.toISOString()]);
        return { cash: 0n, digital: 0n, total: 0n, rows: [] };
      },
      async openDraft() { throw new Error('Pertanyaan tidak boleh membuat draf'); },
    },
  });
  await bot.handleUpdate({ update_id: 1, message: { message_id: 1, chat, from: { id: 101 }, date: 1769878800, text: 'Saldo aku berapa?' } });
  assert.deepEqual(calls, [['saldo', '2026-01-31T17:00:00.000Z']]);
  assert.match(sent[0], /Total saldo: Rp 0/);
});
