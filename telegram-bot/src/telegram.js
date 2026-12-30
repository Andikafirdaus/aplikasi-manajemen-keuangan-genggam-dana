'use strict';

const { setTimeout: sleep } = require('node:timers/promises');

// Retain only known Telegram phrases, never payloads echoed in the description.
function safeTelegramDescription(value) {
  if (typeof value !== 'string') return 'Deskripsi Telegram tidak tersedia';
  const description = value.replace(/^(?:Bad Request|Forbidden|Conflict):\s*/i, '').toLowerCase();
  const known = [
    'query is too old and response timeout expired or query id is invalid', 'query id is invalid',
    'message is not modified', 'message to edit not found', "message can't be edited",
    'message identifier is not specified', 'button_data_invalid', 'reply markup is too long',
    'message text is empty', 'message is too long', 'chat not found', 'bot was blocked by the user',
    'too many requests', 'unauthorized', 'not found', 'terminated by other getupdates request',
  ];
  return known.find((phrase) => description === phrase || description.startsWith(`${phrase}:`))
    ?? 'Deskripsi Telegram tidak dikenal (disembunyikan)';
}

class TelegramApiError extends Error {
  constructor(message, { statusCode = null, errorCode = null, retryAfterSeconds = null, description } = {}) {
    super(message);
    this.name = 'TelegramApiError';
    this.statusCode = Number.isInteger(statusCode) && statusCode >= 100 && statusCode <= 599 ? statusCode : null;
    this.errorCode = Number.isInteger(errorCode) && errorCode >= 100 && errorCode <= 599 ? errorCode : null;
    this.retryAfterSeconds = Number.isSafeInteger(retryAfterSeconds) && retryAfterSeconds > 0 ? retryAfterSeconds : null;
    this.description = safeTelegramDescription(description);
  }
  get isRetryable() {
    return this.errorCode === 429 || this.statusCode === 429 || this.errorCode >= 500 || this.statusCode >= 500;
  }
}

class TelegramClient {
  constructor(options) {
    if (!options?.token) throw new Error('TelegramClient membutuhkan token.');
    this.token = options.token;
    this.baseUrl = options.baseUrl || 'https://api.telegram.org';
    this.requestTimeoutMs = options.requestTimeoutMs ?? 35_000;
    this.maxBackoffMs = options.maxBackoffMs ?? 30_000;
    this.fetchImpl = options.fetchImpl || globalThis.fetch;
    this.sleepImpl =
      options.sleepImpl ||
      ((ms, signal) => sleep(ms, undefined, { signal }).catch(() => {}));
    this.logger = options.logger || console;
    if (typeof this.fetchImpl !== 'function') throw new Error('Runtime Node.js tidak menyediakan fetch global.');
  }

  async callApi(method, payload = {}, { timeoutMs = this.requestTimeoutMs, signal } = {}) {
    const url = `${this.baseUrl}/bot${this.token}/${method}`;
    const controller = new AbortController();
    const timer = setTimeout(() => controller.abort(new Error('Request timeout')), timeoutMs);
    const onAbort = () => controller.abort(signal.reason || new Error('Aborted'));
    if (signal) {
      if (signal.aborted) { clearTimeout(timer); throw Object.assign(new Error('Dibatalkan.'), { name: 'AbortError' }); }
      signal.addEventListener('abort', onAbort, { once: true });
    }
    try {
      const res = await this.fetchImpl(url, {
        method: 'POST', headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify(payload), signal: controller.signal,
      });
      let data;
      try { data = await res.json(); } catch {
        throw new TelegramApiError(`Respons tidak valid (HTTP ${res.status}) pada ${method}.`, { statusCode: res.status });
      }
      if (!res.ok || !data?.ok) {
        throw new TelegramApiError(`Telegram API error (${method})`, {
          statusCode: res.status, errorCode: data?.error_code ?? res.status, description: data?.description,
          retryAfterSeconds: data?.parameters?.retry_after ?? null,
        });
      }
      return data.result;
    } catch (err) {
      if (err instanceof TelegramApiError) throw err;
      if (signal?.aborted) throw Object.assign(new Error('Dibatalkan.'), { name: 'AbortError' });
      const wrapped = new Error(`Gagal terhubung ke Telegram API (${method}).`);
      wrapped.isNetworkError = true;
      throw wrapped;
    } finally {
      clearTimeout(timer);
      if (signal) signal.removeEventListener('abort', onAbort);
    }
  }

  getMe(opts) { return this.callApi('getMe', {}, opts); }
  getUpdates({ offset, timeout = 25, allowedUpdates = ['message', 'callback_query'], signal } = {}) {
    return this.callApi('getUpdates', { offset, timeout, allowed_updates: allowedUpdates }, {
      timeoutMs: Math.max(this.requestTimeoutMs, (timeout + 10) * 1000), signal,
    });
  }
  sendMessage(chatId, text, extra = {}) { return this.callApi('sendMessage', { chat_id: chatId, text, ...extra }); }
  editMessageText(chatId, messageId, text, extra = {}) {
    return this.callApi('editMessageText', { chat_id: chatId, message_id: messageId, text, ...extra });
  }
  answerCallbackQuery(callbackQueryId, text = '', showAlert = false) {
    return this.callApi('answerCallbackQuery', { callback_query_id: callbackQueryId, text, show_alert: showAlert });
  }

  async startPolling(onUpdate, { timeout = 25, signal } = {}) {
    let offset = 0;
    let backoffMs = 1000;
    while (!signal?.aborted) {
      try {
        const updates = await this.getUpdates({ offset, timeout, signal });
        backoffMs = 1000;
        for (const update of updates) {
          if (typeof update.update_id === 'number') offset = Math.max(offset, update.update_id + 1);
          try { await onUpdate(update); } catch {
            this.logger.error('Bot gagal (tahap=handleUpdate, kode=unknown).');
          }
        }
      } catch (err) {
        if (signal?.aborted || err?.name === 'AbortError') break;
        if (err instanceof TelegramApiError && err.errorCode === 401) {
          this.logger.error(`Token bot ditolak Telegram (tahap=getUpdates, kode=401, alasan=${err.description}).`);
          throw err;
        }
        const waitMs = err instanceof TelegramApiError && err.retryAfterSeconds
          ? Math.min(this.maxBackoffMs, err.retryAfterSeconds * 1000) : backoffMs;
        if (!(err instanceof TelegramApiError && err.retryAfterSeconds)) {
          backoffMs = Math.min(this.maxBackoffMs, backoffMs * 2);
        }
        this.logger.warn(`Polling Telegram gagal (${describeTelegramError(err, 'getUpdates')}). Coba lagi dalam ${Math.round(waitMs / 1000)} detik...`);
        await this.sleepImpl(waitMs, signal);
      }
    }
  }
}

function describeTelegramError(err, stage) {
  const apiError = err instanceof TelegramApiError;
  const code = apiError ? (err.errorCode ?? err.statusCode ?? 'unknown') : err?.isNetworkError ? 'network' : 'unknown';
  return `tahap=${stage}, kode=${code}${apiError ? `, deskripsi=${err.description}` : ''}`;
}

module.exports = { TelegramApiError, TelegramClient, describeTelegramError };
