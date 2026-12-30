'use strict';

const test = require('node:test');
const assert = require('node:assert/strict');
const { parseTransactionMessage, formatRupiah } = require('../src/parser');

const FIXED_NOW = new Date('2026-12-24T05:00:00Z'); // 2026-12-24 12:00 WIB

test('contoh 1: "Hari ini aku belanja 10rb buat makan"', () => {
  const res = parseTransactionMessage('Hari ini aku belanja 10rb buat makan', { now: FIXED_NOW });
  assert.equal(res.status, 'ready');
  assert.equal(res.type, 'expense');
  assert.equal(res.amount, 10_000);
  assert.equal(res.categoryId, 'food');
  assert.equal(res.categoryLabel, 'Makan');
  assert.equal(res.dateWib, '2026-12-24');
  assert.equal(res.dateExplicit, true);
});

test('contoh 2: "Beli bensin 25 ribu"', () => {
  const res = parseTransactionMessage('Beli bensin 25 ribu', { now: FIXED_NOW });
  assert.equal(res.status, 'ready');
  assert.equal(res.type, 'expense');
  assert.equal(res.amount, 25_000);
  assert.equal(res.categoryId, 'transport');
  assert.equal(res.categoryLabel, 'Transportasi');
  assert.equal(res.dateWib, '2026-12-24');
});

test('contoh 3: "Tadi dapat uang 100rb"', () => {
  const res = parseTransactionMessage('Tadi dapat uang 100rb', { now: FIXED_NOW });
  assert.equal(res.status, 'ready');
  assert.equal(res.type, 'income');
  assert.equal(res.amount, 100_000);
  assert.equal(res.categoryId, 'other_income');
  assert.equal(res.categoryLabel, 'Pemasukan Lainnya');
  assert.equal(res.dateWib, '2026-12-24');
});

test('tanggal relatif WIB dan batas hari UTC vs WIB', () => {
  const lateUtc = new Date('2026-12-24T18:30:00Z'); // 2026-12-25 01:30 WIB
  const todayRes = parseTransactionMessage('Hari ini beli kopi 15rb', { now: lateUtc });
  assert.equal(todayRes.dateWib, '2026-12-25');

  const yesterdayRes = parseTransactionMessage('Kemarin bayar listrik Rp 150.000', { now: lateUtc });
  assert.equal(yesterdayRes.dateWib, '2026-12-24');
  assert.equal(yesterdayRes.categoryId, 'bills');
  assert.equal(yesterdayRes.amount, 150_000);
});

test('format nominal bervariasi (desimal, majemuk, Rp, k)', () => {
  assert.equal(parseTransactionMessage('Dapat gaji 5,5jt', { now: FIXED_NOW }).amount, 5_500_000);
  assert.equal(parseTransactionMessage('Dapat bonus 1 juta 250 ribu', { now: FIXED_NOW }).amount, 1_250_000);
  assert.equal(parseTransactionMessage('Beli obat 75k', { now: FIXED_NOW }).amount, 75_000);
  assert.equal(parseTransactionMessage('Bayar wifi Rp 300.000', { now: FIXED_NOW }).amount, 300_000);
  assert.equal(formatRupiah(1_250_000), 'Rp 1.250.000');
});

test('tanggal eksplisit tidak tertukar dengan nominal', () => {
  const res = parseTransactionMessage('20/12/2026 beli obat jam 10:30 sebesar 45rb', { now: FIXED_NOW });
  assert.equal(res.status, 'ready');
  assert.equal(res.dateWib, '2026-12-20');
  assert.equal(res.categoryId, 'health');
  assert.equal(res.amount, 45_000);
});

test('input belum lengkap dideteksi dengan daftar kekurangan', () => {
  const noAmount = parseTransactionMessage('Beli makan siang', { now: FIXED_NOW });
  assert.equal(noAmount.status, 'incomplete');
  assert.deepEqual(noAmount.missing, ['amount']);

  const noType = parseTransactionMessage('50rb', { now: FIXED_NOW });
  assert.equal(noType.status, 'incomplete');
  assert.deepEqual(noType.missing, ['type']);
});

test('melengkapi draft secara bertahap', () => {
  const first = parseTransactionMessage('Beli makan siang', { now: FIXED_NOW });
  const merged = parseTransactionMessage('25rb', { now: FIXED_NOW, baseDraft: first });
  assert.equal(merged.status, 'ready');
  assert.equal(merged.type, 'expense');
  assert.equal(merged.categoryId, 'food');
  assert.equal(merged.amount, 25_000);
});

test('input ambigu terdeteksi', () => {
  const multiAmount = parseTransactionMessage('Beli makan 15rb dan minum 10rb', { now: FIXED_NOW });
  assert.equal(multiAmount.status, 'ambiguous');

  const mixedType = parseTransactionMessage('Dapat gaji tapi belanja 50rb', { now: FIXED_NOW });
  assert.equal(mixedType.status, 'ambiguous');

  const invalidDate = parseTransactionMessage('31/02/2026 beli kopi 20rb', { now: FIXED_NOW });
  assert.equal(invalidDate.status, 'ambiguous');

  const negativeAmount = parseTransactionMessage('Beli makan -25rb', { now: FIXED_NOW });
  assert.equal(negativeAmount.status, 'ambiguous');

  const zeroAmount = parseTransactionMessage('Beli makan Rp 0', { now: FIXED_NOW });
  assert.equal(zeroAmount.status, 'ambiguous');
});

test('pesan kosong', () => {
  const empty = parseTransactionMessage('   ', { now: FIXED_NOW });
  assert.equal(empty.status, 'incomplete');
});
