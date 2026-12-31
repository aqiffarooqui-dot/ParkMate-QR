/**
 * ParkMate free event-driven push relay.
 *
 * Deploy as a Google Apps Script Web App (execute as owner). Configure the
 * FIREBASE_WEB_API_KEY Script Property. The deploying Google account must have
 * Cloud Datastore User and Firebase Cloud Messaging API Admin roles on the
 * parkmate-qr project. No service-account key or private key is used.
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
  const allowed = ['CHAT_MESSAGE', 'PARKING_REPORT', 'HIGH_LEVEL_ALERT', 'ADMIN_ALERT', 'ADMIN_CONVERSATION_MESSAGE', 'ADMIN_ACTIVITY', 'ADMIN_DIRECT_MESSAGE', 'ADMIN_BROADCAST'];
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
      recipients = listTokens_('users/' + owner.uid + '/devices').concat(listActiveAdminTokens_());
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
    recipients = listTokens_('users/' + owner.uid + '/devices').concat(listActiveAdminTokens_());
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
  } else if (input.kind === 'ADMIN_ACTIVITY') {
    const p = path.split('/');
    if (p.length !== 2) throw new Error('Invalid admin activity path');
    let title = 'New ParkMate activity';
    let body = 'A new item needs review in the Admin Center.';
    if (p[0] === 'betaFeedbackReports') {
      if (string_(fields.reporterUid) !== caller) throw new Error('Feedback reporter identity mismatch');
      title = 'New ParkMate beta feedback';
      body = ((string_(fields.category) || 'Feedback') + ': ' + (string_(fields.title) || 'New report')).slice(0, 160);
    } else if (p[0] === 'premiumRequests') {
      if (string_(fields.uid) !== caller) throw new Error('Payment request identity mismatch');
      title = 'New premium payment request';
      body = ((string_(fields.plan) || 'Plan') + ' plan payment submitted by ' + (string_(fields.email) || 'a user')).slice(0, 160);
    } else if (p[0] === 'publicAbuseReports') {
      if (string_(fields.reporterUid) !== caller) throw new Error('Abuse report reporter identity mismatch');
      title = 'New public QR abuse report';
      body = ((string_(fields.reason) || 'QR report') + ': ' + string_(fields.details)).slice(0, 160);
    } else {
      throw new Error('Unsupported admin activity collection');
    }
    recipients = listActiveAdminTokens_();
    payload = { kind: 'ADMIN_ALERT', title: title, body: body, conversationType: 'admin-activity', reportId: p[1] };
  } else if (input.kind === 'ADMIN_DIRECT_MESSAGE') {
    const p = path.split('/');
    if (p.length !== 4 || p[0] !== 'adminDirectMessages' || p[2] !== 'messages') throw new Error('Invalid admin direct message path');
    const admin = getDocument_('adminUsers/' + caller);
    if (!admin || !bool_(admin.fields && admin.fields.active)) throw new Error('Admin permission required');
    if (string_(fields.senderUid) !== caller || !string_(fields.body)) throw new Error('Admin message identity or body invalid');
    recipients = listTokens_('users/' + p[1] + '/devices');
    payload = { kind: 'ADMIN_ALERT', title: string_(fields.title) || 'Message from ParkMate Team', body: string_(fields.body).slice(0, 300), conversationType: 'admin-direct', messageId: p[3] };
  } else if (input.kind === 'ADMIN_BROADCAST') {
    const p = path.split('/');
    if (p.length !== 2 || p[0] !== 'adminBroadcasts') throw new Error('Invalid admin broadcast path');
    const admin = getDocument_('adminUsers/' + caller);
    if (!admin || !bool_(admin.fields && admin.fields.active)) throw new Error('Admin permission required');
    if (string_(fields.senderUid) !== caller || !string_(fields.body)) throw new Error('Admin broadcast identity or body invalid');
    recipients = listAllUserTokens_();
    payload = { kind: 'ADMIN_ALERT', title: string_(fields.title) || 'ParkMate announcement', body: string_(fields.body).slice(0, 300), conversationType: 'admin-broadcast', broadcastId: p[1] };
  } else if (input.kind === 'ADMIN_CONVERSATION_MESSAGE') {
    const p = path.split('/');
    if (p.length !== 4 || p[0] !== 'adminConversations' || p[2] !== 'messages') throw new Error('Invalid admin conversation message path');
    const conversation = getDocument_('adminConversations/' + p[1]);
    if (!conversation || string_(conversation.fields && conversation.fields.status) !== 'open') return { ok: true, ignored: true };
    const conversationFields = conversation.fields || {};
    const role = string_(fields.senderRole);
    if (string_(fields.senderUid) !== caller) throw new Error('Support chat sender identity mismatch');
    if (role === 'admin') {
      const admin = getDocument_('adminUsers/' + caller);
      if (!admin || !bool_(admin.fields && admin.fields.active)) throw new Error('Admin permission required');
      const ownerUid = string_(conversationFields.uid);
      if (!ownerUid) return { ok: true, ignored: true };
      recipients = listTokens_('users/' + ownerUid + '/devices');
      payload = { kind: 'CHAT_MESSAGE', title: 'ParkMate support replied', body: string_(fields.text).slice(0, 160) || 'ParkMate support sent you a message.', registration: string_(conversationFields.registration) || 'ParkMate Support', token: string_(conversationFields.token), threadId: p[1], conversationId: p[1], conversationType: 'admin' };
    } else if (role === 'user') {
      if (string_(conversationFields.uid) !== caller) throw new Error('Support conversation owner mismatch');
      recipients = listActiveAdminTokens_();
      payload = { kind: 'CHAT_MESSAGE', title: 'New ParkMate admin chat message', body: string_(fields.text).slice(0, 160) || 'A QR owner replied to support.', registration: string_(conversationFields.registration) || 'ParkMate Support', token: string_(conversationFields.token), threadId: p[1], conversationId: p[1], conversationType: 'admin' };
    } else {
      return { ok: true, ignored: true };
    }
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
  // Fast path: collection-group query when its Firestore index is available.
  try {
    const query = { structuredQuery: {
      from: [{ collectionId: 'vehicles', allDescendants: true }],
      where: { fieldFilter: { field: { fieldPath: 'qrToken' }, op: 'EQUAL', value: { stringValue: token } } },
      limit: 2
    }};
    const rows = firestoreRequest_(':runQuery', 'post', query);
    const matches = (rows || []).filter(row => row.document && row.document.name);
    if (matches.length > 1) return null;
    if (matches.length === 1) {
      const d = matches[0].document;
      const f = d.fields || {};
      if (bool_(f.qrDisabled)) return null;
      const parts = d.name.split('/documents/')[1].split('/');
      if (parts.length !== 4 || parts[0] !== 'users' || parts[2] !== 'vehicles') return null;
      return { uid: parts[1], registration: string_(f.registration) || 'Your vehicle' };
    }
  } catch (err) {
    console.warn('Collection-group QR owner lookup unavailable; using private profile fallback: ' + err);
  }

  // Index-independent fallback: public QR exposes only its private vehicle ID;
  // userProfiles supplies candidate UIDs, and batchGet checks each private
  // users/{uid}/vehicles/{vehicleId} record without exposing owner data publicly.
  const publicRecord = getDocument_('publicVehicles/' + token);
  if (!publicRecord) return null;
  const vehicleId = string_(publicRecord.fields && publicRecord.fields.vehicleId);
  if (!vehicleId) return null;
  const profiles = firestoreRequest_('/userProfiles?pageSize=1000', 'get');
  const candidates = (profiles.documents || []).map(profile => {
    const uid = string_(profile.fields && profile.fields.uid);
    return uid ? 'projects/' + PROJECT_ID + '/databases/(default)/documents/users/' + uid + '/vehicles/' + vehicleId : '';
  }).filter(Boolean);
  if (!candidates.length) return null;
  const rows = firestoreRequest_(':batchGet', 'post', { documents: candidates });
  const matches = (rows || []).filter(row => row.found && string_(row.found.fields && row.found.fields.qrToken) === token && !bool_(row.found.fields && row.found.fields.qrDisabled));
  if (matches.length !== 1) return null;
  const parts = matches[0].found.name.split('/documents/')[1].split('/');
  if (parts.length !== 4 || parts[0] !== 'users' || parts[2] !== 'vehicles') return null;
  return { uid: parts[1], registration: string_(matches[0].found.fields && matches[0].found.fields.registration) || 'Your vehicle' };
}

function listCollectionDocuments_(collectionPath) {
  const docs = [];
  let pageToken = '';
  do {
    const suffix = '/' + collectionPath + '?pageSize=1000' + (pageToken ? '&pageToken=' + encodeURIComponent(pageToken) : '');
    const data = firestoreRequest_(suffix, 'get');
    if (data && Array.isArray(data.documents)) docs.push.apply(docs, data.documents);
    pageToken = data && data.nextPageToken ? String(data.nextPageToken) : '';
  } while (pageToken);
  return docs;
}
function listTokens_(collectionPath) {
  return listCollectionDocuments_(collectionPath)
    .map(d => string_(d.fields && d.fields.fcmToken)).filter(Boolean);
}
function listAllUserTokens_() {
  const users = listCollectionDocuments_('users');
  const tokens = [];
  users.forEach(user => {
    const parts = String(user.name || '').split('/');
    const uid = parts[parts.length - 1];
    if (!uid) return;
    // Match Firestore activeAccount(): users without an access override remain enabled,
    // while explicitly disabled accounts are excluded from broadcasts.
    const access = getDocument_('accountAccess/' + uid);
    if (access && !bool_(access.fields && access.fields.enabled)) return;
    listTokens_('users/' + uid + '/devices').forEach(token => tokens.push(token));
  });
  return Array.from(new Set(tokens));
}
function listActiveAdminTokens_() {
  const data = firestoreRequest_('/adminUsers', 'get');
  const admins = data && data.documents ? data.documents : [];
  const tokens = [];
  admins.forEach(admin => {
    const fields = admin.fields || {};
    if (!bool_(fields.active)) return;
    const parts = String(admin.name || '').split('/');
    const uid = parts[parts.length - 1];
    if (!uid) return;
    listTokens_('users/' + uid + '/devices').forEach(token => tokens.push(token));
  });
  return Array.from(new Set(tokens));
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
  // The web app executes as its deploying owner. ScriptApp returns that
  // owner's OAuth token with the scopes declared in appsscript.json.
  // No service-account private key or long-lived credential is stored.
  const token = ScriptApp.getOAuthToken();
  if (!token) throw new Error('Could not obtain the Apps Script owner OAuth token');
  return token;
}

function sendFcm_(token, data) {
  const message = {
    message: {
      token: token,
      notification: { title: data.title || 'ParkMate notification', body: data.body || 'You have a new ParkMate update.' },
      data: Object.keys(data).reduce((out, key) => { out[key] = String(data[key] == null ? '' : data[key]); return out; }, {}),
      android: { priority: 'HIGH', ttl: '86400s', notification: { channel_id: data.kind === 'CHAT_MESSAGE' || data.kind === 'PARKING_REPORT' || data.conversationType === 'admin-direct' || data.conversationType === 'admin-broadcast' ? 'parkmate_chat_messages_v3' : 'parkmate_high_level_alerts_v2', sound: 'default' } },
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

/**
 * One-time, non-delivery setup check.
 * Verifies the Firebase Web API key, owner OAuth token, Firestore read access,
 * and FCM API authorization. The FCM request uses validate_only=true and does
 * not send a notification to any device.
 */
function testParkMateRelaySetup() {
  const apiKey = PropertiesService.getScriptProperties().getProperty('FIREBASE_WEB_API_KEY');
  if (!apiKey) throw new Error('Missing Script Property: FIREBASE_WEB_API_KEY');

  const identityResponse = UrlFetchApp.fetch(
    'https://identitytoolkit.googleapis.com/v1/accounts:lookup?key=' + encodeURIComponent(apiKey),
    {
      method: 'post',
      contentType: 'application/json',
      payload: JSON.stringify({ idToken: 'parkmate-setup-validation.invalid' }),
      muteHttpExceptions: true
    }
  );
  const identityStatus = identityResponse.getResponseCode();
  const identityBody = identityResponse.getContentText();
  if (identityStatus !== 400 || !identityBody.includes('INVALID_ID_TOKEN')) {
    throw new Error('Firebase Web API key check failed (HTTP ' + identityStatus + '): ' + identityBody.slice(0, 240));
  }

  const token = accessToken_();
  if (!token) throw new Error('Could not obtain Apps Script owner OAuth token');

  const probe = firestoreRequest_(':runQuery', 'post', {
    structuredQuery: {
      from: [{ collectionId: 'vehicles', allDescendants: true }],
      where: {
        fieldFilter: {
          field: { fieldPath: 'qrToken' },
          op: 'EQUAL',
          value: { stringValue: '__parkmate_setup_permission_probe__' }
        }
      },
      limit: 1
    }
  });
  if (!Array.isArray(probe)) throw new Error('Firestore permission check returned an unexpected response');

  const fcmResponse = UrlFetchApp.fetch(FCM_URL, {
    method: 'post',
    contentType: 'application/json',
    headers: { Authorization: 'Bearer ' + token },
    payload: JSON.stringify({
      validate_only: true,
      message: {
        token: 'parkmate-setup-validation-token',
        notification: { title: 'ParkMate setup check', body: 'Validation only; no notification will be sent.' }
      }
    }),
    muteHttpExceptions: true
  });
  const fcmStatus = fcmResponse.getResponseCode();
  const fcmBody = fcmResponse.getContentText();
  if (fcmStatus === 401 || fcmStatus === 403 || fcmStatus === 404) {
    throw new Error('FCM authorization/API check failed (HTTP ' + fcmStatus + '): ' + fcmBody.slice(0, 240));
  }
  if (fcmStatus !== 200 && !(fcmStatus === 400 && fcmBody.includes('INVALID_ARGUMENT'))) {
    throw new Error('Unexpected FCM validation response (HTTP ' + fcmStatus + '): ' + fcmBody.slice(0, 240));
  }

  const result = {
    ok: true,
    firebaseApiKey: 'valid',
    ownerOAuth: 'available',
    firestoreRead: 'authorized',
    fcmApi: 'authorized',
    fcmSend: 'not sent (validate_only)'
  };
  Logger.log(JSON.stringify(result));
  return result;
}

/** Convert a Firestore REST field wrapper or primitive to a string. */
function string_(value) {
  if (value === null || value === undefined) return '';
  if (typeof value !== 'object') return String(value);
  if (value.stringValue !== undefined) return String(value.stringValue);
  if (value.integerValue !== undefined) return String(value.integerValue);
  if (value.doubleValue !== undefined) return String(value.doubleValue);
  if (value.booleanValue !== undefined) return String(value.booleanValue);
  if (value.timestampValue !== undefined) return String(value.timestampValue);
  if (value.referenceValue !== undefined) return String(value.referenceValue);
  return '';
}

/** Convert a Firestore REST boolean field wrapper or primitive to boolean. */
function bool_(value) {
  if (value && typeof value === 'object' && value.booleanValue !== undefined) return value.booleanValue === true;
  return value === true || value === 'true';
}

/** Return a deterministic lowercase SHA-256 hex identifier. */
function sha256_(value) {
  const bytes = Utilities.computeDigest(
    Utilities.DigestAlgorithm.SHA_256,
    String(value),
    Utilities.Charset.UTF_8
  );
  return bytes.map(byte => {
    const unsigned = (byte + 256) % 256;
    return ('0' + unsigned.toString(16)).slice(-2);
  }).join('');
}

/** Return a JSON response from the Apps Script web app. */
function json_(value) {
  return ContentService
    .createTextOutput(JSON.stringify(value))
    .setMimeType(ContentService.MimeType.JSON);
}

