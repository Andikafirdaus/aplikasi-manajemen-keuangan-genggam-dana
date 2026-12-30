const test = require('node:test');
const assert = require('node:assert/strict');
const { readFileSync } = require('node:fs');
const { resolve } = require('node:path');
const { initializeApp, deleteApp } = require('firebase/app');
const { getAuth, connectAuthEmulator, signInWithCredential, GoogleAuthProvider } = require('firebase/auth');
const { getFirestore, connectFirestoreEmulator, Timestamp, doc, getDoc, getDocs, collection, query, where, onSnapshot, updateDoc, deleteDoc, setDoc, writeBatch, serverTimestamp } = require('firebase/firestore');
const { initializeTestEnvironment } = require('@firebase/rules-unit-testing');

const PROJECT = 'demo-genggam-dana';
const MONTH = '2026-12';
const SUMMARY_ID = `partner_${MONTH}`;
const RULES = readFileSync(resolve(__dirname, '../../firestore.rules'), 'utf8');
const AUTH_PORT = Number(process.env.FIREBASE_AUTH_PORT || 9199);
const FIRESTORE_PORT = Number(process.env.FIREBASE_FIRESTORE_PORT || 8180);
const token = (sub, email) => 'eyJhbGciOiJub25lIn0.' + Buffer.from(JSON.stringify({ sub, email, email_verified: true, firebase: { sign_in_provider: 'google.com' } })).toString('base64url') + '.';
const fail = p => assert.rejects(p, e => e?.code === 'permission-denied');

async function signIn(name, email) {
  const app = initializeApp({ projectId: PROJECT, apiKey: 'demo' }, name);
  const auth = getAuth(app);
  connectAuthEmulator(auth, `http://127.0.0.1:${AUTH_PORT}`, { disableWarnings: true });
  const cred = await signInWithCredential(auth, GoogleAuthProvider.credential(token(name, email)));
  const db = getFirestore(app);
  connectFirestoreEmulator(db, '127.0.0.1', FIRESTORE_PORT);
  return { app, uid: cred.user.uid, db };
}

test('Spark linked admin read-only ledger and live updates with Auth + Firestore Emulator', async () => {
  const env = await initializeTestEnvironment({ projectId: PROJECT, firestore: { host: '127.0.0.1', port: FIRESTORE_PORT, rules: RULES } });
  const apps = [];
  try {
    const partner = await signIn('partner', 'partner@example.test');
    const admin = await signIn('admin', 'admin@example.test');
    const other = await signIn('other', 'other@example.test');
    apps.push(partner.app, admin.app, other.app);

    await env.withSecurityRulesDisabled(async ctx => {
      const db = ctx.firestore();
      const { setDoc } = require('firebase/firestore');
      await setDoc(doc(db, 'allowed_accounts/admin@example.test'), { enabled: true, role: 'admin' });
      await setDoc(doc(db, 'allowed_accounts/partner@example.test'), { enabled: true, role: 'user' });
      await setDoc(doc(db, 'allowed_accounts/other@example.test'), { enabled: true, role: 'admin' });
      await setDoc(doc(db, `users/${partner.uid}`), { displayName: 'Pasangan', currency: 'IDR', onboardingCompleted: true, createdAt: Timestamp.now() });
      await setDoc(doc(db, `users/${partner.uid}/wallets/cash`), { providerId: 'cash', type: 'cash', openingBalance: 0, active: true, createdAt: Timestamp.now() });
      await setDoc(doc(db, `users/${partner.uid}/transactions/tx1`), {
        type: 'expense', walletId: 'cash', amount: 25500, categoryId: 'food',
        occurredAt: Timestamp.fromDate(new Date('2026-12-15T10:00:00Z')), note: 'rahasia', createdAt: Timestamp.now()
      });
      await setDoc(doc(db, `users/${partner.uid}/transactions/tx2`), {
        type: 'income', walletId: 'cash', amount: 750000, categoryId: 'salary',
        occurredAt: Timestamp.fromDate(new Date('2026-12-01T02:00:00Z')), note: 'gaji', createdAt: Timestamp.now()
      });
      await setDoc(doc(db, `users/${partner.uid}/transactions/txBeforeStart`), {
        type: 'expense', walletId: 'cash', amount: 11000, categoryId: 'food',
        occurredAt: Timestamp.fromDate(new Date('2026-11-30T16:59:59.999Z')), note: 'november akhir', createdAt: Timestamp.now()
      });
      await setDoc(doc(db, `users/${partner.uid}/transactions/txAtStart`), {
        type: 'income', walletId: 'cash', amount: 50000, categoryId: 'bonus',
        occurredAt: Timestamp.fromDate(new Date('2026-11-30T17:00:00.000Z')), note: 'awal desember wib', createdAt: Timestamp.now()
      });
      await setDoc(doc(db, `users/${partner.uid}/transactions/txBeforeEnd`), {
        type: 'expense', walletId: 'cash', amount: 14500, categoryId: 'food',
        occurredAt: Timestamp.fromDate(new Date('2026-12-31T16:59:59.999Z')), note: 'akhir desember wib', createdAt: Timestamp.now()
      });
      await setDoc(doc(db, `users/${partner.uid}/transactions/txAtEnd`), {
        type: 'income', walletId: 'cash', amount: 90000, categoryId: 'bonus',
        occurredAt: Timestamp.fromDate(new Date('2026-12-31T17:00:00.000Z')), note: 'awal januari wib', createdAt: Timestamp.now()
      });
      await setDoc(doc(db, `partner_admin_links/${partner.uid}`), { enabled: true, adminUid: admin.uid, adminEmail: 'admin@example.test' });
      await setDoc(doc(db, `admin_partner_links/${admin.uid}`), { enabled: true, partnerUid: partner.uid });
    });

    // Registrations are private to their owner UID, even between active admins.
    const id = 'c91cb93f-97e6-4d11-a920-509fcc36d223';
    const devicesPath = `deviceRegistrations/${admin.uid}/devices`;
    const device = db => doc(db, `${devicesPath}/${id}`);
    const registration = token => ({ token, updatedAt: serverTimestamp() });
    await setDoc(device(admin.db), registration('fake-fcm-token'));
    await setDoc(device(admin.db), registration('fake-rotated-token'));
    assert.equal((await getDoc(device(admin.db))).get('token'), 'fake-rotated-token');
    assert.equal((await getDocs(collection(admin.db, devicesPath))).size, 1);
    for (const stranger of [other.db, partner.db, env.unauthenticatedContext().firestore()]) {
      await fail(getDoc(device(stranger)));
      await fail(getDocs(collection(stranger, devicesPath)));
      await fail(setDoc(device(stranger), registration('another-token')));
      await fail(deleteDoc(device(stranger)));
    }
    await fail(setDoc(doc(partner.db, `deviceRegistrations/${partner.uid}/devices/${id}`), registration('regular-user')));
    await fail(setDoc(device(admin.db), registration('')));
    await fail(setDoc(device(admin.db), { ...registration('valid'), amount: 100 }));
    await fail(setDoc(device(admin.db), { token: 'valid', updatedAt: Timestamp.now() }));
    await fail(setDoc(doc(admin.db, `${devicesPath}/invalid-id`), registration('valid')));
    await deleteDoc(device(admin.db));
    assert.equal((await getDoc(device(admin.db))).exists(), false);
    const otherDevice = doc(other.db, `deviceRegistrations/${other.uid}/devices/${id}`);
    await setDoc(otherDevice, registration('revoked-test'));
    await env.withSecurityRulesDisabled(ctx => updateDoc(doc(ctx.firestore(), 'allowed_accounts/other@example.test'), { enabled: false }));
    await fail(getDoc(otherDevice));
    await fail(setDoc(otherDevice, registration('must-not-update')));
    await deleteDoc(otherDevice);
    await env.withSecurityRulesDisabled(ctx => updateDoc(doc(ctx.firestore(), 'allowed_accounts/other@example.test'), { enabled: true }));

    // Even the linked Android admin cannot tamper with backend FCM state.
    const privatePushPaths = [
      'partnerPushState/transactions',
      `partnerPushClaims/${partner.uid}/transactions/tx1/devices/${id}`,
      `partnerPushClaims/${partner.uid}/rejections/${admin.uid}/devices/${id}/versions/1_0`,
    ];
    for (const path of privatePushPaths) {
      await env.withSecurityRulesDisabled(ctx => setDoc(doc(ctx.firestore(), path), { marker: true }));
      for (const client of [admin.db, partner.db, other.db, env.unauthenticatedContext().firestore()]) {
        const ref = doc(client, path);
        await fail(getDoc(ref));
        await fail(getDocs(ref.parent));
        await fail(setDoc(doc(ref.parent, 'forged'), { marker: true }));
        await fail(updateDoc(ref, { marker: false }));
        await fail(deleteDoc(ref));
      }
    }

    const summaryId = `${partner.uid}_${MONTH}`;
    const monthStart = Timestamp.fromDate(new Date('2026-11-30T17:00:00.000Z'));
    const monthEnd = Timestamp.fromDate(new Date('2026-12-31T17:00:00.000Z'));
    const liveQuery = (db, uid) => query(collection(db, `users/${uid}/transactions`),
      where('type', 'in', ['income', 'expense']), where('occurredAt', '>=', monthStart), where('occurredAt', '<', monthEnd));
    const adminTransactions = await getDocs(liveQuery(admin.db, partner.uid));
    assert.deepEqual(adminTransactions.docs.map(d => d.id).sort(), ['tx1', 'tx2', 'txAtStart', 'txBeforeEnd']);
    assert.deepEqual(adminTransactions.docs.map(d => d.data().type).sort(), ['expense', 'expense', 'income', 'income']);
    const waitForSnapshot = (db, q, predicate, timeoutMs = 15000) => new Promise((resolve, reject) => {
      const timer = setTimeout(() => { unsub(); reject(new Error('Timed out waiting for snapshot')); }, timeoutMs);
      const unsub = onSnapshot(q, snap => { if (predicate(snap)) { clearTimeout(timer); unsub(); resolve(snap); } }, err => { clearTimeout(timer); unsub(); reject(err); });
    });
    const snapshotTypes = snap => snap.docs.map(d => d.data().type).sort();
    const totals = snap => ({ income: snap.docs.filter(d => d.data().type === 'income').reduce((sum, d) => sum + Number(d.data().amount), 0), expense: snap.docs.filter(d => d.data().type === 'expense').reduce((sum, d) => sum + Number(d.data().amount), 0) });
    const listener = await waitForSnapshot(admin.db, liveQuery(admin.db, partner.uid), s => s.docs.length === 4);
    assert.deepEqual(snapshotTypes(listener), ['expense', 'expense', 'income', 'income']);
    assert.deepEqual(totals(listener), { income: 800000, expense: 40000 });
    await setDoc(doc(partner.db, `users/${partner.uid}/transactions/tx3`), { type: 'expense', walletId: 'cash', amount: 32000, categoryId: 'transport', occurredAt: Timestamp.fromDate(new Date('2026-12-16T09:00:00Z')), note: 'tambah real-time', createdAt: serverTimestamp() });
    let updated = await waitForSnapshot(admin.db, liveQuery(admin.db, partner.uid), s => s.docs.length === 5);
    assert.deepEqual(snapshotTypes(updated), ['expense', 'expense', 'expense', 'income', 'income']);
    assert.deepEqual(totals(updated), { income: 800000, expense: 72000 });
    await updateDoc(doc(partner.db, `users/${partner.uid}/transactions/tx3`), { amount: 48000 });
    updated = await waitForSnapshot(admin.db, liveQuery(admin.db, partner.uid), s => s.docs.length === 5 && s.docs.find(d => d.id === 'tx3')?.data().amount === 48000);
    assert.deepEqual(totals(updated), { income: 800000, expense: 88000 });
    await deleteDoc(doc(partner.db, `users/${partner.uid}/transactions/tx3`));
    updated = await waitForSnapshot(admin.db, liveQuery(admin.db, partner.uid), s => s.docs.length === 4 && !s.docs.find(d => d.id === 'tx3'));
    assert.deepEqual(snapshotTypes(updated), ['expense', 'expense', 'income', 'income']);
    assert.deepEqual(totals(updated), { income: 800000, expense: 40000 });
    await fail(updateDoc(doc(admin.db, `users/${partner.uid}/transactions/tx1`), { amount: 1 }));
    await fail(deleteDoc(doc(admin.db, `users/${partner.uid}/transactions/tx1`)));
    await fail(getDoc(doc(admin.db, `shared_expense_summaries/${summaryId}`)));
    assert.equal((await getDoc(doc(partner.db, `users/${partner.uid}/transactions/tx1`))).data().note, 'rahasia');

    await fail(getDocs(liveQuery(other.db, partner.uid)));
    await fail(getDocs(liveQuery(admin.db, other.uid)));

    const root = `users/${partner.uid}`;
    const txQuery = db => query(collection(db, `${root}/transactions`), where('type', 'in', ['income', 'expense', 'transfer']));
    const walletQuery = db => collection(db, `${root}/wallets`);
    const reversePath = `partner_admin_links/${partner.uid}`;
    const transferPath = `${root}/transactions/transfer`;
    const readLedger = async db => {
      const [ws, ts] = await Promise.all([getDocs(walletQuery(db)), getDocs(txQuery(db))]);
      const balances = Object.fromEntries(ws.docs.map(w => [w.id, w.get('openingBalance')]));
      for (const row of ts.docs) {
        const t = row.data();
        balances[t.walletId] += (t.type === 'income' ? 1 : -1) * t.amount;
        if (t.type === 'transfer') balances[t.destinationWalletId] += t.amount;
      }
      return balances;
    };
    await setDoc(doc(partner.db, `${root}/wallets/bca`), {
      providerId: 'bca', type: 'bank', openingBalance: 100000, active: true, createdAt: serverTimestamp()
    });
    assert.deepEqual(await readLedger(admin.db), { bca: 100000, cash: 839000 });
    assert.deepEqual(await readLedger(admin.db), await readLedger(partner.db));
    await fail(getDocs(walletQuery(other.db)));
    await fail(getDoc(doc(other.db, reversePath)));
    await fail(getDoc(doc(admin.db, root)));
    await fail(updateDoc(doc(admin.db, `${root}/wallets/bca`), { active: false }));

    // Keep one listen registration open across create, edit and delete.
    const updates = new Map();
    const waitFor = (key, operation) => new Promise((resolve, reject) => {
      const timeout = setTimeout(() => { updates.delete(key); reject(new Error(`Missing live update: ${key}`)); }, 15000);
      updates.set(key, () => { clearTimeout(timeout); resolve(); });
      Promise.resolve().then(operation).catch(err => { clearTimeout(timeout); updates.delete(key); reject(err); });
    });
    const unsubscribe = onSnapshot(txQuery(admin.db), { includeMetadataChanges: true }, snap => {
      if (snap.metadata.fromCache) return;
      const amount = snap.docs.find(d => d.id === 'transfer')?.get('amount');
      const key = amount ?? 'absent';
      updates.get(key)?.();
      updates.delete(key);
    });
    const transfer = { type: 'transfer', walletId: 'cash', destinationWalletId: 'bca', amount: 70000,
      occurredAt: monthStart, note: '', createdAt: serverTimestamp() };
    try {
      await waitFor('absent', () => {});
      await fail(setDoc(doc(admin.db, transferPath), transfer));
      await waitFor(70000, () => setDoc(doc(partner.db, transferPath), transfer));
      assert.deepEqual(await readLedger(admin.db), { bca: 170000, cash: 769000 });
      assert.deepEqual(await readLedger(admin.db), await readLedger(partner.db));
      assert.deepEqual(totals(await getDocs(liveQuery(admin.db, partner.uid))), { income: 800000, expense: 40000 });
      await waitFor(10000, () => updateDoc(doc(partner.db, transferPath), { amount: 10000 }));
      assert.deepEqual(await readLedger(admin.db), { bca: 110000, cash: 829000 });
      await fail(deleteDoc(doc(admin.db, transferPath)));
      await waitFor('absent', () => deleteDoc(doc(partner.db, transferPath)));
      assert.deepEqual(await readLedger(admin.db), await readLedger(partner.db));
    } finally { unsubscribe(); }

    assert.equal((await getDoc(doc(admin.db, reversePath))).get('enabled'), true);
    await env.withSecurityRulesDisabled(ctx => updateDoc(doc(ctx.firestore(), reversePath), { enabled: false }));
    await fail(getDoc(doc(admin.db, reversePath)));
    await fail(getDocs(walletQuery(admin.db)));
    await fail(getDocs(txQuery(admin.db)));
    assert.deepEqual(await readLedger(partner.db), { bca: 100000, cash: 839000 });
  } finally {
    await Promise.all(apps.map(deleteApp));
    await env.cleanup();
  }
});
