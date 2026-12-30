'use strict';

function createFcmSender({ projectId, credential, fetchImpl = fetch }) {
  const url = `https://fcm.googleapis.com/v1/projects/${encodeURIComponent(projectId)}/messages:send`;
  return async (message) => {
    const { access_token: token } = await credential.getAccessToken();
    const response = await fetchImpl(url, {
      method: 'POST',
      redirect: 'error',
      signal: AbortSignal.timeout(15_000),
      headers: { Authorization: `Bearer ${token}`, 'Content-Type': 'application/json' },
      body: JSON.stringify({ message }),
    });
    if (response.ok) {
      await response.body?.cancel();
      return;
    }
    // Do not propagate response text: it may contain a registration token.
    const body = await response.json().catch(() => null);
    const detail = Array.isArray(body?.error?.details) ? body.error.details.find((item) =>
      item?.['@type'] === 'type.googleapis.com/google.firebase.fcm.v1.FcmError') : null;
    const failure = new Error('FCM menolak permintaan.');
    if (detail?.errorCode === 'UNREGISTERED') failure.code = 'messaging/registration-token-not-registered';
    if (detail?.errorCode === 'INVALID_ARGUMENT') failure.code = 'messaging/invalid-registration-token';
    throw failure;
  };
}

module.exports = { createFcmSender };
