'use strict';

const { parseTransactionMessage, formatRupiah } = require('./parser');
const { ConversationStore } = require('./store');
const { formatWibDateLabel, wibDate } = require('./dates');
const { detectReportRequest } = require('./report-intent');
const { formatReport } = require('./reports');
const { TelegramApiError, describeTelegramError } = require('./telegram');

const firebaseCodes = new Set([
  'auth/invalid-credential', 'auth/insufficient-permission', 'auth/internal-error', 'auth/network-request-failed',
  'auth/project-not-found', 'auth/too-many-requests', 'auth/user-not-found', 'auth/invalid-uid',
  'permission-denied', 'not-found', 'unavailable', 'deadline-exceeded', 'unauthenticated', 'already-exists',
  'aborted', 'failed-precondition', 'resource-exhausted', 'internal', 'invalid-argument', 'unknown',
]);

function firebaseCode(code) {
  return (Number.isInteger(code) && code >= 0 && code <= 16) || firebaseCodes.has(code) ? code : 'unknown';
}

function summary(tx) {
  const lines = [
    `Jenis: ${tx.type === 'income' ? 'Pemasukan' : 'Pengeluaran'}`,
    `Nominal: ${formatRupiah(tx.amount)}`,
    `Kategori: ${tx.categoryLabel}${tx.categoryInferred === false ? ' (umum)' : ''}`,
  ];
  if (tx.walletName) lines.push(`Sumber dana: ${tx.walletName}`);
  lines.push(`Tanggal: ${tx.dateLabel ?? `${tx.dateWib} WIB`}`);
  lines.push(`Catatan: ${tx.note}`);
  return lines.join('\n');
}

function walletKeyboard(draftId, activeWallets) {
  const rows = [];
  for (let i = 0; i < activeWallets.length; i += 2) {
    rows.push(
      activeWallets.slice(i, i + 2).map((w) => ({
        text: w.name,
        callback_data: `wallet:${draftId}:${w.id}`,
      }))
    );
  }
  rows.push([{ text: 'Batal', callback_data: `cancel:${draftId}` }]);
  return { inline_keyboard: rows };
}

function confirmKeyboard(draftId) {
  return {
    inline_keyboard: [[
      { text: 'Simpan', callback_data: `save:${draftId}` },
      { text: 'Batal', callback_data: `cancel:${draftId}` },
    ]],
  };
}

function formatWalletsText(wallets) {
  if (!wallets || wallets.length === 0) {
    return 'Belum ada sumber dana terdaftar pada akun Anda.';
  }
  const active = wallets.filter((w) => w.active);
  const archived = wallets.filter((w) => !w.active);
  const lines = ['Daftar sumber dana Anda:'];
  if (active.length) {
    lines.push('', 'Aktif:');
    for (const w of active) lines.push(`• ${w.name} (${w.id})`);
  } else {
    lines.push('', 'Aktif: (tidak ada)');
  }
  if (archived.length) {
    lines.push('', 'Arsip:');
    for (const w of archived) lines.push(`• ${w.name} (${w.id})`);
  }
  return lines.join('\n');
}

const denied = 'Akses tidak tersedia. Hubungi operator untuk memeriksa tautan akun.';
const unavailable = 'Firebase tidak dapat diakses. Coba lagi nanti.';
const readOnlyNotice = 'Mode hanya baca. Gunakan /akun, /dompet, /saldo, /harian, atau /bulanan; transaksi tidak dapat diubah.';
const labels = {
  invalid: 'Pesan tidak lengkap atau tidak valid. Kirim ulang transaksi.',
  duplicate: 'Transaksi dari pesan ini sudah memiliki draf.',
  saved: 'Transaksi tersimpan.',
  read_only: readOnlyNotice,
  already_saved: 'Transaksi ini sudah tersimpan.',
  already_processed: 'Pesan ini sudah pernah diproses. Kirim pesan baru untuk mencatat transaksi baru.',
  cancelled: 'Transaksi dibatalkan.',
  already_cancelled: 'Transaksi ini sudah dibatalkan.',
  expired: 'Konfirmasi kedaluwarsa. Kirim ulang transaksi.',
  not_found: 'Konfirmasi tidak ditemukan. Kirim ulang transaksi.',
  invalid_wallet: 'Sumber dana tidak aktif atau bukan milik akun Anda.',
  invalid_category: 'Kategori tidak aktif atau tidak cocok dengan jenis transaksi.',
  wallet_locked: 'Sumber dana sudah dipilih. Gunakan tombol konfirmasi.',
  missing_wallet: 'Pilih sumber dana terlebih dahulu.',
};

function createBotHandler({ telegram, allowedChatIds, accountService, store = new ConversationStore(), logger = console, modeLabel = 'Firebase Emulator' }) {
  const readOnly = accountService?.writesEnabled === false;
  if (typeof accountService?.readAccount !== 'function') throw new Error('Layanan akun wajib tersedia.');
  const permitted = (chat, from) => chat?.type === 'private' && !from?.is_bot
    && String(from?.id) === String(chat.id) && allowedChatIds.has(String(chat.id));
  async function authorize(chat, from, includeWallets, respond) {
    let account;
    try {
      account = await accountService.readAccount(chat, from, includeWallets);
    } catch (err) {
      logFirebase('readAccount', err);
      await respond(unavailable);
      return null;
    }
    if (!account) await respond(denied);
    return account;
  }
  const logFirebase = (stage, err) => logger.warn(`Firebase gagal (tahap=${stage}, kode=${firebaseCode(err?.code)}).`);
  const safe = async (stage, task) => {
    try { await task(); return true; } catch (err) {
      if (stage === 'editMessageText' && err instanceof TelegramApiError
        && err.errorCode === 400 && err.description === 'message is not modified') return true;
      logger.warn(`Respons Telegram gagal (${describeTelegramError(err, stage)}).`);
      return false;
    }
  };
  const reply = (id, text, extra) => safe('sendMessage', () => telegram.sendMessage(id, text, extra));

  async function message(msg) {
    if (!permitted(msg.chat, msg.from)) return;
    const chatId = msg.chat.id;
    if (store.hasSeenMessage(chatId, msg.message_id)) return;
    const text = msg.text?.trim();
    const cmd = text?.startsWith('/') ? text.split(/[\s@]/)[0].toLowerCase() : null;
    const reportKind = detectReportRequest(text, cmd);
    if (readOnly && !reportKind && !['/akun', '/dompet', '/start', '/help'].includes(cmd)) return reply(chatId, readOnlyNotice);
    if (reportKind) {
      if (typeof accountService.report !== 'function') return reply(chatId, unavailable);
      // Use the message's send time so delayed updates retain their original WIB period.
      const reference = Number.isSafeInteger(msg.date) && msg.date > 0 && msg.date <= 253402275599
        ? new Date(msg.date * 1000) : new Date();
      let data;
      try { data = await accountService.report(reportKind, msg.chat, msg.from, reference); }
      catch (err) {
        logFirebase(`report.${reportKind}`, err);
        return reply(chatId, unavailable);
      }
      if (!data) return reply(chatId, denied);
      for (const page of formatReport(reportKind, data)) {
        if (!await reply(chatId, page)) break;
      }
      return;
    }
    if (!text) return reply(chatId, 'Kirim pesan teks, misalnya: Beli bensin 25 ribu.');
    const account = await authorize(msg.chat, msg.from, true, (notice) => reply(chatId, notice));
    if (!account) return;
    if (cmd) {
      if (cmd === '/akun') return reply(chatId, `Akun Genggam Dana terhubung: ${account.displayName}\nUID: ${account.uid}\nMode: ${modeLabel}`);
      if (cmd === '/dompet') return reply(chatId, formatWalletsText(account.wallets));
      if (cmd === '/start' || cmd === '/help') {
        if (readOnly) return reply(chatId, readOnlyNotice);
        return reply(chatId, [
          'Tulis satu transaksi per pesan. Contoh: “Hari ini aku belanja 10rb buat makan” atau “Tadi dapat uang 100rb”.',
          '/akun — cek akun Genggam Dana yang terhubung',
          '/dompet — daftar sumber dana milik Anda',
          '/saldo — total saldo, tunai, digital, dan rincian dompet',
          '/harian — ringkasan arus kas hari ini (WIB)',
          '/bulanan — ringkasan arus kas bulan ini (WIB)',
          '/riwayat — riwayat transaksi',
          '/batal — batalkan input yang masih dilengkapi',
        ].join('\n'));
      }
      if (cmd === '/batal') {
        store.clearIncompleteContext(chatId);
        return reply(chatId, 'Input yang sedang dilengkapi dibatalkan. Untuk konfirmasi, gunakan tombol Batal.');
      }
      if (cmd === '/riwayat') {
        let items;
        try { items = await accountService.history(msg.chat, msg.from); }
        catch (err) {
          logFirebase('history', err);
          return reply(chatId, unavailable);
        }
        if (!items) return reply(chatId, denied);
        const rows = items.map((item) => summary({ ...item, categoryLabel: item.categoryId ?? 'Transfer',
          walletName: item.walletId, dateLabel: formatWibDateLabel(wibDate(item.occurredAt.toDate())) }));
        return reply(chatId, rows.length ? `Riwayat transaksi\n\n${rows.join('\n\n')}` : 'Belum ada transaksi.');
      }
      return reply(chatId, 'Perintah tidak dikenal. Ketik /help.');
    }

    const context = store.getIncompleteContext(chatId);
    const baseDraft = context?.ownerUid === account.uid ? context : null;
    if (!Number.isInteger(msg.date) || msg.date <= 0 || msg.date > 253402275599) {
      return reply(chatId, 'Waktu kirim tidak valid. Kirim ulang transaksi.');
    }
    const now = new Date(msg.date * 1000);
    const standalone = parseTransactionMessage(text, { now });
    const mergeDraft = baseDraft && standalone.status === 'incomplete';
    const parsed = mergeDraft ? parseTransactionMessage(text, { now, baseDraft }) : standalone;
    const referenceDate = mergeDraft && baseDraft.dateExplicit && !standalone.dateExplicit
      ? baseDraft.referenceDate : msg.date;
    if (parsed.status === 'ambiguous') return reply(chatId, `Perlu klarifikasi:\n${parsed.prompt}\nKirim ulang transaksi yang sudah diperjelas, atau ketik /batal.`);
    if (parsed.status === 'incomplete') {
      store.setIncompleteContext(chatId, { ...parsed, referenceDate, ownerUid: account.uid });
      return reply(chatId, parsed.prompt);
    }

    const activeWallets = (account.wallets ?? []).filter((w) => w.active);
    if (activeWallets.length === 0) {
      return reply(chatId, 'Belum ada sumber dana aktif pada akun Anda. Aktifkan dompet terlebih dahulu di aplikasi Android.');
    }

    const sentAt = new Date(referenceDate * 1000);
    const occurredAtSeconds = parsed.dateWib === wibDate(sentAt) ? referenceDate
      : Date.parse(`${parsed.dateWib}T00:00:00+07:00`) / 1000;
    let result;
    try { result = await accountService.openDraft(msg.chat, msg.from, msg.message_id, { ...parsed, occurredAtSeconds }); }
    catch (err) { logFirebase('openDraft', err); return reply(chatId, unavailable); }
    if (!result) return reply(chatId, denied);
    if (result.outcome === 'resume') {
      store.clearIncompleteContext(chatId);
      return reply(chatId, `Konfirmasi transaksi\n\n${summary(result.draft)}`, {
        reply_markup: confirmKeyboard(result.draft.draftId),
      });
    }
    if (result.outcome !== 'opened') return reply(chatId, labels[result.outcome]);
    const { draft } = result;
    store.clearIncompleteContext(chatId);
    return reply(chatId, `Pilih sumber dana:\n\n${summary(draft)}`, {
      reply_markup: walletKeyboard(draft.draftId, activeWallets),
    });
  }

  async function callback(query) {
    const chat = query.message?.chat;
    if (!permitted(chat, query.from)) return;
    const answer = (text) => safe('answerCallbackQuery', () => telegram.answerCallbackQuery(query.id, text));
    const edit = (text, reply_markup) => safe('editMessageText', () => telegram.editMessageText(
      chat.id, query.message.message_id, text, { reply_markup }));
    if (readOnly) return answer(readOnlyNotice);
    const match = /^(wallet|save|cancel):(tg_[1-9]\d{0,15}_[1-9]\d{0,15})(?::([a-z_]{1,20}))?$/.exec(query.data ?? '');
    if (!match || (match[1] === 'wallet') !== Boolean(match[3])) return answer('Tombol tidak valid.');
    const [, action, id, walletId] = match;
    let result;
    try { result = await accountService.act(chat, query.from, id, action, walletId); }
    catch (err) {
      logFirebase(action, err);
      if (!await answer(unavailable)) await reply(chat.id, unavailable);
      return;
    }
    if (!result) return answer(denied);
    const { outcome, draft } = result;
    if (outcome === 'wallet_selected') {
      await answer();
      const text = `Konfirmasi transaksi\n\n${summary(draft)}`;
      const keyboard = confirmKeyboard(id);
      if (!await edit(text, keyboard)) await reply(chat.id, text, { reply_markup: keyboard });
      return;
    }
    const notice = labels[outcome];
    const answered = await answer(notice);
    if (['saved', 'already_saved', 'already_processed', 'cancelled', 'already_cancelled', 'expired', 'not_found'].includes(outcome)) {
      if (!await edit(notice, { inline_keyboard: [] }) && !answered) await reply(chat.id, notice);
    }
  }

  async function handleUpdate(update) {
    if (!update || store.hasSeenUpdate(update.update_id)) return;
    if (update.message) await message(update.message);
    else if (update.callback_query) await callback(update.callback_query);
  }

  return { handleUpdate, store };
}

module.exports = { createBotHandler };
