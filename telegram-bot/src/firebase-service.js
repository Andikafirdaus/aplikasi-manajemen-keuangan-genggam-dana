'use strict';

const { initializeApp, deleteApp, applicationDefault } = require('firebase-admin/app');
const { getAuth } = require('firebase-admin/auth');
const { getFirestore, Timestamp } = require('firebase-admin/firestore');

const { readFirebaseConfig } = require('./firebase-config');
const { createLedger } = require('./ledger');
const { periodBounds, calculateBalance, calculateCashFlow } = require('./reports');

const wallets = new Map([
  ['cash', ['Cash', 'cash']],
  ...Object.entries({ bri: 'BRI', bca: 'BCA', bni: 'BNI', mandiri: 'Mandiri', seabank: 'SeaBank', bank_jago: 'Bank Jago' })
    .map(([id, name]) => [id, [name, 'bank']]),
  ...Object.entries({ dana: 'DANA', gopay: 'GoPay', ovo: 'OVO', shopeepay: 'ShopeePay', linkaja: 'LinkAja' })
    .map(([id, name]) => [id, [name, 'ewallet']]),
]);

function createFirebaseClients() {
  const config = readFirebaseConfig();
  const options = config.mode === 'production'
    ? { projectId: config.projectId, credential: applicationDefault() }
    : { projectId: config.projectId };
  const app = initializeApp(options, 'genggam-dana-bot');
  const auth = getAuth(app);
  const firestore = getFirestore(app);
  firestore.settings({ useBigInt: true });
  function createPushSender() {
    if (config.mode !== 'production' || !config.writesEnabled) throw new Error('FCM nyata tidak tersedia dalam mode ini.');
    const { createFcmSender } = require('./fcm-sender');
    return createFcmSender({ projectId: config.projectId, credential: app.options.credential });
  }
  return { auth, firestore, createPushSender, writesEnabled: config.writesEnabled, mode: config.mode, close: () => deleteApp(app) };
}

function createAccountService({ auth, firestore, chatUidMap, writesEnabled = false, now }) {
  // Never accept a UID or document path from a Telegram command or callback.
  async function withAccount(chat, from, operation, options) {
    const id = String(chat?.id);
    const uid = chatUidMap.get(id);
    if (chat?.type !== 'private' || from?.is_bot || String(from?.id) !== id || !uid) return null;
    let user;
    try {
      user = await auth.getUser(uid);
    } catch (err) {
      if (err.code === 'auth/user-not-found') return null;
      throw err;
    }
    if (user.uid !== uid || user.disabled || user.emailVerified !== true || !/^[^/\s]+@[^/\s]+$/.test(user.email ?? '')
      || !user.providerData.some((provider) => provider.providerId === 'google.com')) return null;

    const root = firestore.collection('users').doc(uid);
    return firestore.runTransaction(async (tx) => {
      const allow = (await tx.get(firestore.collection('allowed_accounts').doc(user.email))).data();
      if (allow?.enabled !== true || !['user', 'admin'].includes(allow.role)) return null;
      const profile = (await tx.get(root)).data();
      if (profile?.onboardingCompleted !== true || profile.currency !== 'IDR'
        || typeof profile.displayName !== 'string' || !profile.displayName.trim() || profile.displayName.length > 60) return null;
      return operation(tx, root, { uid, displayName: profile.displayName });
    }, options);
  }

  function readAccount(chat, from, includeWallets = false) {
    return withAccount(chat, from, async (tx, root, result) => {
      if (includeWallets) {
        const snapshot = await tx.get(root.collection('wallets'));
        result.wallets = snapshot.docs.flatMap((doc) => {
          const metadata = wallets.get(doc.id);
          const data = doc.data();
          if (!metadata || doc.id !== data.providerId || data.type !== metadata[1] || typeof data.active !== 'boolean') return [];
          return [{ id: doc.id, name: metadata[0], active: data.active }];
        });
      }
      return result;
    }, { readOnly: true });
  }
  function report(kind, chat, from, reference = new Date()) {
    return withAccount(chat, from, async (tx, root) => {
      const transactions = root.collection('transactions');
      if (kind === 'saldo') {
        const snapshot = await tx.get(root.collection('wallets'));
        const sources = snapshot.docs.map((doc) => {
          const metadata = wallets.get(doc.id);
          const { providerId, type, active, openingBalance } = doc.data();
          if (!metadata || doc.id !== providerId || type !== metadata[1] || typeof active !== 'boolean'
            || typeof openingBalance !== 'bigint' || openingBalance < 0n) throw new TypeError('Data dompet laporan tidak valid.');
          return { id: doc.id, name: metadata[0], type, active, openingBalance };
        });
        const rows = await tx.get(transactions.select('type', 'amount', 'walletId', 'destinationWalletId'));
        return calculateBalance(sources, rows.docs.map((doc) => doc.data()));
      }
      const { start, end, label } = periodBounds(kind, reference);
      const rows = await tx.get(transactions.where('occurredAt', '>=', Timestamp.fromDate(start))
        .where('occurredAt', '<', Timestamp.fromDate(end)).select('type', 'amount', 'categoryId'));
      const items = rows.docs.map((doc) => doc.data());
      const customIds = new Set(items.filter(({ type, categoryId }) => type === 'expense' && typeof categoryId === 'string'
        && /^custom_[A-Za-z0-9_-]{1,100}$/.test(categoryId)).map(({ categoryId }) => categoryId));
      const names = new Map();
      if (customIds.size) {
        const refs = [...customIds].map((id) => root.collection('categories').doc(id));
        const categories = await tx.getAll(...refs, { fieldMask: ['type', 'name'] });
        for (const doc of categories) {
          const { name, type } = doc.data() ?? {};
          if (type === 'expense' && typeof name === 'string' && name.trim() && name.length <= 40) {
            names.set(doc.id, name.replace(/\s+/g, ' ').trim());
          }
        }
      }
      return { ...calculateCashFlow(items, names), label };
    }, { readOnly: true });
  }

  return { readAccount, report, writesEnabled, ...createLedger({ withAccount, walletCatalog: wallets, writesEnabled, now }) };
}

module.exports = { createFirebaseClients, createAccountService };
