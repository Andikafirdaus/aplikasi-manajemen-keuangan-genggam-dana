const test = require('node:test');
const assert = require('node:assert/strict');
const { readFileSync } = require('node:fs');
const { resolve } = require('node:path');
const { initializeTestEnvironment, assertFails, assertSucceeds } = require('@firebase/rules-unit-testing');
const { Timestamp, doc, collection, getDocFromServer, getDocsFromServer, setDoc, updateDoc, deleteDoc, serverTimestamp, writeBatch, runTransaction } = require('firebase/firestore');

const PROJECT = 'demo-genggam-dana-reset';
const RULES = readFileSync(resolve(__dirname, '../../firestore.rules'), 'utf8');
const PORT = Number(process.env.FIREBASE_FIRESTORE_PORT || 8180);
const ref = (db, path) => doc(db, `users/owner/${path}`);
const wallet = (providerId, type, active) => ({ providerId, type, active, openingBalance: 1000, createdAt: Timestamp.fromMillis(1000) });
const fixtures = {
  'wallets/cash': wallet('cash', 'cash', true),
  'wallets/bca': wallet('bca', 'bank', false),
  'wallets/dana': wallet('dana', 'ewallet', true),
};
const tx = index => {
  const type = ['income', 'expense', 'transfer'][index % 3];
  return { type, walletId: 'cash', amount: index + 1, note: '',
    occurredAt: Timestamp.fromMillis(2000), createdAt: Timestamp.fromMillis(2000),
    ...(type === 'transfer' ? { destinationWalletId: 'dana' } : { categoryId: type === 'income' ? 'salary' : 'food' }) };
};
const budget = { limitAmount: 1000, createdAt: Timestamp.fromMillis(1000), updatedAt: Timestamp.fromMillis(1000) };

async function environment(rules = RULES) {
  return initializeTestEnvironment({ projectId: PROJECT, firestore: { host: '127.0.0.1', port: PORT, rules } });
}
function account(env, uid) {
  return env.authenticatedContext(uid, { email: `${uid}@example.test`, email_verified: true,
    firebase: { sign_in_provider: 'google.com' } }).firestore();
}
async function seed(env, txCount) {
  await env.withSecurityRulesDisabled(async context => {
    const db = context.firestore();
    const batch = writeBatch(db);
    batch.set(doc(db, 'allowed_accounts/owner@example.test'), { role: 'user', enabled: true });
    batch.set(doc(db, 'allowed_accounts/admin@example.test'), { role: 'admin', enabled: true });
    batch.set(doc(db, 'partner_admin_links/owner'), { enabled: true, adminUid: 'admin', adminEmail: 'admin@example.test' });
    batch.set(doc(db, 'admin_partner_links/admin'), { enabled: true, partnerUid: 'owner' });
    batch.set(doc(db, 'users/owner'), { displayName: 'Owner', currency: 'IDR', onboardingCompleted: true, createdAt: Timestamp.fromMillis(1000) });
    for (const [path, fields] of Object.entries(fixtures)) batch.set(ref(db, path), fields);
    batch.set(ref(db, 'budgets/2026-12'), budget);
    for (let i = 0; i < txCount; i++) batch.set(ref(db, `transactions/tx${i}`), tx(i));
    await batch.commit();
  });
}

async function assertWallets(db, zeroed) {
  for (const [path, expected] of Object.entries(fixtures)) {
    const actual = (await getDocFromServer(ref(db, path))).data();
    assert.ok(actual.createdAt.isEqual(expected.createdAt));
    assert.deepEqual({ ...actual, createdAt: null }, { ...expected, createdAt: null, openingBalance: zeroed ? 0 : 1000 });
  }
}

test('prepare reads ledger collections but fails on Telegram receipt without its rule', async () => {
  async function prepareReads(db) {
    for (const name of ['transactions', 'wallets', 'budgets']) {
      assert.ok((await getDocsFromServer(collection(db, `users/owner/${name}`))).size > 0);
    }
  }
  const path = 'telegramTransactionReceipts/tg_101_501';
  const oldRules = RULES.replace(/      match \/telegramTransactionReceipts\/\{transactionId\} \{[\s\S]*?\n      \}\r?\n/, '');
  assert.notEqual(oldRules, RULES, 'diagnostic fixture must omit the receipt rule');
  for (const rules of [oldRules, RULES]) {
    const env = await environment(rules);
    try {
      await seed(env, 0);
      await env.withSecurityRulesDisabled(ctx => setDoc(ref(ctx.firestore(), 'transactions/tg_101_501'), tx(0)));
      const owner = account(env, 'owner');
      await prepareReads(owner);
      if (rules === oldRules) {
        await assert.rejects(getDocFromServer(ref(owner, path)), { code: 'permission-denied' });
      } else {
        assert.equal((await getDocFromServer(ref(owner, path))).exists(), false);
        await assert.rejects(getDocFromServer(ref(account(env, 'admin'), path)), { code: 'permission-denied' });
      }
    } finally { await env.cleanup(); }
  }
});

test('wallet reset grants only owner zeroing, not mixed updates or linked admin writes', async () => {
  const env = await environment();
  try {
    await seed(env, 0);
    const owner = account(env, 'owner');
    const admin = account(env, 'admin');
    assert.equal((await getDocFromServer(ref(admin, 'wallets/bca'))).get('openingBalance'), 1000);
    await assertFails(updateDoc(ref(admin, 'wallets/bca'), { openingBalance: 0 }));
    for (const fields of [{ openingBalance: 1 }, { openingBalance: -1 }, { openingBalance: '0' },
      { openingBalance: 0, active: true }, { openingBalance: 0, providerId: 'bni' },
      { openingBalance: 0, type: 'cash' }, { openingBalance: 0, createdAt: Timestamp.now() },
      { openingBalance: 0, extra: true }]) {
      await assertFails(updateDoc(ref(owner, 'wallets/bca'), fields));
    }
    await assertFails(updateDoc(ref(owner, 'wallets/cash'), { active: false }));
    await assertFails(updateDoc(ref(owner, 'wallets/cash'), { openingBalance: 0, active: false }));
    for (const path of Object.keys(fixtures)) await assertSucceeds(updateDoc(ref(owner, path), { openingBalance: 0 }));
    await assertWallets(owner, true);
    await assertSucceeds(updateDoc(ref(owner, 'wallets/bca'), { active: true }));
    assert.equal((await getDocFromServer(ref(owner, 'wallets/bca'))).get('active'), true);
  } finally { await env.cleanup(); }
});

test('Telegram legacy receipt can only be created alongside its owner transaction deletion', async () => {
  const env = await environment();
  try {
    await seed(env, 0);
    const ids = ['tg_101_501', 'tg_101_502', 'tg_0_1'];
    await env.withSecurityRulesDisabled(async context => {
      const db = context.firestore();
      for (const id of ids) await setDoc(ref(db, `transactions/${id}`), tx(0));
    });
    const owner = account(env, 'owner');
    const admin = account(env, 'admin');
    const transaction = id => ref(owner, `transactions/${id}`);
    const receipt = id => ref(owner, `telegramTransactionReceipts/${id}`);
    const fields = () => ({ createdAt: serverTimestamp() });
    const removeWithReceipt = (id, data) => {
      const batch = writeBatch(owner);
      batch.set(receipt(id), data);
      batch.delete(transaction(id));
      return batch.commit();
    };
    await assertFails(setDoc(receipt(ids[0]), fields()));
    await assertFails(removeWithReceipt('tg_101_999', fields()));
    await assertFails(removeWithReceipt(ids[2], fields()));
    await assertFails(removeWithReceipt(ids[0], { ...fields(), amount: 1 }));
    assert.ok((await getDocFromServer(transaction(ids[0]))).exists());
    assert.ok(!(await getDocFromServer(receipt(ids[0]))).exists());
    await assertSucceeds(removeWithReceipt(ids[0], fields()));
    assert.ok(!(await getDocFromServer(transaction(ids[0]))).exists());
    assert.deepEqual(Object.keys((await getDocFromServer(receipt(ids[0]))).data()), ['createdAt']);
    const partnerReceipt = ref(admin, `telegramTransactionReceipts/${ids[0]}`);
    await assertFails(getDocFromServer(partnerReceipt));
    await assertFails(setDoc(partnerReceipt, fields()));
    const crossUid = writeBatch(admin);
    crossUid.set(ref(admin, `telegramTransactionReceipts/${ids[1]}`), fields());
    crossUid.delete(ref(admin, `transactions/${ids[1]}`));
    await assertFails(crossUid.commit());
    await assertFails(updateDoc(receipt(ids[0]), fields()));
    await assertFails(deleteDoc(receipt(ids[0])));
    // Old apps can still delete; an unreceipted legacy row deleted by them remains a known gap.
    await assertSucceeds(deleteDoc(transaction(ids[1])));
    assert.ok(!(await getDocFromServer(receipt(ids[1]))).exists());
  } finally { await env.cleanup(); }
});

test('mixed reset preserves an existing Telegram receipt and creates the legacy receipt atomically', async () => {
  const env = await environment();
  try {
    await seed(env, 1);
    const legacyId = 'tg_101_601';
    const processedId = 'tg_101_602';
    const oldTimestamp = Timestamp.fromMillis(1000);
    await env.withSecurityRulesDisabled(async context => {
      const db = context.firestore();
      for (const id of [legacyId, processedId]) await setDoc(ref(db, `transactions/${id}`), tx(0));
      await setDoc(ref(db, `telegramTransactionReceipts/${processedId}`), { createdAt: oldTimestamp });
    });
    const owner = account(env, 'owner');
    const ledger = ['transactions/tx0', `transactions/${legacyId}`, `transactions/${processedId}`, 'budgets/2026-12'];
    const legacy = ref(owner, `telegramTransactionReceipts/${legacyId}`);
    const processed = ref(owner, `telegramTransactionReceipts/${processedId}`);
    await assertSucceeds(runTransaction(owner, async operation => {
      for (const path of ledger.concat(Object.keys(fixtures))) assert.ok((await operation.get(ref(owner, path))).exists());
      assert.equal((await operation.get(legacy)).exists(), false);
      assert.equal((await operation.get(processed)).exists(), true);
      operation.set(legacy, { createdAt: serverTimestamp() });
      for (const path of ledger) operation.delete(ref(owner, path));
      for (const path of Object.keys(fixtures)) operation.update(ref(owner, path), { openingBalance: 0 });
    }, { maxAttempts: 1 }));
    for (const path of ledger) assert.equal((await getDocFromServer(ref(owner, path))).exists(), false);
    assert.ok((await getDocFromServer(legacy)).get('createdAt') instanceof Timestamp);
    assert.ok((await getDocFromServer(processed)).get('createdAt').isEqual(oldTimestamp));
    await assertWallets(owner, true);
  } finally { await env.cleanup(); }
});

function atomicReset(db, txCount, invalid = false) {
  const removals = Array.from({ length: txCount }, (_, i) => ref(db, `transactions/tx${i}`));
  removals.push(ref(db, 'budgets/2026-12'));
  const wallets = Object.keys(fixtures).map(path => ref(db, path));
  return runTransaction(db, async operation => {
    for (const document of removals.concat(wallets)) assert.ok((await operation.get(document)).exists());
    for (const document of removals) operation.delete(document);
    for (const document of wallets) {
      operation.update(document, { openingBalance: invalid && document.id === 'cash' ? 1 : 0 });
    }
  }, { maxAttempts: 1 });
}

async function assertRemovals(db, txCount, deleted) {
  for (let i = 0; i < txCount; i++) {
    assert.equal((await getDocFromServer(ref(db, `transactions/tx${i}`))).exists(), !deleted);
  }
  assert.equal((await getDocFromServer(ref(db, 'budgets/2026-12'))).exists(), !deleted);
}

test('atomic reset at the app limit and probe rule capacity above it', async t => {
  const env = await environment();
  try {
    const owner = account(env, 'owner');
    // Three wallet updates and one budget delete are included in each write count.
    for (const writes of [20, 21, 100]) {
      const txCount = writes - 4;
      await env.clearFirestore();
      await seed(env, txCount);
      if (writes === 20) {
        await assertFails(atomicReset(owner, txCount, true));
        await assertWallets(owner, false);
        await assertRemovals(owner, txCount, false);
        await assertSucceeds(atomicReset(owner, txCount));
        await assertWallets(owner, true);
        await assertRemovals(owner, txCount, true);
      } else {
        let committed = true;
        try { await atomicReset(owner, txCount); }
        catch (failure) {
          assert.equal(failure.code, 'permission-denied');
          committed = false;
        }
        t.diagnostic(`${writes} writes (capacity probe): ${committed ? 'committed' : 'denied atomically'}`);
        await assertWallets(owner, committed);
        await assertRemovals(owner, txCount, committed);
      }
    }
  } finally { await env.cleanup(); }
});
