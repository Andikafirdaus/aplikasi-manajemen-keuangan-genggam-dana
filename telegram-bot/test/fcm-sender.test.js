'use strict';

const test = require('node:test');
const assert = require('node:assert/strict');
const { createFcmSender } = require('../src/fcm-sender');
const { readPartnerPushConfig } = require('../src/firebase-config');

const credential = { getAccessToken: async () => ({ access_token: 'mock-access' }) };
const message = { token: 'mock-device', data: { type: 'partner_transaction', recipientUid: 'admin', registrationId: 'device' } };

test('FCM off by default; explicit configuration and write access required', () => {
  assert.equal(readPartnerPushConfig({}, { writesEnabled: true }), false);
  assert.equal(readPartnerPushConfig({ FCM_PARTNER_PUSH_ENABLED: 'true' }, { writesEnabled: true }), true);
  assert.throws(() => readPartnerPushConfig({ FCM_PARTNER_PUSH_ENABLED: 'true' }, { writesEnabled: false }));
  assert.throws(() => readPartnerPushConfig({ FCM_PARTNER_PUSH_ENABLED: '1' }, { writesEnabled: true }));
});

test('FCM HTTP sender makes one data-only request and does not retry an ambiguous failure', async () => {
  let requests = 0;
  const send = createFcmSender({ projectId: 'demo-test', credential, fetchImpl: async (url, options) => {
    requests++;
    assert.equal(url, 'https://fcm.googleapis.com/v1/projects/demo-test/messages:send');
    assert.equal(options.headers.Authorization, 'Bearer mock-access');
    assert.equal(options.method, 'POST');
    assert.deepEqual(JSON.parse(options.body), { message });
    return new Response('Unavailable', { status: 503 });
  } });
  await assert.rejects(() => send(message), { message: 'FCM menolak permintaan.' });
  assert.equal(requests, 1);
});

test('FCM typed invalid registration is classified without exposing response text', async () => {
  const send = createFcmSender({ projectId: 'demo-test', credential, fetchImpl: async () => Response.json({ error: {
    message: message.token,
    details: [{ '@type': 'type.googleapis.com/google.firebase.fcm.v1.FcmError', errorCode: 'UNREGISTERED' }],
  } }, { status: 404 }) });
  await assert.rejects(() => send(message), { code: 'messaging/registration-token-not-registered', message: 'FCM menolak permintaan.' });
});
