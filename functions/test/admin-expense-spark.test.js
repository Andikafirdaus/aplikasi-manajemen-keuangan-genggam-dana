const test = require('node:test');
const assert = require('node:assert/strict');
const { readFileSync } = require('node:fs');
const { resolve } = require('node:path');
const { initializeApp, deleteApp } = require('firebase/app');
const { getAuth, connectAuthEmulator, signInWithCredential, GoogleAuthProvider } = require('firebase/auth');
const { getFirestore, connectFirestoreEmulator, Timestamp, doc, getDoc, getDocs, collection, query, where, updateDoc, writeBatch, serverTimestamp } = require('firebase/firestore');
const { initializeTestEnvironment } = require('@firebase/rules-unit-testing');

const PROJECT = 'demo-genggam-dana';
const MONTH = '2026-12';
const SUMMARY_ID = `partner_${MONTH}`;
const RULES = readFileSync(resolve(__dirname, '../../firestore.rules'), 'utf8');
const token = (sub, email) => 'eyJhbGciOiJub25lIn0.' + Buffer.from(JSON.stringify({ sub, email, email_verified: true })).toString('base64url') + '.';
const fail = p => assert.rejects(p, e => e?.code === 'permission-denied');

async function signIn(name, email) {
  const app = initializeApp({ projectId: PROJECT, apiKey: 'demo' }, name);
  const auth = getAuth(app);
  connectAuthEmulator(auth, 'http://127.0.0.1:9199', { disableWarnings: true });
  const cred = await signInWithCredential(auth, GoogleAuthProvider.credential(token(name, email)));
  const db = getFirestore(app);
  connectFirestoreEmulator(db, '127.0.0.1', 8180);
  return { app, uid: cred.user.uid, db };
}

test('Spark shared expense summary with Auth + Firestore Emulator', async () => {
  const env = await initializeTestEnvironment({ projectId: PROJECT, firestore: { host: '127.0.0.1', port: 8180, rules: RULES } });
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
      await setDoc(doc(db, `users/${partner.uid}/transactions/tx1`), {
        type: 'expense', walletId: 'cash', amount: 25500, categoryId: 'food',
        occurredAt: Timestamp.fromDate(new Date('2026-12-15T10:00:00Z')), note: 'rahasia', createdAt: Timestamp.now()
      });
      await setDoc(doc(db, `partner_admin_links/${partner.uid}`), { enabled: true, adminUid: admin.uid, adminEmail: 'admin@example.test' });
      await setDoc(doc(db, `admin_partner_links/${admin.uid}`), { enabled: true, partnerUid: partner.uid });
    });

    const summaryId = `${partner.uid}_${MONTH}`;
    await fail(getDoc(doc(admin.db, `users/${partner.uid}/transactions/tx1`)));
    await fail(getDoc(doc(admin.db, `shared_expense_summaries/${summaryId}`)));
    assert.equal((await getDoc(doc(partner.db, `users/${partner.uid}/transactions/tx1`))).data().note, 'rahasia');

    const version = '11111111-1111-4111-8111-111111111111';
    const batch = writeBatch(partner.db);
    batch.set(doc(partner.db, `shared_expense_summaries/${summaryId}`), {
      ownerUid: partner.uid, adminUid: admin.uid, month: MONTH, active: true,
      version, total: 25500, count: 1, publishedAt: serverTimestamp()
    });
    batch.set(doc(partner.db, `shared_expense_summaries/${summaryId}/items/0`), {
      version, date: '2026-12-15', category: 'Makan', amount: 25500
    });
    await batch.commit();

    const snap = await getDoc(doc(admin.db, `shared_expense_summaries/${summaryId}`));
    assert.equal(snap.data().total, 25500);
    assert.equal(snap.data().count, 1);
    assert.ok(snap.data().publishedAt);
    const items = await getDocs(query(collection(admin.db, `shared_expense_summaries/${summaryId}/items`), where('version', '==', version)));
    assert.deepEqual(items.docs.map(d => d.data()), [{ version, date: '2026-12-15', category: 'Makan', amount: 25500 }]);

    await fail(getDoc(doc(other.db, `shared_expense_summaries/${summaryId}`)));
    await fail(getDocs(collection(other.db, `shared_expense_summaries/${summaryId}/items`)));
    await fail(updateDoc(doc(other.db, `shared_expense_summaries/${summaryId}`), { active: false }));
    await fail(updateDoc(doc(admin.db, `shared_expense_summaries/${summaryId}`), { active: false }));

    await updateDoc(doc(partner.db, `shared_expense_summaries/${summaryId}`), { active: false });
    await fail(getDoc(doc(admin.db, `shared_expense_summaries/${summaryId}`)));
    await fail(getDocs(query(collection(admin.db, `shared_expense_summaries/${summaryId}/items`), where('version', '==', version))));
    assert.equal((await getDoc(doc(partner.db, `users/${partner.uid}/transactions/tx1`))).data().amount, 25500);
  } finally {
    await Promise.all(apps.map(deleteApp));
    await env.cleanup();
  }
});
