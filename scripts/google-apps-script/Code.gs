/**
 * ParkMate free event-driven push relay.
 *
 * Deploy as a Google Apps Script Web App (execute as owner). Configure Script
 * Properties: PARKMATE_SERVICE_ACCOUNT_JSON and FIREBASE_WEB_API_KEY.
 * The service account needs Cloud Datastore/Firestore access and Firebase Cloud
 * Messaging access. Never put its private key in the repository or browser.
 */
const PROJECT_ID = 'parkmate-qr';
const FIRESTORE_ROOT = 'https://firestore.googleapis.com/v1/projects/' + PROJECT_ID + '/databases/(default)/documents';
const FCM_URL = 'https://fcm.googleapis.com/v1/projects/' + PROJECT_ID + '/messages:send';

function doPost(e) {
  try {
    const input = JSON.parse((e && e.postData && e.postData.contents) || '{}');
    const result = dispatchEvent_(input);
    return json_(result);
  } catch (err) {
    console.error('ParkMate relay error: ' + (err && err.stack || err));
    return json_({ ok: false, error: 'relay_failed' });
  }
}

function dispatchEvent_(input) {
  const allowed = ['CHAT_MESSAGE', 'PARKING_REPORT', 'HIGH_LEVEL_ALERT', 'ADMIN_ALERT'];
  if (!input || !allowed.includes(input.kind) || typeof input.path !== 'string' || input.path.length > 500) {
    throw new Error('Invalid event envelope');
  }
  const path = input.path.replace(/^\/+|\/+$/g, '');
  if (path.includes('..') || path.split('/').some(part => !part)) throw new Error('Invalid document path');

  const identity = verifyFirebaseIdToken_(input.idToken);
  const doc = getDocument_(path);
  if (!doc) return { ok: true, ignored: true };
  const fields = doc.fields || {};
  const caller = identity.uid;
  let recipients = [];
  let payload = {};

  if (input.kind === 'CHAT_MESSAGE') {
    const p = path.split('/');
    if (p.length !== 6 || p[0] !== 'publicVehicles' || p[2] !== 'chats' || p[4] !== 'messages') throw new Error('Invalid chat path');
    const token = p[1], threadId = p[3];
    const role = string_(fields.senderRole);
    const senderUid = string_(fields.senderUid);
    const thread = getDocument_('publicVehicles/' + token + '/chats/' + threadId);
    if (!thread) return { ok: true, ignored: true };
    const threadFields = thread.fields || {};
    if (['resolved', 'closed'].includes(string_(threadFields.status))) return { ok: true, ignored: true };

    if (role === 'visitor') {
      if (senderUid !== caller || string_(threadFields.visitorUid) !== caller) throw new Error('Visitor identity mismatch');
      const owner = findVehicleOwner_(token);
      if (!owner) return { ok: true, ignored: true };
      recipients = listTokens_('users/' + owner.uid + '/devices');
      payload = { kind: 'CHAT_MESSAGE', title: 'New ParkMate message', body: string_(fields.text).slice(0, 160) || 'A visitor sent you a message.', registration: owner.registration, token: token, threadId: threadId };
    } else if (role === 'owner') {
      const owner = findVehicleOwner_(token);
      if (!owner || owner.uid !== caller) throw new Error('Vehicle owner identity mismatch');
      recipients = listTokens_('publicVehicles/' + token + '/chats/' + threadId + '/visitorDevices');
      payload = { kind: 'CHAT_MESSAGE', title: 'ParkMate: owner replied', body: string_(fields.text).slice(0, 160) || 'The vehicle owner replied.', token: token, threadId: threadId, conversationType: 'public' };
    } else {
      return { ok: true, ignored: true };
    }
  } else if (input.kind === 'HIGH_LEVEL_ALERT' || input.kind === 'PARKING_REPORT') {
    const p = path.split('/');
    if (p.length !== 4 || p[0] !== 'publicVehicles' || p[2] !== 'reports') throw new Error('Invalid report path');
    const category = string_(fields.category);
    if (input.kind === 'HIGH_LEVEL_ALERT' && category !== 'HIGH_LEVEL_ALERT') return { ok: true, ignored: true };
    if (input.kind === 'PARKING_REPORT' && (!category || category === 'HIGH_LEVEL_ALERT')) return { ok: true, ignored: true };
    const reporterUid = string_(fields.reporterUid);
    if (!reporterUid || reporterUid !== caller) throw new Error('Report identity mismatch');
    const owner = findVehicleOwner_(p[1]);
    if (!owner) return { ok: true, ignored: true };
    recipients = listTokens_('users/' + owner.uid + '/devices');
    payload = input.kind === 'HIGH_LEVEL_ALERT'
      ? { kind: 'HIGH_LEVEL_ALERT', title: 'Urgent vehicle alert', body: 'A visitor needs your immediate attention. Please check your vehicle.', registration: owner.registration, reportId: p[3], token: p[1] }
      : { kind: 'PARKING_REPORT', title: 'New parking report', body: (category + ': ' + string_(fields.message)).slice(0, 220), registration: owner.registration, reportId: p[3], token: p[1] };
  } else if (input.kind === 'ADMIN_ALERT') {
    const p = path.split('/');
    if (p.length !== 2 || p[0] !== 'adminAlerts') throw new Error('Invalid admin alert path');
    const admin = getDocument_('adminUsers/' + caller);
    if (!admin || !bool_(admin.fields && admin.fields.active)) throw new Error('Admin permission required');
    if (string_(fields.uid) === '' || string_(fields.body) === '') return { ok: true, ignored: true };
    payload = { kind: 'ADMIN_ALERT', title: string_(fields.title) || 'ParkMate administrator alert', body: string_(fields.body).slice(0, 300), registration: string_(fields.registration) || 'Your vehicle', reportId: string_(fields.reportId) || p[1], token: string_(fields.token), conversationId: string_(fields.conversationId) };
    recipients = listTokens_('users/' + string_(fields.uid) + '/devices');
  }

  if (!recipients.length) return { ok: true, sent: 0, noDevices: true };
  const markerKind = input.kind === 'CHAT_MESSAGE' && string_(fields.senderRole) === 'owner' ? 'VISITOR_CHAT_REPLY' : input.kind;
  const key = sha256_(markerKind + ':' + path);
  const claim = claimDispatch_(key, markerKind, path);
  if (!claim.claimed) return { ok: true, duplicate: true };
  const alreadySent = claim.sentTokens;
  let sent = 0, failed = 0;
  const newlySent = [];
  recipients.filter(token => alreadySent.indexOf(token) < 0).forEach(token => {
    try { sendFcm_(token, payload); sent++; newlySent.push(token); } catch (err) { failed++; console.warn('FCM send failed: ' + err); }
  });
  finishDispatch_(key, alreadySent.concat(newlySent), failed);
  return { ok: true, sent: sent, failed: failed };
}

function verifyFirebaseIdToken_(idToken) {
  if (typeof idToken !== 'string' || !idToken) throw new Error('Missing Firebase ID token');
  const apiKey = PropertiesService.getScriptProperties().getProperty('FIREBASE_WEB_API_KEY');
  if (!apiKey) throw new Error('FIREBASE_WEB_API_KEY is not configured');
  const response = UrlFetchApp.fetch('https://identitytoolkit.googleapis.com/v1/accounts:lookup?key=' + encodeURIComponent(apiKey), {
    method: 'post', contentType: 'application/json', payload: JSON.stringify({ idToken: idToken }), muteHttpExceptions: true
  });
  if (response.getResponseCode() !== 200) throw new Error('Firebase identity verification failed');
  const users = JSON.parse(response.getContentText()).users || [];
  if (!users.length || !users[0].localId) throw new Error('Firebase identity not found');
  return { uid: users[0].localId };
}

function findVehicleOwner_(token) {
  const query = { structuredQuery: {
    from: [{ collectionId: 'vehicles', allDescendants: true }],
    where: { fieldFilter: { field: { fieldPath: 'qrToken' }, op: 'EQUAL', value: { stringValue: token } } },
    limit: 2
  }};
  const rows = firestoreRequest_(':runQuery', 'post', query);
  const matches = (rows || []).filter(row => row.document && row.document.name);
  if (matches.length !== 1) return null;
  const d = matches[0].document;
  const f = d.fields || {};
  if (bool_(f.qrDisabled)) return null;
  const parts = d.name.split('/documents/')[1].split('/');
  if (parts.length !== 4 || parts[0] !== 'users' || parts[2] !== 'vehicles') return null;
  return { uid: parts[1], registration: string_(f.registration) || 'Your vehicle' };
}

function listTokens_(collectionPath) {
  const data = firestoreRequest_('/' + collectionPath, 'get');
  const docs = data && data.documents ? data.documents : [];
  return docs.map(d => string_(d.fields && d.fields.fcmToken)).filter(Boolean);
}
function getDocument_(path) {
  try { return firestoreRequest_('/' + path, 'get'); }
  catch (err) {
    if (String(err).includes('HTTP 404')) return null;
    throw err;
  }
}
function firestoreRequest_(suffix, method, body) {
  const url = FIRESTORE_ROOT + suffix;
  const response = UrlFetchApp.fetch(url, {
    method: method, contentType: 'application/json', headers: { Authorization: 'Bearer ' + accessToken_() },
    payload: body ? JSON.stringify(body) : undefined, muteHttpExceptions: true
  });
  const status = response.getResponseCode();
  if (status < 200 || status >= 300) throw new Error('Firestore HTTP ' + status + ': ' + response.getContentText().slice(0, 300));
  return response.getContentText() ? JSON.parse(response.getContentText()) : {};
}

function accessToken_() {
  const cache = CacheService.getScriptCache();
  const cached = cache.get('parkmate_google_access_token');
  if (cached) return cached;
  const raw = PropertiesService.getScriptProperties().getProperty('PARKMATE_SERVICE_ACCOUNT_JSON');
  if (!raw) throw new Error('PARKMATE_SERVICE_ACCOUNT_JSON is not configured');
  const account = JSON.parse(raw);
  const now = Math.floor(Date.now() / 1000);
  const header = base64Url_(JSON.stringify({ alg: 'RS256', typ: 'JWT' }));
  const claim = base64Url_(JSON.stringify({
    iss: account.client_email,
    scope: 'https://www.googleapis.com/auth/datastore https://www.googleapis.com/auth/firebase.messaging',
    aud: 'https://oauth2.googleapis.com/token', iat: now, exp: now + 3500
  }));
  const unsigned = header + '.' + claim;
  const signature = Utilities.computeRsaSha256Signature(unsigned, account.private_key);
  const assertion = unsigned + '.' + Utilities.base64EncodeWebSafe(signature).replace(/=+$/, '');
  const response = UrlFetchApp.fetch('https://oauth2.googleapis.com/token', {
    method: 'post', payload: { grant_type: 'urn:ietf:params:oauth:grant-type:jwt-bearer', assertion: assertion },
    muteHttpExceptions: true
  });
  if (response.getResponseCode() !== 200) throw new Error('Google OAuth failed: ' + response.getContentText().slice(0, 300));
  const token = JSON.parse(response.getContentText()).access_token;
  cache.put('parkmate_google_access_token', token, 3000);
  return token;
}

function sendFcm_(token, data) {
  const message = {
    message: {
      token: token,
      notification: { title: data.title || 'ParkMate notification', body: data.body || 'You have a new ParkMate update.' },
      data: Object.keys(data).reduce((out, key) => { out[key] = String(data[key] == null ? '' : data[key]); return out; }, {}),
      android: { priority: 'HIGH', ttl: '86400s', notification: { channel_id: data.kind === 'CHAT_MESSAGE' || data.kind === 'PARKING_REPORT' ? 'parkmate_chat_messages_v3' : 'parkmate_high_level_alerts_v2', sound: 'default' } },
      webpush: { headers: { Urgency: 'high' }, notification: { icon: '/favicon.ico' } }
    }
  };
  const response = UrlFetchApp.fetch(FCM_URL, { method: 'post', contentType: 'application/json', headers: { Authorization: 'Bearer ' + accessToken_() }, payload: JSON.stringify(message), muteHttpExceptions: true });
  if (response.getResponseCode() < 200 || response.getResponseCode() >= 300) throw new Error('FCM HTTP ' + response.getResponseCode() + ': ' + response.getContentText().slice(0, 240));
}

function claimDispatch_(key, kind, eventId) {
  const existing = getDocument_('_parkmatePushDispatch/' + key);
  const now = Date.now();
  if (existing) {
    const f = existing.fields || {};
    const status = string_(f.status);
    const claimedAt = Number(f.claimedAt && f.claimedAt.integerValue || 0);
    if (status === 'sent' || (status === 'processing' && now - claimedAt < 10 * 60 * 1000)) {
      return { claimed: false, sentTokens: [] };
    }
    const sentTokens = (f.sentTokens && f.sentTokens.arrayValue && f.sentTokens.arrayValue.values || [])
      .map(item => item.stringValue).filter(Boolean);
    firestoreRequest_('/_parkmatePushDispatch/' + key, 'patch', { fields: {
      kind: { stringValue: kind }, eventId: { stringValue: eventId },
      status: { stringValue: 'processing' }, claimedAt: { integerValue: String(now) },
      sentTokens: { arrayValue: { values: sentTokens.map(value => ({ stringValue: value })) } }
    }});
    return { claimed: true, sentTokens: sentTokens };
  }
  const url = FIRESTORE_ROOT + '/_parkmatePushDispatch?documentId=' + encodeURIComponent(key);
  const body = { fields: { kind: { stringValue: kind }, eventId: { stringValue: eventId }, status: { stringValue: 'processing' }, claimedAt: { integerValue: String(now) }, sentTokens: { arrayValue: { values: [] } } } };
  const response = UrlFetchApp.fetch(url, { method: 'post', contentType: 'application/json', headers: { Authorization: 'Bearer ' + accessToken_() }, payload: JSON.stringify(body), muteHttpExceptions: true });
  if (response.getResponseCode() === 409) return { claimed: false, sentTokens: [] };
  if (response.getResponseCode() < 200 || response.getResponseCode() >= 300) throw new Error('Dispatch claim failed: HTTP ' + response.getResponseCode());
  return { claimed: true, sentTokens: [] };
}
function finishDispatch_(key, sentTokens, failed) {
  firestoreRequest_('/_parkmatePushDispatch/' + key, 'patch', { fields: {
    status: { stringValue: failed ? 'partial_failed' : 'sent' },
    sentAt: { integerValue: String(Date.now()) },
    sentTokens: { arrayValue: { values: sentTokens.map(value => ({ stringValue: value })) } },
    sentCount: { integerValue: String(sentTokens.length) }, failedCount: { integerValue: String(failed) }
  }});
}

