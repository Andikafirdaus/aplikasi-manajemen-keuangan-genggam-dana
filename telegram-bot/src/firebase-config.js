'use strict';

function readEmulatorConfig(env = process.env) {
  const projectId = env.FIREBASE_PROJECT_ID;
  if (!/^demo-[a-z0-9]+(?:-[a-z0-9]+)*$/.test(projectId ?? '')) {
    throw new Error('FIREBASE_PROJECT_ID harus berupa ID proyek demo-* khusus emulator.');
  }
  for (const key of ['FIREBASE_AUTH_EMULATOR_HOST', 'FIRESTORE_EMULATOR_HOST']) {
    const port = /^127\.0\.0\.1:([1-9]\d{0,4})$/.exec(env[key] ?? '')?.[1];
    if (!port || Number(port) > 65535) throw new Error(`${key} harus berupa 127.0.0.1:PORT.`);
  }
  return { projectId, firestoreHost: env.FIRESTORE_EMULATOR_HOST };
}

function parseChatUidMap(raw, allowedChatIds) {
  const result = new Map();
  const uids = new Set();
  for (const entry of (raw ?? '').split(',')) {
    const match = /^([1-9]\d{0,15})=([A-Za-z0-9_-]{1,128})$/.exec(entry.trim());
    if (!match) throw new Error('TELEGRAM_CHAT_UID_MAP harus berisi pasangan ChatID=UID yang dipisahkan koma.');
    const [, id, uid] = match;
    if (!allowedChatIds.has(id) || result.has(id) || uids.has(uid)) {
      throw new Error('TELEGRAM_CHAT_UID_MAP harus satu-ke-satu dan hanya mencakup Chat ID dalam allowlist.');
    }
    result.set(id, uid);
    uids.add(uid);
  }
  if (result.size !== allowedChatIds.size) throw new Error('Setiap Chat ID dalam allowlist harus memiliki satu UID.');
  return result;
}

function readFirebaseConfig(env = process.env) {
  const mode = env.FIREBASE_MODE ?? 'emulator';
  const allowProductionWrites = env.FIREBASE_ALLOW_PRODUCTION_WRITES ?? 'false';
  if (!['emulator', 'production'].includes(mode)) throw new Error('FIREBASE_MODE harus emulator atau production.');
  if (!['false', 'true'].includes(allowProductionWrites)) {
    throw new Error('FIREBASE_ALLOW_PRODUCTION_WRITES harus false atau true.');
  }
  if (mode === 'emulator') return { ...readEmulatorConfig(env), mode, writesEnabled: true };
  if (env.FIREBASE_PROJECT_ID !== 'genggam-dana') throw new Error('Project ID produksi wajib genggam-dana.');
  if (env.FIREBASE_AUTH_EMULATOR_HOST || env.FIRESTORE_EMULATOR_HOST) {
    throw new Error('Kosongkan kedua host emulator saat memakai mode production.');
  }
  return { mode, projectId: 'genggam-dana', writesEnabled: allowProductionWrites === 'true' };
}

function readPartnerPushConfig(env, firebase) {
  const enabled = env.FCM_PARTNER_PUSH_ENABLED ?? 'false';
  if (!['false', 'true'].includes(enabled)) throw new Error('FCM_PARTNER_PUSH_ENABLED harus false atau true.');
  if (enabled === 'true' && !firebase.writesEnabled) {
    throw new Error('Pengiriman FCM memerlukan akses tulis Firestore untuk deduplikasi.');
  }
  return enabled === 'true';
}

module.exports = { readEmulatorConfig, readFirebaseConfig, parseChatUidMap, readPartnerPushConfig };
