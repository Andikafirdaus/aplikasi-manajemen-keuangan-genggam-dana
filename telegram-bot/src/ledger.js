'use strict';

const { FieldValue, Timestamp } = require('firebase-admin/firestore');
const { wibDate } = require('./dates');

const categories = {
  income: new Set(['salary', 'bonus', 'gift', 'other_income']),
  expense: new Set(['food', 'transport', 'shopping', 'bills', 'health', 'other_expense']),
};
const draftTtlMs = 30 * 60_000;
const receiptCollection = 'telegramTransactionReceipts';

async function processedOutcome(tx, transaction, receipt) {
  if ((await tx.get(transaction)).exists) return 'already_saved';
  return (await tx.get(receipt)).exists ? 'already_processed' : null;
}

function telegramId(chatId, messageId) {
  if (!Number.isSafeInteger(chatId) || chatId <= 0 || !Number.isSafeInteger(messageId) || messageId <= 0) return null;
  return `tg_${chatId}_${messageId}`;
}

function validDraft(draft) {
  return ['income', 'expense'].includes(draft.type) && Number.isSafeInteger(draft.amount) && draft.amount > 0
    && typeof draft.note === 'string' && draft.note.length <= 250 && /^\d{4}-\d{2}-\d{2}$/.test(draft.dateWib)
    && Number.isInteger(draft.occurredAtSeconds) && draft.occurredAtSeconds >= -62135596800
    && draft.occurredAtSeconds <= 253402300799
    && wibDate(new Date(draft.occurredAtSeconds * 1000)) === draft.dateWib;
}

function createLedger({ withAccount, walletCatalog, writesEnabled, now = Date.now }) {
  const drafts = new Map();
  const queues = new Map();
  const readOnly = { readOnly: true };

  // Serialize actions for this draft, including local state changes and Firestore commit.
  async function forDraft(id, operation) {
    const current = (queues.get(id) ?? Promise.resolve()).then(operation);
    queues.set(id, current.catch(() => {}));
    const tail = queues.get(id);
    try { return await current; } finally {
      if (queues.get(id) === tail) queues.delete(id);
    }
  }

  async function openDraft(chat, from, messageId, parsed) {
    if (writesEnabled !== true) return { outcome: 'read_only' };
    const id = telegramId(chat.id, messageId);
    if (!id || !validDraft(parsed)) return { outcome: 'invalid' };
    return forDraft(id, () => withAccount(chat, from, async (tx, root, { uid }) => {
      const outcome = await processedOutcome(tx, root.collection('transactions').doc(id), root.collection(receiptCollection).doc(id));
      if (outcome) return { outcome };
      const existing = drafts.get(id);
      if (existing?.ownerUid === uid) {
        if (existing.expiresAt <= now()) return { outcome: 'expired' };
        if (existing.status === 'cancelled') return { outcome: 'already_cancelled' };
        return { outcome: existing.status === 'pending' ? 'resume' : 'opened', draft: existing };
      }
      for (const [key, draft] of drafts) {
        if (draft.expiresAt <= now()) drafts.delete(key);
      }
      const draft = { ...parsed, draftId: id, ownerUid: uid, status: 'awaiting_wallet', expiresAt: now() + draftTtlMs };
      drafts.set(id, draft);
      return { outcome: 'opened', draft };
    }, readOnly));
  }

  async function act(chat, from, id, action, walletId) {
    if (writesEnabled !== true) return { outcome: 'read_only' };
    if (!/^tg_[1-9]\d{0,15}_[1-9]\d{0,15}$/.test(id) || !id.startsWith(`tg_${chat.id}_`)) return { outcome: 'not_found' };
    if (!['wallet', 'save', 'cancel'].includes(action)) return { outcome: 'invalid' };
    return forDraft(id, async () => {
      const result = await withAccount(chat, from, async (tx, root, { uid }) => {
        const transaction = root.collection('transactions').doc(id);
        const receipt = root.collection(receiptCollection).doc(id);
        const outcome = await processedOutcome(tx, transaction, receipt);
        if (outcome) return { outcome };
        const draft = drafts.get(id);
        if (draft?.ownerUid !== uid) return { outcome: 'not_found' };
        if (draft.expiresAt <= now()) return { outcome: 'expired' };
        if (draft.status === 'cancelled') return { outcome: 'already_cancelled' };
        if (action === 'cancel') {
          drafts.set(id, { ownerUid: uid, expiresAt: draft.expiresAt, status: 'cancelled' });
          return { outcome: 'cancelled' };
        }
        if (action === 'save' && draft.status !== 'pending') return { outcome: 'missing_wallet' };
        const selected = action === 'save' ? draft.walletId : walletId;
        if (action === 'wallet' && draft.status === 'pending' && draft.walletId !== selected) return { outcome: 'wallet_locked' };
        const meta = walletCatalog.get(selected);
        if (!meta) return { outcome: 'invalid_wallet' };
        const wallet = (await tx.get(root.collection('wallets').doc(selected))).data();
        if (wallet?.active !== true || wallet.providerId !== selected || wallet.type !== meta[1]) return { outcome: 'invalid_wallet' };
        if (action === 'wallet') {
          const updated = { ...draft, status: 'pending', walletId: selected, walletName: meta[0] };
          drafts.set(id, updated);
          return { outcome: 'wallet_selected', draft: updated };
        }
        if (!validDraft(draft)) return { outcome: 'invalid' };
        if (!categories[draft.type].has(draft.categoryId)) {
          if (!/^custom_[A-Za-z0-9_-]{1,100}$/.test(draft.categoryId)) return { outcome: 'invalid_category' };
          const category = (await tx.get(root.collection('categories').doc(draft.categoryId))).data();
          if (category?.type !== draft.type || category.archived !== false) return { outcome: 'invalid_category' };
        }
        tx.create(transaction, {
          type: draft.type, amount: draft.amount, categoryId: draft.categoryId, walletId: selected,
          occurredAt: new Timestamp(draft.occurredAtSeconds, 0),
          note: draft.note, createdAt: FieldValue.serverTimestamp(),
        });
        tx.create(receipt, { createdAt: FieldValue.serverTimestamp() });
        return { outcome: 'saved' };
      }, action === 'save' ? undefined : readOnly);
      if (result?.outcome === 'saved') drafts.delete(id);
      return result;
    });
  }

  async function history(chat, from) {
    return withAccount(chat, from, async (tx, root) => {
      const rows = await tx.get(root.collection('transactions').orderBy('createdAt', 'desc').limit(5));
      return rows.docs.map((doc) => doc.data());
    }, { readOnly: true });
  }
  return { openDraft, act, history };
}

module.exports = { createLedger };
