'use strict';

const { loadConfig, maskSecret } = require('./config');
const { TelegramClient } = require('./telegram');
const { ConversationStore } = require('./store');
const { createFirebaseClients, createAccountService } = require('./firebase-service');
const { createBotHandler } = require('./bot');
const { startPartnerPush } = require('./partner-push');

async function main() {
  let config;
  try {
    config = loadConfig();
  } catch (err) {
    console.error(`Konfigurasi tidak valid: ${err.message}`);
    console.error('Salin .env.example menjadi .env lalu isi variabel yang diperlukan.');
    process.exit(1);
  }

  const firebase = createFirebaseClients();
  const accountService = createAccountService({
    auth: firebase.auth,
    firestore: firebase.firestore,
    chatUidMap: config.chatUidMap,
    writesEnabled: firebase.writesEnabled,
  });

  const telegram = new TelegramClient({
    token: config.token,
    requestTimeoutMs: config.requestTimeoutMs,
    maxBackoffMs: config.maxBackoffMs,
  });

  const store = new ConversationStore();
  const modeLabel = firebase.mode === 'emulator' ? 'Firebase Emulator'
    : firebase.writesEnabled ? 'Production (penulisan aktif)' : 'Production Read-Only';
  const bot = createBotHandler({
    telegram,
    modeLabel,
    allowedChatIds: config.allowedChatIds,
    accountService,
    store,
  });

  const abortController = new AbortController();
  const shutdown = (signalName) => {
    if (!abortController.signal.aborted) {
      console.log(`\nMenerima ${signalName}, menghentikan bot secara aman...`);
      abortController.abort();
    }
  };

  process.once('SIGINT', () => shutdown('SIGINT'));
  process.once('SIGTERM', () => shutdown('SIGTERM'));

  try {
    const me = await telegram.getMe({ signal: abortController.signal });
    console.log(`Bot Genggam Dana aktif: @${me.username} (long polling, ${modeLabel}).`);
    console.log(`Jumlah Chat ID pribadi yang diizinkan: ${config.allowedChatIds.size}`);
    console.log(`Proyek Firebase: ${config.firebase.projectId}`);
    console.log('Tekan Ctrl+C untuk menghentikan bot.');
  } catch (err) {
    console.error(`Gagal memulai bot: ${maskSecret(err?.message || err, config.token)}`);
    await firebase.close().catch(() => {});
    process.exit(1);
  }

  let stopPartnerPush;
  try {
    if (config.partnerPushEnabled && firebase.mode === 'production' && !abortController.signal.aborted) {
      stopPartnerPush = startPartnerPush({ firestore: firebase.firestore, auth: firebase.auth, send: firebase.createPushSender() });
      console.log('Pengiriman FCM transaksi pasangan aktif.');
    }
    await telegram.startPolling(bot.handleUpdate, {
      timeout: config.pollTimeoutSeconds,
      signal: abortController.signal,
    });
    console.log('Bot telah berhenti.');
  } catch (err) {
    console.error(`Polling berhenti karena error fatal: ${maskSecret(err?.message || err, config.token)}`);
    process.exitCode = 1;
  } finally {
    await stopPartnerPush?.();
    await firebase.close().catch(() => {});
  }
}

if (require.main === module) {
  main();
}
