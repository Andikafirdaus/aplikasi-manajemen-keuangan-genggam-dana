'use strict';

const test = require('node:test');
const assert = require('node:assert/strict');
const { randomUUID } = require('node:crypto');
const { setTimeout: delay } = require('node:timers/promises');
const { FieldValue, Timestamp } = require('firebase-admin/firestore');
const { createFirebaseClients, createAccountService } = require('../src/firebase-service');
const { startPartnerPush } = require('../src/partner-push');

async function until(predicate) {
  for (let i = 0; i < 300; i++) {
    if (await predicate()) return;
    await delay(50);
  }
  assert.fail('Timed out waiting for FCM worker');
}

test('FCM mock + emulator: bootstrap, Telegram/Android, reconnect, restart, authorization and invalid tokens', { timeout: 60_000 }, async (t) => {
  assert.equal(process.env.FIREBASE_MODE ?? 'emulator', 'emulator');
  const firebase = createFirebaseClients();
  assert.throws(() => firebase.createPushSender());
  const { firestore: db, auth } = firebase;
  const stops = [];
  const ids = [];
  const refs = [];
  const state = db.doc('partnerPushState/transactions');
  let owner;
  t.after(async () => {
    try {
      await Promise.all(stops.map((stop) => stop()));
      if (owner) await db.recursiveDelete(db.doc(`partnerPushClaims/${owner.uid}`));
      await Promise.all([...refs.map((ref) => ref.delete()), ...ids.map((uid) => auth.deleteUser(uid))]);
    } finally { await firebase.close(); }
  });
  assert.equal((await state.get()).exists, false, 'Use a fresh demo emulator for this suite');
  refs.push(state);
  const put = async (path, value) => { const ref = db.doc(path); await ref.set(value); refs.push(ref); return ref; };
  const account = async (role) => {
    const uid = randomUUID();
    const email = `${uid}@example.test`;
    const result = await auth.importUsers([{ uid, email, emailVerified: true, providerData: [{ uid, email, providerId: 'google.com' }] }]);
    assert.equal(result.successCount, 1);
    ids.push(uid);
    const allow = await put(`allowed_accounts/${email}`, { enabled: true, role });
    return { uid, allow };
  };
  owner = await account('user');
  const admin = await account('admin');
  await put(`users/${owner.uid}`, { displayName: 'Uji', currency: 'IDR', onboardingCompleted: true });
  await put(`users/${owner.uid}/wallets/cash`, { providerId: 'cash', type: 'cash', active: true });
  await put(`partner_admin_links/${owner.uid}`, { enabled: true, adminUid: admin.uid });
  const reverse = await put(`admin_partner_links/${admin.uid}`, { enabled: true, partnerUid: owner.uid });
  const device = await put(`deviceRegistrations/${admin.uid}/devices/${randomUUID()}`, { token: 'mock-active', updatedAt: Timestamp.now() });
  const invalid = await put(`deviceRegistrations/${admin.uid}/devices/${randomUUID()}`, { token: 'mock-invalid', updatedAt: Timestamp.now() });
  const row = (id) => db.doc(`users/${owner.uid}/transactions/${id}`);
  const add = (id) => put(row(id).path, { type: 'expense', amount: 1234, note: 'private', createdAt: FieldValue.serverTimestamp() });
  await add('old');

  const sent = [];
  const warnings = [];
  let fault = false;
  const flakyAuth = { getUser: async (uid) => {
    if (fault) { fault = false; throw new Error('transient secret'); }
    return auth.getUser(uid);
  } };
  const start = () => {
    const stop = startPartnerPush({ firestore: db, auth: flakyAuth, retryMs: 50,
      warn: (msg) => warnings.push(msg), send: async (message) => {
        sent.push(message);
        if (message.token === 'mock-transient' && sent.filter((item) => item.token === message.token).length === 1) {
          throw new Error(message.token);
        }
        if (message.token === 'mock-invalid') {
          throw Object.assign(new Error(message.token), { code: 'messaging/registration-token-not-registered' });
        }
      } });
    stops.push(stop);
    return stop;
  };
  const expected = { token: 'mock-active', data: { type: 'partner_transaction', recipientUid: admin.uid, registrationId: device.id } };
  const first = start();
  await until(async () => (await state.get()).exists);
  await row('old').update({ amount: 4321 });
  const invalidBefore = await invalid.get();
  const rejection = db.doc(`partnerPushClaims/${owner.uid}/rejections/${admin.uid}/devices/${invalid.id}/versions/${invalidBefore.updateTime.seconds}_${invalidBefore.updateTime.nanoseconds}`);
  const android = await add('android');
  await until(async () => sent.length >= 2 && (await rejection.get()).exists);
  assert.ok((await invalid.get()).updateTime.isEqual(invalidBefore.updateTime));
  const claim = db.doc(`partnerPushClaims/${owner.uid}/transactions/android/devices/${invalid.id}`);
  const firstClaim = await claim.get();
  assert.ok(firstClaim.exists);
  assert.deepEqual(sent.find((message) => message.token === 'mock-active'), expected);
  await first();
  const second = start();
  const concurrent = start();
  const service = createAccountService({ auth, firestore: db, writesEnabled: true, chatUidMap: new Map([['101', owner.uid]]) });
  const chat = { id: 101, type: 'private' };
  const from = { id: 101 };
  refs.push(row('tg_101_501'));
  fault = true;
  await service.openDraft(chat, from, 501, { type: 'expense', amount: 1234, categoryId: 'food', note: 'private', dateWib: '2026-01-01', occurredAtSeconds: 1767225600 });
  await service.act(chat, from, 'tg_101_501', 'wallet', 'cash');
  assert.equal((await service.act(chat, from, 'tg_101_501', 'save')).outcome, 'saved');
  await until(() => sent.length >= 3 && warnings.length > 0);
  assert.deepEqual(sent[2], expected);
  await android.update({ note: 'edited' });
  await android.delete();
  await concurrent();
  await second();

  await add('offline');
  await (await add('edited-offline')).update({ amount: 99 });
  await (await add('deleted-offline')).delete();
  const third = start();
  await until(() => sent.length >= 4);
  assert.deepEqual(sent[3], expected);
  await admin.allow.update({ role: 'user' });
  await add('demoted');
  await delay(400);
  assert.equal(sent.length, 4);
  await admin.allow.update({ role: 'admin', enabled: false });
  await add('blocked');
  await delay(400);
  assert.equal(sent.length, 4);
  await admin.allow.update({ enabled: true });
  await reverse.update({ enabled: false });
  await add('revoked');
  await delay(400);
  assert.equal(sent.length, 4);
  await reverse.update({ enabled: true });
  assert.ok((await claim.get()).updateTime.isEqual(firstClaim.updateTime));
  const attemptCount = (token) => sent.filter((item) => item.token === token).length;
  assert.equal(attemptCount('mock-invalid'), 1);
  assert.ok((await invalid.get()).updateTime.isEqual(invalidBefore.updateTime));

  // Simulate the device rewriting its own registration, then an ambiguous FCM error.
  await invalid.update({ token: 'mock-transient', updatedAt: Timestamp.now() });
  const refreshed = await invalid.get();
  const warningCount = warnings.length;
  await add('transient-first');
  await until(() => warnings.length > warningCount && attemptCount('mock-active') === 4);
  assert.equal(attemptCount('mock-transient'), 1);
  await add('transient-next');
  await until(() => attemptCount('mock-transient') === 2 && attemptCount('mock-active') === 5);
  assert.ok((await invalid.get()).updateTime.isEqual(refreshed.updateTime));
  assert.equal(warnings.length, warningCount + 1, 'FCM errors must not reconnect the listener');
  assert.match(warnings.at(-1), /^Pengiriman FCM gagal/);

  await device.delete();
  await invalid.delete();
  await add('opt-out');
  await third();
  const last = start();
  await delay(500);
  await last();
  assert.equal(sent.length, 8);
  assert.ok(warnings.every((warning) => !/mock-|transient/.test(warning)));
});
