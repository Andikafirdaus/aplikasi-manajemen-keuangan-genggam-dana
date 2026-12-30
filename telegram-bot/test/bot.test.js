'use strict';

const test = require('node:test');
const assert = require('node:assert/strict');
const { createBotHandler } = require('../src/bot');
const { ConversationStore } = require('../src/store');
const { TelegramClient, TelegramApiError } = require('../src/telegram');

const accountService = {
  async readAccount() {
    return { uid: 'test-user', displayName: 'Pengguna Uji', wallets: [{ id: 'cash', name: 'Cash', active: true }] };
  },
  async openDraft(chat, from, messageId, parsed) {
    return { outcome: 'opened', draft: { ...parsed, draftId: `tg_${chat.id}_${messageId}` } };
  },
};

function createMockTelegram() {
  const sent = [];
  const edited = [];
  const answered = [];
  return {
    sent,
    edited,
    answered,
    async sendMessage(chatId, text, extra) {
      sent.push({ chatId, text, extra });
      return { message_id: 100 + sent.length };
    },
    async editMessageText(chatId, messageId, text, extra) {
      edited.push({ chatId, messageId, text, extra });
      return { message_id: messageId };
    },
    async answerCallbackQuery(id, text, showAlert) {
      answered.push({ id, text, showAlert });
      return true;
    },
  };
}

test('hanya mengizinkan chat pribadi, identitas cocok, dan Chat ID terdaftar', async () => {
  const telegram = createMockTelegram();
  const bot = createBotHandler({ telegram, accountService, allowedChatIds: new Set(['12345']) });
  await bot.handleUpdate({
    update_id: 1,
    message: { message_id: 1, chat: { id: 99999, type: 'private' }, from: { id: 99999 }, text: 'Beli bensin 25 ribu' },
  });
  await bot.handleUpdate({
    update_id: 2,
    message: { message_id: 2, chat: { id: 12345, type: 'group' }, from: { id: 12345 }, text: 'Beli bensin 25 ribu' },
  });
  await bot.handleUpdate({
    update_id: 3,
    message: { message_id: 3, chat: { id: 12345, type: 'private' }, from: { id: 88888 }, text: 'Beli bensin 25 ribu' },
  });
  assert.equal(telegram.sent.length, 0);
});

test('tombol lama diproses ulang setelah restart tanpa transaksi ganda', async () => {
  const telegram = createMockTelegram();
  const ledger = {
    async act() { return { outcome: 'already_saved' }; },
  };
  const accountService = {
    async readAccount() {
      return { uid: 'test-user', displayName: 'Pengguna Uji', wallets: [{ id: 'cash', name: 'Cash', active: true }] };
    },
    ...ledger,
  };
  const bot = createBotHandler({ telegram, accountService, allowedChatIds: new Set(['12345']) });
  await bot.handleUpdate({
    update_id: 1,
    callback_query: {
      id: 'replay',
      data: 'save:tg_12345_10',
      from: { id: 12345 },
      message: { message_id: 10, chat: { id: 12345, type: 'private' } },
    },
  });
  assert.equal(telegram.answered.at(-1).text, 'Transaksi ini sudah tersimpan.');
  assert.equal(telegram.edited.at(-1).text, 'Transaksi ini sudah tersimpan.');
});
test('input belum lengkap ditanyakan lalu dapat dilengkapi', async () => {
  const telegram = createMockTelegram();
  const store = new ConversationStore();
  const bot = createBotHandler({ telegram, accountService, allowedChatIds: new Set(['12345']), store });

  await bot.handleUpdate({
    update_id: 1,
    message: { message_id: 1, from: { id: 12345 }, date: 1798088400, chat: { id: 12345, type: 'private' }, text: 'Beli makan' },
  });
  assert.match(telegram.sent[0].text, /nominal/i);

  await bot.handleUpdate({
    update_id: 2,
    message: { message_id: 2, from: { id: 12345 }, date: 1798088410, chat: { id: 12345, type: 'private' }, text: '15rb' },
  });
  assert.equal(telegram.sent.length, 2);
  assert.match(telegram.sent[1].text, /Pilih sumber dana/);
  assert.match(telegram.sent[1].text, /Rp 15\.000/);
});

test('polling melakukan retry backoff saat terjadi error koneksi dan menyamarkan token', async () => {
  let calls = 0;
  const sleeps = [];
  const warnings = [];
  const ac = new AbortController();

  const client = new TelegramClient({
    token: '123456:SECRET_TEST_TOKEN_ABCDEFGHIJ',
    sleepImpl: async (ms) => {
      sleeps.push(ms);
    },
    logger: {
      warn: (msg) => warnings.push(msg),
      error: (msg) => warnings.push(msg),
    },
    fetchImpl: async () => {
      calls += 1;
      if (calls === 1) {
        throw new Error('Network down for 123456:SECRET_TEST_TOKEN_ABCDEFGHIJ');
      }
      if (calls === 2) {
        return {
          ok: false,
          status: 429,
          json: async () => ({ ok: false, error_code: 429, description: 'Too Many Requests', parameters: { retry_after: 2 } }),
        };
      }
      ac.abort();
      return { ok: true, status: 200, json: async () => ({ ok: true, result: [] }) };
    },
  });

  await client.startPolling(async () => {}, { signal: ac.signal });
  assert.equal(calls, 3);
  assert.deepEqual(sleeps, [1000, 2000]);
  assert.equal(warnings.some((w) => w.includes('SECRET_TEST_TOKEN')), false);
  assert.equal(new TelegramApiError('err', { errorCode: 500 }).isRetryable, true);
});

test('abort saat backoff polling berhenti dengan bersih tanpa error', async () => {
  const ac = new AbortController();
  const client = new TelegramClient({
    token: '123456:SECRET_TEST_TOKEN_ABCDEFGHIJ',
    logger: { warn: () => {}, error: () => {} },
    fetchImpl: async () => {
      setTimeout(() => ac.abort(), 20);
      throw new Error('Temporary outage');
    },
  });

  await assert.doesNotReject(() => client.startPolling(async () => {}, { signal: ac.signal }));
});

test('konfigurasi emulator dan pemetaan Chat ID ke UID divalidasi ketat', () => {
  const { readEmulatorConfig, parseChatUidMap } = require('../src/firebase-config');
  assert.throws(() => readEmulatorConfig({
    FIREBASE_PROJECT_ID: 'prod-project',
    FIREBASE_AUTH_EMULATOR_HOST: '127.0.0.1:9199',
    FIRESTORE_EMULATOR_HOST: '127.0.0.1:8180',
  }));
  assert.throws(() => readEmulatorConfig({
    FIREBASE_PROJECT_ID: 'demo-genggam-dana',
    FIREBASE_AUTH_EMULATOR_HOST: 'example.com:9199',
    FIRESTORE_EMULATOR_HOST: '127.0.0.1:8180',
  }));
  assert.throws(() => parseChatUidMap('1=u1,2=u1', new Set(['1', '2'])));
  assert.throws(() => parseChatUidMap('1=u1', new Set(['1', '2'])));
  const map = parseChatUidMap('1=u1,2=u2', new Set(['1', '2']));
  assert.equal(map.get('1'), 'u1');
  assert.equal(map.get('2'), 'u2');
});
