'use strict';

const { FieldValue, Timestamp } = require('firebase-admin/firestore');

const deviceId = /^[a-f0-9]{8}(?:-[a-f0-9]{4}){3}-[a-f0-9]{12}$/;
const validUid = (uid) => typeof uid === 'string' && uid.length <= 128 && uid.trim() && !uid.includes('/');
const active = (account) => account?.enabled === true && ['admin', 'user'].includes(account.role);
const linked = (row, field, uid) => row?.enabled === true && row[field] === uid;
const isNew = (doc) => doc.exists && doc.createTime.isEqual(doc.updateTime)
  && ['income', 'expense', 'transfer'].includes(doc.get('type'));
const permanent = new Set(['messaging/registration-token-not-registered', 'messaging/invalid-registration-token']);

async function verifiedEmail(auth, uid) {
  try {
    const user = await auth.getUser(uid);
    if (user.uid === uid && !user.disabled && user.emailVerified === true && /^[^/\s]+@[^/\s]+$/.test(user.email ?? '')
      && user.providerData.some(({ providerId }) => providerId === 'google.com')) return user.email;
  } catch (err) {
    if (err.code !== 'auth/user-not-found') throw err;
  }
  return null;
}

function createDelivery({ firestore, auth, send, warn }) {
  return async function deliver(candidate, ownerUid, adminUid, running) {
    if (!isNew(candidate) || !running()) return;
    const devices = firestore.collection(`deviceRegistrations/${adminUid}/devices`);
    const refs = await devices.listDocuments();
    for (const ref of refs) {
      if (!running()) return;
      if (!deviceId.test(ref.id)) continue;
      const [ownerEmail, adminEmail] = await Promise.all([verifiedEmail(auth, ownerUid), verifiedEmail(auth, adminUid)]);
      if (!ownerEmail || !adminEmail || !running()) return;
      const claim = firestore.doc(`partnerPushClaims/${ownerUid}/transactions/${candidate.id}/devices/${ref.id}`);
      const registration = await firestore.runTransaction(async (tx) => {
        if (!running()) return null;
        const [previous, transaction, owner, admin, forward, reverse, device] = await tx.getAll(claim, candidate.ref,
          firestore.doc(`allowed_accounts/${ownerEmail}`), firestore.doc(`allowed_accounts/${adminEmail}`),
          firestore.doc(`partner_admin_links/${ownerUid}`), firestore.doc(`admin_partner_links/${adminUid}`), ref);
        // Fail closed on replay if eligibility changed after the original create.
        if (previous.exists || !isNew(transaction) || !transaction.createTime.isEqual(candidate.createTime)
          || !active(owner.data()) || !active(admin.data()) || admin.get('role') !== 'admin'
          || !linked(forward.data(), 'adminUid', adminUid) || !linked(reverse.data(), 'partnerUid', ownerUid)
          || [owner, admin, forward, reverse, device].some((doc) => !doc.exists || doc.updateTime >= transaction.createTime)) return null;
        const { token, updatedAt } = device.data();
        if (typeof token !== 'string' || !token.trim() || token.length > 4096 || !(updatedAt instanceof Timestamp)) return null;
        // A device update gets a new version without touching the device document or old markers.
        const version = `${device.updateTime.seconds}_${device.updateTime.nanoseconds}`;
        const rejection = firestore.doc(`partnerPushClaims/${ownerUid}/rejections/${adminUid}/devices/${ref.id}/versions/${version}`);
        if ((await tx.get(rejection)).exists) return null;
        // Persist the attempt before the external side effect. Never retry an ambiguous FCM response.
        tx.create(claim, { attemptedAt: FieldValue.serverTimestamp() });
        return { token, rejection };
      });
      if (!registration || !running()) continue;
      try {
        await send({ token: registration.token, data: { type: 'partner_transaction', recipientUid: adminUid, registrationId: ref.id } });
      } catch (err) {
        if (!permanent.has(err?.code)) {
          warn('Pengiriman FCM gagal; percobaan tidak diulang untuk mencegah duplikat.');
          continue;
        }
        try {
          await registration.rejection.create({ rejectedAt: FieldValue.serverTimestamp() });
        } catch (failure) {
          if (failure?.code !== 6) warn('Penolakan registrasi FCM belum berhasil dicatat.');
        }
      }
    }
  };
}

module.exports = { createDelivery, validUid };
