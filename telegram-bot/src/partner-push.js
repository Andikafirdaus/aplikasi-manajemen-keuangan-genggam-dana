'use strict';

const { FieldValue, Timestamp } = require('firebase-admin/firestore');
const { createDelivery, validUid } = require('./partner-push-delivery');

function startPartnerPush({ firestore, auth, send, warn = console.warn, retryMs = 1000, maxRetryMs = 30_000 }) {
  const deliver = createDelivery({ firestore, auth, send, warn });
  const links = new Map();
  const pending = new Set();
  let stopped = false;
  let root;
  let baseline;

  function watch(connect, receive, label) {
    let unsubscribe;
    let timer;
    let generation = 0;
    let cancelled = false;
    let delay = retryMs;
    let queue = Promise.resolve();

    function connectAgain() {
      const version = ++generation;
      const current = () => !stopped && !cancelled && generation === version;
      const fail = () => {
        if (!current()) return;
        generation++;
        unsubscribe?.();
        unsubscribe = undefined;
        warn(`Listener FCM ${label} terputus; akan disambungkan kembali.`);
        timer = setTimeout(connectAgain, delay);
        delay = Math.min(maxRetryMs, delay * 2);
      };
      if (!current()) return;
      const start = Promise.resolve().then(() => {
        if (!current()) return;
        return connect(current, (snapshot) => {
          if (!current()) return;
          const task = queue.then(async () => {
            if (!current()) return;
            await receive(snapshot, current);
            if (current()) delay = retryMs;
          }).catch(fail);
          queue = task;
          track(task);
        }, fail);
      }).then((detach) => {
        if (current()) unsubscribe = detach;
        else detach?.();
      }).catch(fail);
      track(start);
    }

    connectAgain();
    return () => {
      cancelled = true;
      clearTimeout(timer);
      unsubscribe?.();
    };
  }

  function track(promise) {
    pending.add(promise);
    void promise.then(() => pending.delete(promise), () => pending.delete(promise));
  }

  const watchOwner = (owner, admin) => watch(
    (_current, next, fail) => firestore.collection(`users/${owner}/transactions`)
      .where('createdAt', '>', baseline).onSnapshot(next, fail),
    async (snapshot, current) => {
      for (const change of snapshot.docChanges()) {
        if (!current()) return;
        if (change.type === 'added' && change.doc.createTime > baseline) await deliver(change.doc, owner, admin, current);
      }
    }, 'transaksi');

  root = watch(async (current, next, fail) => {
    const state = firestore.doc('partnerPushState/transactions');
    await firestore.runTransaction(async (tx) => {
      if (!(await tx.get(state)).exists) tx.create(state, { startedAt: FieldValue.serverTimestamp() });
    });
    baseline = (await state.get()).get('startedAt');
    if (!(baseline instanceof Timestamp)) throw new Error('Invalid FCM baseline');
    if (current()) return firestore.collection('partner_admin_links').where('enabled', '==', true).onSnapshot(next, fail);
  }, (snapshot) => {
    const desired = new Map();
    for (const doc of snapshot.docs) {
      const admin = doc.get('adminUid');
      if (validUid(doc.id) && validUid(admin) && doc.id !== admin) desired.set(doc.id, admin);
    }
    for (const [owner, link] of links) {
      if (desired.get(owner) === link.admin) continue;
      link.stop();
      links.delete(owner);
    }
    for (const [owner, admin] of desired) {
      if (!links.has(owner)) links.set(owner, { admin, stop: watchOwner(owner, admin) });
    }
  }, 'relasi');

  return async function stop() {
    stopped = true;
    root();
    for (const link of links.values()) link.stop();
    links.clear();
    await Promise.allSettled(pending);
  };
}

module.exports = { startPartnerPush };
