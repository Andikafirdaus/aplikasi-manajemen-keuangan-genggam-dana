'use strict';

const test = require('node:test');
const assert = require('node:assert/strict');
const { createBotHandler } = require('../src/bot');
const { TelegramClient } = require('../src/telegram');

const token = '123456:SECRET_TEST_TOKEN_ABCDEFGHIJ';
const privateData = `${token} user@example.test catatan-pengguna credential-part`;

function setup({ answerError, editError, firebaseError } = {}) {
  const logs = [];
  const requests = [];
  let editAttempts = 0;
  const telegram = new TelegramClient({ token, fetchImpl: async (url, request) => {
    const method = url.split('/').at(-1);
    requests.push([method, JSON.parse(request.body)]);
    const description = method === 'answerCallbackQuery' ? answerError
      : method === 'editMessageText' ? editError?.(++editAttempts) : null;
    return description
      ? { ok: false, status: 400, json: async () => ({ ok: false, error_code: 400, description }) }
      : { ok: true, status: 200, json: async () => ({ ok: true, result: true }) };
  } });
  const bot = createBotHandler({ telegram, logger: { warn: (value) => logs.push(value) }, allowedChatIds: new Set(['101']),
    accountService: {
      async readAccount() {},
      async act() {
        if (firebaseError) throw firebaseError;
        return { outcome: 'wallet_selected', draft: { type: 'expense', amount: 10000, categoryLabel: 'Makan',
          walletName: 'Cash', dateWib: '2026-02-01', note: 'Beli makan' } };
      },
    },
  });
  const tap = (id) => bot.handleUpdate({ update_id: id, callback_query: { id: String(id), from: { id: 101 },
    message: { chat: { id: 101, type: 'private' }, message_id: 10 }, data: 'wallet:tg_101_9:cash' } });
  return { tap, logs, requests };
}

test('query Telegram kedaluwarsa tidak menghalangi edit; klik Cash berulang menerima edit identik', async () => {
  const { tap, logs, requests } = setup({
    answerError: 'Bad Request: query is too old and response timeout expired or query ID is invalid',
    editError: (attempt) => attempt === 2 ? `Bad Request: message is not modified: ${privateData}` : null,
  });
  await tap(1);
  await tap(2);
  await tap(2); // delivery of the same update is ignored
  assert.deepEqual(requests.map(([method]) => method), ['answerCallbackQuery', 'editMessageText', 'answerCallbackQuery', 'editMessageText']);
  assert.deepEqual(requests[1][1].reply_markup.inline_keyboard[0][0], { text: 'Simpan', callback_data: 'save:tg_101_9' });
  assert.deepEqual(requests[1][1], requests[3][1]);
  assert.equal(logs.length, 2);
  for (const log of logs) assert.match(log, /Telegram gagal \(tahap=answerCallbackQuery, kode=400, deskripsi=query is too old/);
});

test('edit Telegram gagal secara terpisah dan konfirmasi dikirim ulang tanpa membocorkan detail', async () => {
  const { tap, logs, requests } = setup({ editError: () => `Bad Request: message to edit not found: ${privateData}` });
  await tap(1);
  assert.deepEqual(requests.map(([method]) => method), ['answerCallbackQuery', 'editMessageText', 'sendMessage']);
  assert.deepEqual(requests[1][1].reply_markup, requests[2][1].reply_markup);
  assert.equal(logs[0], 'Respons Telegram gagal (tahap=editMessageText, kode=400, deskripsi=message to edit not found).');
});

test('error Firebase dan Telegram dilaporkan terpisah tanpa error mentah', async () => {
  const { tap, logs, requests } = setup({ firebaseError: Object.assign(new Error(privateData), { code: 7 }),
    answerError: `Bad Request: ${privateData}` });
  await tap(1);
  assert.deepEqual(requests.map(([method]) => method), ['answerCallbackQuery', 'sendMessage']);
  assert.match(requests[1][1].text, /Firebase tidak dapat diakses/);
  assert.deepEqual(logs, ['Firebase gagal (tahap=wallet, kode=7).',
    'Respons Telegram gagal (tahap=answerCallbackQuery, kode=400, deskripsi=Deskripsi Telegram tidak dikenal (disembunyikan)).']);
});
