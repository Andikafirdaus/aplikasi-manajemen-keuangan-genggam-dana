'use strict';

const test = require('node:test');
const assert = require('node:assert/strict');
const { readFirebaseConfig } = require('../src/firebase-config');
const { createBotHandler } = require('../src/bot');

const prod = { FIREBASE_MODE: 'production', FIREBASE_PROJECT_ID: 'genggam-dana' };
const hosts = { FIREBASE_AUTH_EMULATOR_HOST: '127.0.0.1:9199', FIRESTORE_EMULATOR_HOST: '127.0.0.1:8180' };

test('emulator default dan produksi hanya baca kecuali diaktifkan eksplisit', () => {
  assert.equal(readFirebaseConfig({ ...hosts, FIREBASE_PROJECT_ID: 'demo-genggam-dana' }).mode, 'emulator');
  assert.equal(readFirebaseConfig({ ...hosts, FIREBASE_PROJECT_ID: 'demo-genggam-dana' }).writesEnabled, true);
  assert.deepEqual(readFirebaseConfig(prod), { mode: 'production', projectId: 'genggam-dana', writesEnabled: false });
  assert.equal(readFirebaseConfig({ ...prod, FIREBASE_ALLOW_PRODUCTION_WRITES: 'true' }).writesEnabled, true);
  assert.throws(() => readFirebaseConfig({ ...prod, FIREBASE_ALLOW_PRODUCTION_WRITES: '1' }));
  assert.throws(() => readFirebaseConfig({ ...prod, FIREBASE_PROJECT_ID: 'genggam-dana-staging' }));
  assert.throws(() => readFirebaseConfig({ ...prod, ...hosts }));
  assert.throws(() => readFirebaseConfig({ ...hosts, FIREBASE_PROJECT_ID: 'genggam-dana' }));
  assert.throws(() => readFirebaseConfig({ ...prod, FIREBASE_MODE: 'prod' }));
});

test('bot hanya membaca profil/dompet dan memblokir pesan serta tombol transaksi dalam mode read-only', async () => {
  const output = [];
  const reads = [];
  const chat = { id: 123, type: 'private' };
  const from = { id: 123 };
  const telegram = {
    async sendMessage(id, text) { output.push(text); },
    async answerCallbackQuery(id, text) { output.push(text); },
  };
  const accountService = {
    writesEnabled: false,
    async readAccount(c, f, includeWallets) {
      reads.push(includeWallets);
      return { uid: 'u1', displayName: 'Uji', wallets: [{ id: 'cash', name: 'Cash', active: true }] };
    },
  };
  const bot = createBotHandler({ telegram, accountService, allowedChatIds: new Set(['123']), modeLabel: 'Production Read-Only' });
  for (const [i, text] of ['/akun', '/dompet', '/riwayat', 'Beli kopi 10rb'].entries()) {
    await bot.handleUpdate({ update_id: i + 1, message: { message_id: i + 1, chat, from, text } });
  }
  for (const [i, data] of ['save:tg_123_5', 'cancel:tg_123_5', 'wallet:tg_123_5:cash'].entries()) {
    await bot.handleUpdate({ update_id: i + 10, callback_query: { id: String(i), message: { chat }, from, data } });
  }
  assert.match(output[0], /Production Read-Only/);
  assert.match(output[1], /Cash/);
  assert.equal(reads.length, 2);
  assert.equal(output.length, 7);
  for (const text of output.slice(2)) assert.match(text, /Mode hanya baca/);
});

test('klarifikasi setelah tengah malam WIB mempertahankan jam pesan yang menyebut hari ini', async () => {
  const chat = { id: 123, type: 'private' };
  const from = { id: 123 };
  const telegram = { async sendMessage() {} };
  let draft;
  const accountService = {
    writesEnabled: true,
    async readAccount() { return { uid: 'u1', wallets: [{ id: 'cash', name: 'Cash', active: true }] }; },
    async openDraft(_chat, _from, _id, parsed) { draft = parsed; return { outcome: 'opened', draft }; },
  };
  const bot = createBotHandler({ telegram, accountService, allowedChatIds: new Set(['123']) });
  const sent = Date.parse('2026-01-31T16:59:32Z') / 1000;
  for (const [i, text] of ['Hari ini beli kopi', '10rb'].entries()) {
    await bot.handleUpdate({ update_id: i + 1, message: { message_id: i + 1, chat, from, text, date: sent + i * 60 } });
  }
  assert.equal(draft.dateWib, '2026-01-31');
  assert.equal(draft.occurredAtSeconds, sent);
});
