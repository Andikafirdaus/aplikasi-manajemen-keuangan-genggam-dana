'use strict';

const fs = require('node:fs');
const path = require('node:path');

function stripSurroundingQuotes(value) {
  if (value.length >= 2) {
    const first = value[0];
    const last = value[value.length - 1];
    if ((first === '"' && last === '"') || (first === "'" && last === "'")) {
      return value.slice(1, -1);
    }
  }
  return value;
}

function parseEnvContent(content) {
  const result = {};
  const lines = content.split(/\r?\n/);

  for (const rawLine of lines) {
    const line = rawLine.trim();
    if (!line || line.startsWith('#')) {
      continue;
    }

    const eqIndex = line.indexOf('=');
    if (eqIndex <= 0) {
      continue;
    }

    const key = line.slice(0, eqIndex).trim();
    if (!/^[A-Za-z_][A-Za-z0-9_]*$/.test(key)) {
      continue;
    }

    const rawValue = line.slice(eqIndex + 1).trim();
    const isQuoted =
      (rawValue.startsWith('"') && rawValue.endsWith('"')) ||
      (rawValue.startsWith("'") && rawValue.endsWith("'"));

    let value = rawValue;
    if (!isQuoted) {
      const commentIndex = rawValue.indexOf(' #');
      if (commentIndex !== -1) {
        value = rawValue.slice(0, commentIndex).trim();
      }
    }

    result[key] = stripSurroundingQuotes(value);
  }

  return result;
}

function loadEnvFile(envPath = path.resolve(__dirname, '..', '.env'), env = process.env) {
  if (!fs.existsSync(envPath)) {
    return { loaded: false, path: envPath };
  }

  const content = fs.readFileSync(envPath, 'utf8');
  const parsed = parseEnvContent(content);
  for (const [key, value] of Object.entries(parsed)) {
    if (env[key] === undefined) {
      env[key] = value;
    }
  }

  return { loaded: true, path: envPath };
}

function parsePositiveInt(value, fallback, label) {
  if (value === undefined || value === null || String(value).trim() === '') {
    return fallback;
  }
  const num = Number(String(value).trim());
  if (!Number.isInteger(num) || num <= 0) {
    throw new Error(`${label} harus berupa bilangan bulat positif.`);
  }
  return num;
}

function parseAllowedChatIds(rawValue) {
  if (!rawValue || !String(rawValue).trim()) {
    throw new Error(
      'ALLOWED_CHAT_IDS wajib diisi di file .env dengan satu atau lebih Chat ID pribadi (dipisahkan koma).'
    );
  }

  const ids = String(rawValue)
    .split(',')
    .map((part) => part.trim())
    .filter(Boolean);

  if (ids.length === 0) {
    throw new Error('ALLOWED_CHAT_IDS tidak boleh kosong.');
  }

  for (const id of ids) {
    if (!/^-?\d+$/.test(id)) {
      throw new Error(`Format ALLOWED_CHAT_IDS tidak valid: "${id}". Gunakan angka Chat ID Telegram.`);
    }
    if (id.startsWith('-')) {
      throw new Error(
        `Chat ID "${id}" terlihat seperti grup/channel. Bot ini hanya mengizinkan percakapan pribadi (Chat ID positif).`
      );
    }
  }

  return new Set(ids);
}

function validateBotToken(rawToken) {
  const token = rawToken ? String(rawToken).trim() : '';
  if (!token) {
    throw new Error('TELEGRAM_BOT_TOKEN wajib diisi di file .env lokal.');
  }
  if (!/^\d{5,}:[A-Za-z0-9_-]{20,}$/.test(token)) {
    throw new Error(
      'Format TELEGRAM_BOT_TOKEN tidak valid. Pastikan token disalin utuh dari @BotFather.'
    );
  }
  return token;
}

const { readFirebaseConfig, parseChatUidMap, readPartnerPushConfig } = require('./firebase-config');

function loadConfig({ envPath, env = process.env } = {}) {
  loadEnvFile(envPath, env);

  const token = validateBotToken(env.TELEGRAM_BOT_TOKEN);
  const allowedChatIds = parseAllowedChatIds(env.ALLOWED_CHAT_IDS);
  const chatUidMap = parseChatUidMap(env.TELEGRAM_CHAT_UID_MAP, allowedChatIds);
  const firebase = readFirebaseConfig(env);
  const pollTimeoutSeconds = parsePositiveInt(env.POLL_TIMEOUT_SECONDS, 25, 'POLL_TIMEOUT_SECONDS');
  const requestTimeoutMs = parsePositiveInt(
    env.REQUEST_TIMEOUT_MS,
    Math.max(35000, (pollTimeoutSeconds + 10) * 1000),
    'REQUEST_TIMEOUT_MS'
  );
  const maxBackoffMs = parsePositiveInt(env.MAX_BACKOFF_MS, 30000, 'MAX_BACKOFF_MS');

  return {
    token,
    allowedChatIds,
    chatUidMap,
    firebase,
    partnerPushEnabled: readPartnerPushConfig(env, firebase),
    pollTimeoutSeconds,
    requestTimeoutMs,
    maxBackoffMs,
  };
}

function maskSecret(text, secret) {
  if (!secret || typeof text !== 'string') {
    return text;
  }
  return text.split(secret).join('[REDACTED_TOKEN]');
}

module.exports = {
  parseEnvContent,
  loadEnvFile,
  parseAllowedChatIds,
  validateBotToken,
  loadConfig,
  maskSecret,
};
