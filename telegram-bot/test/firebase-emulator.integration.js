'use strict';

const test = require('node:test');
const assert = require('node:assert/strict');
const { randomUUID } = require('node:crypto');
const { Timestamp } = require('firebase-admin/firestore');
const { createFirebaseClients, createAccountService } = require('../src/firebase-service');
const { createBotHandler } = require('../src/bot');
const { createLedger } = require('../src/ledger');

const chat = (id) => ({ id, type: 'private' });

test('Auth + Firestore Emulator: isolasi akun, pencabutan akses, dan penyimpanan', { timeout: 60000 }, async (t) => {
  // Never initialize a production client from this integration suite.
  assert.equal(process.env.FIREBASE_MODE ?? 'emulator', 'emulator');
  const firebase = createFirebaseClients();
  const { auth, firestore } = firebase;
  const cleanup = [];
  t.after(async () => {
    try { await Promise.all(cleanup.map((fn) => fn())); } finally { await firebase.close(); }
  });
  async function seed(name, role, sources = []) {
    const uid = randomUUID();
    const email = `${uid}@example.test`;
    const imported = await auth.importUsers([{ uid, email, emailVerified: true,
      providerData: [{ uid, email, providerId: 'google.com' }] }]);
    assert.equal(imported.successCount, 1);
    cleanup.push(() => auth.deleteUser(uid));
    const allow = firestore.doc(`allowed_accounts/${email}`);
    const owner = firestore.doc(`users/${uid}`);
    const fixtures = [[owner, { displayName: name, currency: 'IDR', onboardingCompleted: true, createdAt: Timestamp.now() }]];
    if (role) fixtures.push([allow, { role, enabled: true }]);
    for (const [id, type, active] of sources) {
      fixtures.push([owner.collection('wallets').doc(id), { providerId: id, type, active, openingBalance: 0, createdAt: Timestamp.now() }]);
    }
    for (const [ref, data] of fixtures) { await ref.set(data); cleanup.push(() => ref.delete()); }
    return { uid, owner, allow };
  }
  const a = await seed('Pengguna A', 'user', [['bca', 'bank', true], ['cash', 'cash', true], ['ovo', 'ewallet', false]]);
  const b = await seed('Admin B', 'admin', [['gopay', 'ewallet', true]]);
  const c = await seed('Tidak terdaftar', null);
  for (const [path, data] of [
    [`partner_admin_links/${a.uid}`, { adminUid: b.uid, enabled: true }],
    [`admin_partner_links/${b.uid}`, { partnerUid: a.uid, enabled: true }],
  ]) {
    const ref = firestore.doc(path);
    await ref.set(data);
    cleanup.push(() => ref.delete());
  }
  const mapping = new Map([['101', a.uid], ['102', b.uid], ['103', c.uid], ['104', randomUUID()]]);
  let clock = Date.now();
  const newAccountService = () => createAccountService({
    auth, firestore, chatUidMap: mapping, writesEnabled: firebase.writesEnabled, now: () => clock,
  });
  let accountService = newAccountService();
  const readOnlyService = createAccountService({ auth, firestore, chatUidMap: mapping });
  assert.equal((await readOnlyService.readAccount(chat(101), { id: 101 }, true)).displayName, 'Pengguna A');
  assert.equal(await readOnlyService.readAccount(chat(101), { id: 102 }, true), null);
  assert.deepEqual(await readOnlyService.openDraft(chat(101), { id: 101 }, 501, {}), { outcome: 'read_only' });
  const output = [];
  const telegram = {
    async sendMessage(id, text, extra) { output.push({ id, text, extra }); },
    async editMessageText(id, messageId, text, extra) { output.push({ id, text, extra }); },
    async answerCallbackQuery(id, text) { output.push({ id, text }); },
  };
  const newBot = () => createBotHandler({ telegram, accountService, allowedChatIds: new Set(mapping.keys()) });
  let { handleUpdate } = newBot();
  let seq = 0;
  const date = Date.parse('2026-01-31T18:00:00Z') / 1000;
  async function msg(id, text, from = id, messageId = seq + 1) {
    const update_id = ++seq;
    await handleUpdate({ update_id, message: { message_id: messageId, date, chat: chat(id), from: { id: from }, text } });
    return output.at(-1);
  }
  async function tap(id, data) {
    await handleUpdate({ update_id: ++seq, callback_query: { id: String(seq), data, from: { id }, message: { message_id: 999, chat: chat(id) } } });
    return output.at(-1);
  }
  const buttons = ({ extra }) => extra.reply_markup.inline_keyboard.flat();
  const deny = /Akses tidak tersedia/;
  for (const name of ['telegram_drafts', 'transactions', 'telegramTransactionReceipts']) {
    cleanup.push(async () => { const rows = await a.owner.collection(name).get(); await Promise.all(rows.docs.map((row) => row.ref.delete())); });
  }

  assert.match((await msg(101, '/akun')).text, /Pengguna A/);
  assert.match((await msg(102, `/akun ${a.uid}`)).text, /Admin B/);
  const own = (await msg(101, '/dompet')).text;
  assert.match(own, /BCA[\s\S]*Arsip:[\s\S]*OVO/);
  assert.doesNotMatch(own, /GoPay/);
  const admin = (await msg(102, `/dompet ${a.uid}`)).text;
  assert.match(admin, /GoPay/);
  assert.doesNotMatch(admin, /BCA|OVO/);
  assert.match((await msg(103, '/dompet')).text, deny);
  assert.match((await msg(104, '/akun')).text, deny);
  const count = output.length;
  await msg(101, '/dompet', 102);
  await msg(105, '/dompet');
  assert.equal(output.length, count);

  const first = buttons(await msg(101, 'Beli makan 10rb'));
  assert.deepEqual(first.map((item) => item.text), ['BCA', 'Cash', 'Batal']);
  const pickBca = first[0].callback_data;
  assert.match((await tap(102, pickBca.replace(/:bca$/, ':gopay'))).text, /tidak ditemukan/);
  assert.match((await tap(101, pickBca.replace(/:bca$/, ':gopay'))).text, /bukan milik/);
  const confirm = buttons(await tap(101, pickBca))[0].callback_data;
  await a.owner.collection('wallets').doc('bca').update({ active: false });
  assert.match((await tap(101, confirm)).text, /tidak aktif/);
  const transactions = a.owner.collection('transactions');
  const drafts = a.owner.collection('telegram_drafts');
  assert.equal((await transactions.get()).size, 0);

  async function prepare(text, id) {
    const pick = buttons(await msg(101, text, 101, id)).find((item) => item.text === 'Cash').callback_data;
    return buttons(await tap(101, pick)).find((item) => item.text === 'Simpan').callback_data;
  }
  const save = await prepare('Beli bensin 25rb', 501);
  for (const action of ['save', 'wallet', 'cancel']) {
    assert.deepEqual(await readOnlyService.act(chat(101), { id: 101 }, 'tg_101_501', action, 'cash'), { outcome: 'read_only' });
  }
  assert.equal((await transactions.get()).size, 0);
  assert.equal((await drafts.get()).size, 0);
  // Two distinct updates for the same save button must commit exactly once.
  const beforeSave = output.length;
  await Promise.all([tap(101, save), tap(101, save)]);
  assert.ok(output.slice(beforeSave).some(({ text }) => text === 'Transaksi tersimpan.'));
  assert.ok(output.slice(beforeSave).some(({ text }) => text === 'Transaksi ini sudah tersimpan.'));
  assert.equal((await transactions.get()).size, 1);
  accountService = newAccountService();
  handleUpdate = newBot().handleUpdate;
  assert.match((await tap(101, save)).text, /sudah tersimpan/);
  assert.match((await msg(101, 'Beli bensin 25rb', 101, 501)).text, /sudah tersimpan/);
  const second = await prepare('Beli bensin 25rb', 502);
  await tap(101, second);
  const income = await prepare('Kemarin dapat gaji 100rb', 503);
  await tap(101, income);

  const cancelled = await prepare('Beli roti 12rb', 504);
  assert.match((await tap(101, cancelled.replace('save:', 'cancel:'))).text, /dibatalkan/);
  assert.equal((await drafts.get()).size, 0);
  handleUpdate = newBot().handleUpdate;
  assert.match((await tap(101, cancelled)).text, /dibatalkan/);
  assert.match((await msg(101, 'Beli roti 12rb', 101, 504)).text, /dibatalkan/);

  // A restart drops unsaved drafts; legacy Firestore drafts are not resumed.
  const stale = await prepare('Beli kopi 10rb', 506);
  accountService = newAccountService();
  handleUpdate = newBot().handleUpdate;
  assert.match((await tap(101, stale)).text, /tidak ditemukan/);
  assert.match((await tap(101, 'wallet:tg_101_506:cash')).text, /tidak ditemukan/);
  assert.equal((await drafts.get()).size, 0);

  const legacy = drafts.doc('tg_101_506');
  await legacy.create({ chatId: '101', status: 'pending', walletId: 'cash', expiresAt: Timestamp.fromMillis(clock + 60000) });
  assert.match((await tap(101, stale)).text, /tidak ditemukan/);
  assert.equal((await legacy.get()).get('status'), 'pending');
  await legacy.delete();

  const expiring = await prepare('Beli kopi 10rb', 508);
  clock += 30 * 60_000;
  assert.match((await tap(101, expiring)).text, /kedaluwarsa/);
  assert.match((await tap(101, 'wallet:tg_101_508:cash')).text, /kedaluwarsa/);
  assert.equal((await drafts.get()).size, 0);
  assert.equal((await transactions.get()).size, 3);

  const directChat = chat(101);
  const directFrom = { id: 101 };
  const customId = 'custom_coffee';
  const category = a.owner.collection('categories').doc(customId);
  await category.create({ type: 'expense', archived: false });
  cleanup.push(() => category.delete());
  const opened = await accountService.openDraft(directChat, directFrom, 507, {
    type: 'expense', amount: 10000, categoryId: customId, categoryLabel: 'Kopi', dateWib: '2026-02-01',
    note: 'Beli kopi', occurredAtSeconds: date,
  });
  assert.equal(opened.outcome, 'opened');
  assert.match((await tap(101, 'save:tg_101_507')).text, /Pilih sumber dana/);
  assert.match((await tap(101, 'wallet:tg_101_507:cash')).text, /Konfirmasi transaksi/);
  assert.match((await tap(101, 'wallet:tg_101_507:cash')).text, /Konfirmasi transaksi/);
  await category.update({ archived: true });
  assert.match((await tap(101, 'save:tg_101_507')).text, /Kategori tidak aktif atau tidak cocok/);

  const revoked = await prepare('Bayar listrik 50rb', 505);
  await a.allow.update({ enabled: false });
  assert.match((await msg(101, '/harian')).text, deny);
  assert.match((await tap(101, revoked)).text, deny);
  assert.match((await msg(101, '/riwayat')).text, deny);
  await a.allow.update({ enabled: true });
  assert.match((await msg(101, '/riwayat')).text, /Rp 25\.000/);
  assert.match((await msg(102, '/riwayat')).text, /Belum ada/);
  await auth.updateUser(a.uid, { disabled: true });
  assert.match((await tap(101, revoked)).text, deny);
  assert.equal((await b.owner.collection('transactions').get()).size, 0);

  // Reports include archived wallets, transfers, and WIB boundaries while remaining isolated per account.
  await auth.updateUser(a.uid, { disabled: false });
  await a.owner.collection('wallets').doc('cash').update({ openingBalance: 100_000 });
  await a.owner.collection('wallets').doc('bca').update({ openingBalance: 200_000 });
  await a.owner.collection('wallets').doc('ovo').update({ openingBalance: 15_000 });
  const custom = a.owner.collection('categories').doc('custom_report');
  await custom.create({ name: 'Langganan', type: 'expense', archived: true });
  cleanup.push(() => custom.delete());
  for (const [id, data] of [
    ['rep_transfer', { type: 'transfer', walletId: 'bca', destinationWalletId: 'cash', amount: 40_000,
      occurredAt: Timestamp.fromDate(new Date('2026-01-31T17:00:00Z')), note: '', createdAt: Timestamp.now() }],
    ['rep_custom', { type: 'expense', walletId: 'ovo', categoryId: 'custom_report', amount: 20_000,
      occurredAt: Timestamp.fromDate(new Date('2026-01-31T17:30:00Z')), note: '', createdAt: Timestamp.now() }],
    ['rep_prev_month', { type: 'expense', walletId: 'bca', categoryId: 'food', amount: 30_000,
      occurredAt: Timestamp.fromDate(new Date('2026-01-31T16:59:59Z')), note: '', createdAt: Timestamp.now() }],
  ]) {
    await transactions.doc(id).create(data);
  }
  await b.owner.collection('wallets').doc('gopay').update({ openingBalance: 500_000 });
  const txCountBefore = (await transactions.get()).size;
  const saldo = (await msg(101, 'Saldo aku berapa?')).text;
  assert.match(saldo, /Total saldo: Rp 315\.000\nTunai: Rp 190\.000\nDigital: Rp 125\.000/);
  assert.match(saldo, /BCA \(arsip\): Rp 130\.000/);
  assert.match(saldo, /Cash: Rp 190\.000/);
  assert.match(saldo, /OVO \(arsip\): -Rp 5\.000/);
  assert.doesNotMatch(saldo, /GoPay|500\.000/);
  assert.match((await msg(102, '/saldo')).text, /Total saldo: Rp 500\.000[\s\S]*GoPay: Rp 500\.000/);
  assert.doesNotMatch((await msg(102, '/saldo')).text, /BCA|OVO|315\.000/);

  const harian = (await msg(101, 'pengeluaran hari ini berapa?')).text;
  assert.match(harian, /1 Februari 2026 WIB/);
  assert.match(harian, /Pemasukan: Rp 0\nPengeluaran: Rp 70\.000\nSelisih: -Rp 70\.000\nJumlah transaksi \(tanpa transfer\): 3/);
  assert.match(harian, /Transportasi: Rp 50\.000\n• Langganan: Rp 20\.000/);
  assert.doesNotMatch(harian, /Makan:/);
  const bulanan = (await msg(101, '/bulanan')).text;
  assert.match(bulanan, /Februari 2026 WIB/);
  assert.match(bulanan, /Pemasukan: Rp 0\nPengeluaran: Rp 70\.000\nSelisih: -Rp 70\.000\nJumlah transaksi \(tanpa transfer\): 3/);
  assert.match((await msg(102, 'laporan bulan ini')).text, /Pemasukan: Rp 0\nPengeluaran: Rp 0[\s\S]*Jumlah transaksi \(tanpa transfer\): 0/);
  assert.equal((await transactions.get()).size, txCountBefore);
  assert.equal((await drafts.get()).size, 0);
  assert.equal(typeof (await readOnlyService.report('saldo', chat(101), { id: 101 })).total, 'bigint');
  assert.equal(await readOnlyService.report('harian', chat(103), { id: 103 }), null);
  await auth.updateUser(a.uid, { disabled: true });

  assert.equal((await b.owner.collection('transactions').get()).size, 0);
  const txRows = (await transactions.get()).docs;
  assert.deepEqual(txRows.map((row) => row.id), ['rep_custom', 'rep_prev_month', 'rep_transfer', 'tg_101_501', 'tg_101_502', 'tg_101_503']);
  const rows = txRows.filter((row) => row.id.startsWith('tg_'));
  assert.deepEqual(rows.map((row) => row.id), ['tg_101_501', 'tg_101_502', 'tg_101_503']);
  for (const row of rows) {
    const data = row.data();
    assert.deepEqual(Object.keys(data).sort(), ['amount', 'categoryId', 'createdAt', 'note', 'occurredAt', 'type', 'walletId']);
    assert.ok(data.createdAt instanceof Timestamp);
    assert.ok(data.occurredAt instanceof Timestamp);
    assert.equal(data.walletId, 'cash');
    assert.equal(data.type, row.id.endsWith('503') ? 'income' : 'expense');
  }
  const expense = rows[0].data();
  assert.equal(expense.occurredAt.toDate().toISOString(), '2026-01-31T18:00:00.000Z');
  assert.equal(expense.categoryId, 'transport');
  assert.equal(expense.note, 'Beli bensin 25rb');
  assert.equal(expense.amount, 25_000n);
  const salary = rows[2].data();
  assert.equal(salary.categoryId, 'salary');
  assert.equal(salary.occurredAt.toDate().toISOString(), '2026-01-30T17:00:00.000Z');
  const opening = (await a.owner.collection('wallets').doc('cash').get()).get('openingBalance');
  // Sama dengan TransactionMath.balance Android untuk pemasukan/pengeluaran.
  const balance = rows.reduce((total, row) => {
    const { walletId, type, amount } = row.data();
    return walletId !== 'cash' ? total : total + (type === 'income' ? 1n : -1n) * BigInt(amount);
  }, BigInt(opening));
  assert.equal(balance, 150_000n);

  // Receipt writes are minimal; erasing one or all ledger rows does not erase deduplication.
  const receipts = a.owner.collection('telegramTransactionReceipts');
  for (const row of rows) {
    const data = (await receipts.doc(row.id).get()).data();
    assert.deepEqual(Object.keys(data), ['createdAt']);
    assert.ok(data.createdAt instanceof Timestamp);
  }
  assert.equal((await b.owner.collection('telegramTransactionReceipts').get()).size, 0);
  await auth.updateUser(a.uid, { disabled: false });
  await transactions.doc('tg_101_501').delete(); // fixture: manual deletion of a receipted transaction
  accountService = newAccountService();
  handleUpdate = newBot().handleUpdate;
  const processed = 'Pesan ini sudah pernah diproses. Kirim pesan baru untuk mencatat transaksi baru.';
  assert.equal((await msg(101, 'Beli bensin 25rb', 101, 501)).text, processed);
  assert.equal((await tap(101, save)).text, processed);
  assert.equal((await transactions.doc('tg_101_501').get()).exists, false);

  // Fixture reset: delete all remaining transactions without touching receipts.
  const reset = firestore.batch();
  for (const row of (await transactions.get()).docs) reset.delete(row.ref);
  await reset.commit();
  accountService = newAccountService();
  handleUpdate = newBot().handleUpdate;
  assert.equal((await msg(101, 'Beli bensin 25rb', 101, 502)).text, processed);
  assert.equal((await tap(101, second)).text, processed);
  assert.equal((await transactions.get()).size, 0);
  assert.equal((await receipts.get()).size, 3);

  // Test-only fault injection: a competing create makes the receipt write fail at commit.
  const collision = receipts.doc('tg_101_509');
  await collision.create({ createdAt: Timestamp.now() });
  const ledger = createLedger({ writesEnabled: true, walletCatalog: new Map([['cash', ['Cash', 'cash']]]),
    withAccount: (_chat, _from, operation, options) => firestore.runTransaction(transaction => {
      const wrapper = {
        get: ref => ref.path === collision.path ? Promise.resolve({ exists: false }) : transaction.get(ref),
        create: (ref, fields) => transaction.create(ref, fields),
      };
      return operation(wrapper, a.owner, { uid: a.uid });
    }, options),
  });
  assert.equal((await ledger.openDraft(chat(101), { id: 101 }, 509, {
    type: 'expense', amount: 25000, note: '', categoryId: 'food', dateWib: '2026-02-01', occurredAtSeconds: date,
  })).outcome, 'opened');
  assert.equal((await ledger.act(chat(101), { id: 101 }, 'tg_101_509', 'wallet', 'cash')).outcome, 'wallet_selected');
  await assert.rejects(ledger.act(chat(101), { id: 101 }, 'tg_101_509', 'save'));
  assert.equal((await transactions.doc('tg_101_509').get()).exists, false);
  assert.equal((await collision.get()).exists, true);
});
