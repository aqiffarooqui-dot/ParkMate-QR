'use strict';

const { initializeApp, applicationDefault, getApps } = require('firebase-admin/app');
const { getFirestore, FieldValue } = require('firebase-admin/firestore');
const { getMessaging } = require('firebase-admin/messaging');
const crypto = require('node:crypto');

if (!getApps().length) initializeApp({ credential: applicationDefault(), projectId: 'parkmate-qr' });
const db = getFirestore();
const messaging = getMessaging();
const WINDOW_MS = 24 * 60 * 60 * 1000;
const CLAIM_STALE_MS = 10 * 60 * 1000;

function eventKey(kind, id) {
  return crypto.createHash('sha256').update(kind + ':' + id).digest('hex');
}
function asString(value, fallback = '') {
  return typeof value === 'string' ? value : fallback;
}
function timestampMillis(value) {
  if (typeof value === 'number' && Number.isFinite(value)) return value;
  if (value instanceof Date) return value.getTime();
  if (value && typeof value.toMillis === 'function') return value.toMillis();
  if (value && typeof value.toDate === 'function') return value.toDate().getTime();
  return null;
}
async function claim(kind, id) {
  const ref = db.collection('_parkmatePushDispatch').doc(eventKey(kind, id));
  return db.runTransaction(async tx => {
    const snap = await tx.get(ref);
    const now = Date.now();
    if (snap.exists && snap.get('status') === 'sent') {
      console.log('PUSH_DISPATCH_SKIPPED', JSON.stringify({ kind, eventId: id, reason: 'already_sent', sentTokenCount: Array.isArray(snap.get('sentTokens')) ? snap.get('sentTokens').length : 0 }));
      return null;
    }
    if (snap.exists && snap.get('status') === 'processing' && now - (snap.get('claimedAt') || 0) < CLAIM_STALE_MS) {
      console.log('PUSH_DISPATCH_SKIPPED', JSON.stringify({ kind, eventId: id, reason: 'processing_recent', ageMs: now - (snap.get('claimedAt') || 0) }));
      return null;
    }
    const sentTokens = snap.exists && Array.isArray(snap.get('sentTokens')) ? snap.get('sentTokens') : [];
    tx.set(ref, { kind, eventId: id, status: 'processing', claimedAt: now, attempts: FieldValue.increment(1), updatedAt: FieldValue.serverTimestamp() }, { merge: true });
    return { ref, sentTokens };
  });
}
async function sendToOwner(uid, data, alreadySentTokens = [], ttlSeconds = 86400) {
  const snapshot = await db.collection('users').doc(uid).collection('devices').get();
  const sent = new Set(alreadySentTokens);
  const devices = snapshot.docs.map(doc => ({ ref: doc.ref, token: doc.get('fcmToken') }))
    .filter(item => typeof item.token === 'string' && item.token.length > 0 && !sent.has(item.token));
  if (!devices.length) {
    if (alreadySentTokens.length) return { sentTokens: [], failedTokens: [], sent: 0, failed: 0, noPendingDevices: true };
    throw new Error('No registered FCM device tokens for owner; will retry on next poll.');
  }
  const response = await messaging.sendEachForMulticast({
    tokens: devices.map(item => item.token),
    // Include a native notification payload as a background-delivery fallback.
    // Android displays this when the app is backgrounded; data remains available
    // to ParkMateMessagingService for foreground handling and deep-link metadata.
    notification: {
      title: String(data.title || 'ParkMate notification'),
      body: String(data.body || 'You have a new ParkMate update.'),
    },
    data: Object.fromEntries(Object.entries(data).map(([k, v]) => [k, String(v ?? '')])),
    android: {
      priority: 'high',
      ttl: ttlSeconds * 1000,
      notification: {
        channelId: data.kind === 'CHAT_MESSAGE' || data.kind === 'PARKING_REPORT'
          ? 'parkmate_chat_messages_v3'
          : 'parkmate_high_level_alerts_v2',
        sound: 'default',
        priority: 'max',
      },
    },
  });
  const invalid = [];
  response.responses.forEach((result, index) => {
    const code = result.error && result.error.code;
    if (code === 'messaging/registration-token-not-registered' || code === 'messaging/invalid-registration-token') invalid.push(devices[index].ref);
  });
  await Promise.all(invalid.map(ref => ref.delete()));
  const sentTokens = [];
  const failedTokens = [];
  const failures = [];
  response.responses.forEach((result, index) => {
    const token = devices[index].token;
    if (result.success) sentTokens.push(token);
    else {
      failedTokens.push(token);
      failures.push({ tokenHint: crypto.createHash('sha256').update(token).digest('hex').slice(0, 10), code: result.error?.code || 'unknown', message: String(result.error?.message || '').slice(0, 180) });
    }
  });
  console.log('FCM_BATCH_RESULT', JSON.stringify({ attempted: devices.length, accepted: sentTokens.length, failed: failedTokens.length, failures }));
  return { sentTokens, failedTokens, sent: sentTokens.length, failed: failedTokens.length };
}
async function sendToVisitor(token, threadId, data, alreadySentTokens = []) {
  const snapshot = await db.collection('publicVehicles').doc(token).collection('chats').doc(threadId).collection('visitorDevices').get();
  const sent = new Set(alreadySentTokens);
  const devices = snapshot.docs.map(doc => ({ ref: doc.ref, token: doc.get('fcmToken') }))
    .filter(item => typeof item.token === 'string' && item.token.length > 0 && !sent.has(item.token));
  if (!devices.length) {
    return { sentTokens: [], failedTokens: [], sent: 0, failed: 0, noDevices: alreadySentTokens.length === 0 };
  }
  const response = await messaging.sendEachForMulticast({
    tokens: devices.map(item => item.token),
    notification: {
      title: String(data.title || 'ParkMate message'),
      body: String(data.body || 'The vehicle owner replied to your message.'),
    },
    data: Object.fromEntries(Object.entries(data).map(([k, v]) => [k, String(v ?? '')])),
    webpush: {
      headers: { Urgency: 'high' },
      notification: { icon: '/favicon.ico', tag: 'parkmate-chat-' + threadId },
      fcmOptions: { link: 'https://parkmate-qr.web.app/v/' + encodeURIComponent(token) },
    },
  });
  const invalid = [];
  const sentTokens = [];
  const failedTokens = [];
  const failures = [];
  response.responses.forEach((result, index) => {
    const tokenValue = devices[index].token;
    const code = result.error && result.error.code;
    if (code === 'messaging/registration-token-not-registered' || code === 'messaging/invalid-registration-token') invalid.push(devices[index].ref);
    if (result.success) sentTokens.push(tokenValue);
    else {
      failedTokens.push(tokenValue);
      failures.push({ code: code || 'unknown', message: String(result.error?.message || '').slice(0, 180) });
    }
  });
  await Promise.all(invalid.map(ref => ref.delete()));
  console.log('FCM_VISITOR_BATCH_RESULT', JSON.stringify({ attempted: devices.length, accepted: sentTokens.length, failed: failedTokens.length, failures }));
  return { sentTokens, failedTokens, sent: sentTokens.length, failed: failedTokens.length, noDevices: false };
}
async function dispatchVisitorReply(id, token, threadId, visitorUid, data) {
  const marker = await claim('VISITOR_CHAT_REPLY', id);
  if (!marker) return;
  try {
    const result = await sendToVisitor(token, threadId, data, marker.sentTokens);
    const sentTokens = [...new Set([...marker.sentTokens, ...(result.sentTokens || [])])];
    const status = result.failed > 0 ? 'partial_failed' : 'sent';
    await marker.ref.set({
      status, sentTokens,
      lastResult: { sent: result.sent, failed: result.failed, noDevices: result.noDevices === true },
      sentAt: status === 'sent' ? Date.now() : null,
      lastAttemptAt: Date.now(),
      error: result.failed ? 'Some visitor devices failed; retrying on next poll.' : FieldValue.delete(),
      updatedAt: FieldValue.serverTimestamp(),
    }, { merge: true });
    console.log('VISITOR_CHAT_REPLY_' + status.toUpperCase(), JSON.stringify({ eventId: id, visitorUid, sent: result.sent, failed: result.failed, noDevices: result.noDevices === true }));
  } catch (error) {
    await marker.ref.set({ status: 'failed', error: String(error.message || error).slice(0, 500), lastAttemptAt: Date.now(), updatedAt: FieldValue.serverTimestamp() }, { merge: true });
    console.error('VISITOR_CHAT_REPLY_FAILED', JSON.stringify({ eventId: id, message: String(error.message || error) }));
  }
}
async function dispatch(kind, id, uid, data, ttlSeconds = 86400) {
  const marker = await claim(kind, id);
  if (!marker) {
    console.log('PUSH_DISPATCH_NOT_CLAIMED', JSON.stringify({ kind, eventId: id }));
    return;
  }
  console.log('PUSH_DISPATCH_CLAIMED', JSON.stringify({ kind, eventId: id, pendingPreviouslySentTokens: marker.sentTokens.length }));
  try {
    const result = await sendToOwner(uid, data, marker.sentTokens, ttlSeconds);
    const sentTokens = [...new Set([...marker.sentTokens, ...(result.sentTokens || [])])];
    const status = result.failed > 0 ? 'partial_failed' : 'sent';
    await marker.ref.set({
      status, sentTokens, lastResult: { sent: result.sent, failed: result.failed },
      sentAt: status === 'sent' ? Date.now() : null,
      lastAttemptAt: Date.now(), error: result.failed ? 'Some devices failed; retrying failed devices on next poll.' : FieldValue.delete(),
      updatedAt: FieldValue.serverTimestamp()
    }, { merge: true });
    console.log(status.toUpperCase(), kind, id, JSON.stringify({ sent: result.sent, failed: result.failed, totalAccepted: sentTokens.length }));
  } catch (error) {
    await marker.ref.set({ status: 'failed', error: String(error.message || error).slice(0, 500), lastAttemptAt: Date.now(), updatedAt: FieldValue.serverTimestamp() }, { merge: true });
    console.error('FAILED', kind, id, error);
  }
}
async function resolveVehicle(token) {
  const found = await db.collectionGroup('vehicles').get();
  const vehicle = found.docs.find(item => item.get('qrToken') === token);
  if (!vehicle) return null;
  if (vehicle.get('qrDisabled') === true) return null;
  const parts = vehicle.ref.path.split('/');
  if (parts.length < 4 || parts[0] !== 'users') return null;
  return { uid: parts[1], registration: asString(vehicle.get('registration'), 'Your vehicle') };
}
async function pollChatMessages(cutoff) {
  const snapshot = await db.collectionGroup('messages').get();
  let recentVisitorMessages = 0, matchingPaths = 0, vehiclesResolved = 0;
  console.log('PUSH_SCAN_CHAT_START', JSON.stringify({ scanned: snapshot.size }));
  // Prioritize the newest visitor messages so a large historical chat collection
  // cannot make the latest message wait behind older records.
  const messages = snapshot.docs.slice().sort((a, b) =>
    (timestampMillis(b.get('createdAt')) ?? 0) - (timestampMillis(a.get('createdAt')) ?? 0)
  );
  for (const doc of messages) {
    const msg = doc.data();
    const createdAtMs = timestampMillis(msg.createdAt);
    console.log('PUSH_CHAT_MESSAGE_INSPECT', JSON.stringify({ pathHash: crypto.createHash('sha256').update(doc.ref.path).digest('hex').slice(0, 12), senderRole: asString(msg.senderRole, '<missing>'), createdAtType: msg.createdAt === null || msg.createdAt === undefined ? 'missing' : typeof msg.createdAt, createdAtMs, ageMs: createdAtMs === null ? null : Date.now() - createdAtMs }));
    if (createdAtMs === null || createdAtMs <= cutoff) continue;
    const p = doc.ref.path.split('/');
    if (p.length === 4 && p[0] === 'adminConversations' && p[2] === 'messages' && msg.senderRole === 'admin') {
      const conversationId = p[1];
      const conversation = await db.collection('adminConversations').doc(conversationId).get();
      if (!conversation.exists || conversation.get('status') !== 'open') continue;
      if ((timestampMillis(conversation.get('createdAt')) ?? 0) === createdAtMs) continue; // Initial message is already covered by adminAlerts push.
      const uid = asString(conversation.get('uid'));
      if (!uid) continue;
      await dispatch('ADMIN_CONVERSATION_MESSAGE', doc.ref.path, uid, {
        kind: 'CHAT_MESSAGE', title: 'New ParkMate support message',
        body: asString(msg.text, 'ParkMate support sent you a message.').slice(0, 160),
        registration: asString(conversation.get('registration'), 'ParkMate Support'),
        token: asString(conversation.get('token')), threadId: conversationId,
        conversationId, conversationType: 'admin',
      });
      continue;
    }
    if (p.length === 4 && p[0] === 'adminConversations' && p[2] === 'messages' && msg.senderRole === 'user') {
      const conversationId = p[1];
      const conversation = await db.collection('adminConversations').doc(conversationId).get();
      if (!conversation.exists || conversation.get('status') !== 'open') continue;
      const admins = await db.collection('adminUsers').where('active', '==', true).get();
      for (const admin of admins.docs) {
        if (admin.id === asString(conversation.get('uid'))) continue;
        await dispatch('ADMIN_CONVERSATION_REPLY', `${doc.ref.path}:${admin.id}`, admin.id, {
          kind: 'CHAT_MESSAGE', title: 'QR owner replied in ParkMate',
          body: asString(msg.text, 'A QR owner sent a support reply.').slice(0, 160),
          registration: asString(conversation.get('registration'), 'ParkMate Support'),
          token: asString(conversation.get('token')), threadId: conversationId,
          conversationId, conversationType: 'admin',
        });
      }
      continue;
    }
    if (p.length === 6 && p[0] === 'publicVehicles' && p[2] === 'chats' && p[4] === 'messages' && msg.senderRole === 'owner') {
      const token = p[1], threadId = p[3];
      const thread = await db.collection('publicVehicles').doc(token).collection('chats').doc(threadId).get();
      if (!thread.exists || thread.get('status') === 'resolved' || thread.get('status') === 'closed') continue;
      const visitorUid = asString(thread.get('visitorUid'));
      if (!visitorUid) continue;
      await dispatchVisitorReply(doc.ref.path, token, threadId, visitorUid, {
        kind: 'CHAT_MESSAGE',
        title: 'ParkMate: owner replied',
        body: asString(msg.text, 'The vehicle owner replied to your message.').slice(0, 160),
        token, threadId, conversationType: 'public',
      });
      continue;
    }
    if (msg.senderRole !== 'visitor' || p.length !== 6 || p[0] !== 'publicVehicles' || p[2] !== 'chats' || p[4] !== 'messages') continue;
    recentVisitorMessages++;
    matchingPaths++;
    const token = p[1], threadId = p[3];
    const thread = await db.collection('publicVehicles').doc(token).collection('chats').doc(threadId).get();
    if (!thread.exists || thread.get('status') === 'resolved' || thread.get('status') === 'closed') continue;
    const vehicle = await resolveVehicle(token);
    if (!vehicle) { console.warn('PUSH_CHAT_OWNER_LOOKUP_MISS', JSON.stringify({ path: doc.ref.path, tokenHint: crypto.createHash('sha256').update(token).digest('hex').slice(0, 10) })); continue; }
    vehiclesResolved++;
    await dispatch('CHAT_MESSAGE', doc.ref.path, vehicle.uid, {
      kind: 'CHAT_MESSAGE', title: 'New ParkMate message',
      body: asString(msg.text, 'A visitor sent you a message.').slice(0, 160),
      registration: vehicle.registration, token, threadId,
    });
  }
  console.log('PUSH_SCAN_CHAT_RESULT', JSON.stringify({ scanned: snapshot.size, recentVisitorMessages, matchingPaths, vehiclesResolved }));
}
async function pollUrgentAlerts(cutoff) {
  const snapshot = await db.collectionGroup('reports').get();
  let recentUrgentAlerts = 0, matchingPaths = 0, vehiclesResolved = 0;
  console.log('PUSH_SCAN_URGENT_START', JSON.stringify({ scanned: snapshot.size }));
  for (const doc of snapshot.docs) {
    const report = doc.data();
    if (typeof report.createdAt !== 'number' || report.createdAt <= cutoff) continue;
    const p = doc.ref.path.split('/');
    if (p.length !== 4 || p[0] !== 'publicVehicles' || p[2] !== 'reports') continue;
    const urgent = report.category === 'HIGH_LEVEL_ALERT';
    if (!urgent && !asString(report.category)) continue;
    recentUrgentAlerts++;
    matchingPaths++;
    const token = p[1];
    const vehicle = await resolveVehicle(token);
    if (!vehicle) { console.warn('PUSH_ALERT_OWNER_LOOKUP_MISS', JSON.stringify({ path: doc.ref.path, tokenHint: crypto.createHash('sha256').update(token).digest('hex').slice(0, 10) })); continue; }
    vehiclesResolved++;
    await dispatch(urgent ? 'HIGH_LEVEL_ALERT' : 'PARKING_REPORT', doc.ref.path, vehicle.uid, urgent ? {
      kind: 'HIGH_LEVEL_ALERT', title: 'Urgent vehicle alert',
      body: 'A visitor needs your immediate attention. Please check your vehicle.',
      registration: vehicle.registration, reportId: doc.id, token,
    } : {
      kind: 'PARKING_REPORT', title: 'New parking report',
      body: (asString(report.category, 'Parking report') + ': ' + asString(report.message)).slice(0, 220),
      registration: vehicle.registration, reportId: doc.id, token,
    }, urgent ? 3600 : 86400);
  }
  console.log('PUSH_SCAN_URGENT_RESULT', JSON.stringify({ scanned: snapshot.size, recentUrgentAlerts, matchingPaths, vehiclesResolved }));
}
async function updateConversationEmailStatus(alert, status, error = '') {
  const conversationId = asString(alert.conversationId);
  if (!conversationId) return;
  await db.collection('adminConversations').doc(conversationId).set({
    emailStatus: status,
    emailUpdatedAt: Date.now(),
    emailError: error || FieldValue.delete(),
  }, { merge: true });
}
async function sendOwnerAlertEmail(alertDoc, alert) {
  const currentStatus = asString(alert.emailStatus, 'pending');
  if (!['pending', 'failed', 'not_configured', 'sending'].includes(currentStatus)) return;
  const now = Date.now();
  const lastAttempt = typeof alert.emailUpdatedAt === 'number' ? alert.emailUpdatedAt : 0;
  // Retry on later five-minute worker runs, including alerts created before the
  // Resend secrets were configured. Avoid hammering the provider on every poll.
  if (lastAttempt && now - lastAttempt < 5 * 60 * 1000) return;
  const to = asString(alert.ownerEmail).trim();
  if (!to) {
    await alertDoc.ref.update({ emailStatus: 'no_owner_email', emailUpdatedAt: now });
    await updateConversationEmailStatus(alert, 'no_owner_email');
    return;
  }
  if (!process.env.RESEND_API_KEY || !process.env.RESEND_FROM_EMAIL) {
    const configError = 'Add RESEND_API_KEY and RESEND_FROM_EMAIL GitHub Actions secrets to enable owner email.';
    await alertDoc.ref.update({ emailStatus: 'not_configured', emailUpdatedAt: now, emailError: configError });
    await updateConversationEmailStatus(alert, 'not_configured', configError);
    console.warn('OWNER_ALERT_EMAIL_NOT_CONFIGURED', JSON.stringify({ alertId: alertDoc.id }));
    return;
  }
  try {
    await alertDoc.ref.update({ emailStatus: 'sending', emailUpdatedAt: now, emailAttempts: FieldValue.increment(1), emailError: FieldValue.delete() });
    await updateConversationEmailStatus(alert, 'sending');
    const response = await fetch('https://api.resend.com/emails', {
      method: 'POST',
      headers: {
        Authorization: `Bearer ${process.env.RESEND_API_KEY}`,
        'Content-Type': 'application/json',
        'Idempotency-Key': `parkmate-admin-alert-${alertDoc.id}`,
      },
      body: JSON.stringify({
        from: process.env.RESEND_FROM_EMAIL,
        to: [to],
        subject: 'ParkMate QR: Administrator alert for your vehicle',
        text: `An administrator has sent you a message about your vehicle ${asString(alert.registration, 'registered vehicle')}. Open ParkMate and visit Inbox to reply.\\n\\nParkMate QR Support`,
      }),
    });
    if (!response.ok) throw new Error(`Resend returned HTTP ${response.status}: ${(await response.text()).slice(0, 300)}`);
    await alertDoc.ref.update({ emailStatus: 'sent', emailSentAt: Date.now(), emailError: FieldValue.delete() });
    await updateConversationEmailStatus(alert, 'sent');
    console.log('OWNER_ALERT_EMAIL_SENT', JSON.stringify({ alertId: alertDoc.id }));
  } catch (error) {
    const failureMessage = String(error.message || error).slice(0, 300);
    await alertDoc.ref.update({
      emailStatus: 'failed',
      emailUpdatedAt: Date.now(),
      emailError: failureMessage,
    });
    await updateConversationEmailStatus(alert, 'failed', failureMessage);
    console.error('OWNER_ALERT_EMAIL_FAILED', JSON.stringify({ alertId: alertDoc.id, message: String(error.message || error) }));
  }
}
async function migrateLegacyAdminAlerts() {
  const snapshot = await db.collection('adminAlerts').get();
  let migrated = 0;
  for (const alertDoc of snapshot.docs) {
    const alert = alertDoc.data();
    if (asString(alert.conversationId) || !asString(alert.uid) || !asString(alert.body)) continue;
    const conversationId = asString(alert.reportId) || `legacy_${alertDoc.id}`;
    const createdAt = typeof alert.createdAt === 'number' ? alert.createdAt : Date.now();
    const conversationRef = db.collection('adminConversations').doc(conversationId);
    const existing = await conversationRef.get();
    let reportStatus = 'open';
    if (asString(alert.reportId)) {
      const report = await db.collection('publicAbuseReports').doc(asString(alert.reportId)).get();
      if (report.exists && ['reviewed', 'resolved', 'dismissed'].includes(asString(report.get('status')))) reportStatus = 'resolved';
    }
    const existingMessageAt = existing.exists && typeof existing.get('lastMessageAt') === 'number' ? existing.get('lastMessageAt') : 0;
    const useLegacyMessageAsPreview = !existing.exists || createdAt >= existingMessageAt;
    await conversationRef.set({
      uid: asString(alert.uid),
      token: asString(alert.token),
      registration: asString(alert.registration, 'Your vehicle'),
      reportId: asString(alert.reportId, alertDoc.id),
      status: reportStatus === 'resolved' ? 'resolved' : (existing.exists ? asString(existing.get('status'), reportStatus) : reportStatus),
      createdAt: existing.exists ? (existing.get('createdAt') || createdAt) : createdAt,
      updatedAt: useLegacyMessageAsPreview ? createdAt : (existing.get('updatedAt') || createdAt),
      lastMessageAt: Math.max(existingMessageAt, createdAt),
      ...(useLegacyMessageAsPreview ? {
        lastMessage: asString(alert.body).slice(0, 1000),
        lastSenderRole: 'admin',
      } : {}),
      emailStatus: existing.exists ? asString(existing.get('emailStatus'), asString(alert.emailStatus, 'no_owner_email')) : asString(alert.emailStatus, 'no_owner_email'),
      ...(reportStatus === 'resolved' && !existing.exists ? { closedAt: createdAt } : {}),
    }, { merge: true });
    await conversationRef.collection('messages').doc(`legacy_${alertDoc.id}`).set({
      text: asString(alert.body).slice(0, 1000),
      senderUid: 'system',
      senderRole: 'admin',
      createdAt,
    }, { merge: true });
    await alertDoc.ref.update({ conversationId });
    migrated++;
  }
  if (migrated) console.log('ADMIN_ALERTS_MIGRATED_TO_CHAT', JSON.stringify({ migrated }));
}

async function pollAdminAlerts(cutoff) {
  await migrateLegacyAdminAlerts();
  const [recentSnapshot, emailRetrySnapshot] = await Promise.all([
    db.collection('adminAlerts').where('createdAt', '>', cutoff).get(),
    db.collection('adminAlerts').where('emailStatus', 'in', ['pending', 'failed', 'not_configured', 'sending']).get(),
  ]);
  const alertsById = new Map();
  recentSnapshot.docs.forEach(doc => alertsById.set(doc.id, doc));
  emailRetrySnapshot.docs.forEach(doc => alertsById.set(doc.id, doc));
  console.log('PUSH_SCAN_ADMIN_RESULT', JSON.stringify({
    recentAlerts: recentSnapshot.size, emailRetries: emailRetrySnapshot.size,
  }));
  for (const doc of alertsById.values()) {
    const alert = doc.data();
    if (!alert.uid || !alert.body) continue;
    const conversationId = asString(alert.conversationId);
    if (conversationId) {
      const conversation = await db.collection('adminConversations').doc(conversationId).get();
      if (!conversation.exists || conversation.get('status') !== 'open') {
        if (conversation.exists && ['pending', 'failed', 'not_configured', 'sending'].includes(asString(alert.emailStatus, ''))) {
          const cancelledAt = Date.now();
          const cancellation = 'Email cancelled because the support conversation was resolved before dispatch.';
          await doc.ref.update({ emailStatus: 'cancelled', emailUpdatedAt: cancelledAt, emailError: cancellation });
          await conversation.ref.set({ emailStatus: 'cancelled', emailUpdatedAt: cancelledAt, emailError: cancellation }, { merge: true });
        }
        continue;
      }
    }
    const createdAt = typeof alert.createdAt === 'number' ? alert.createdAt : 0;
    const tasks = [];
    if (createdAt > cutoff) {
      tasks.push(dispatch('ADMIN_ALERT', doc.ref.path, alert.uid, {
        kind: 'ADMIN_ALERT', title: asString(alert.title, 'ParkMate administrator alert'),
        body: asString(alert.body).slice(0, 300),
        registration: asString(alert.registration, 'Your vehicle'),
        reportId: asString(alert.reportId, doc.id), token: asString(alert.token),
        conversationId: asString(alert.conversationId),
      }));
    }
    if (['pending', 'failed', 'not_configured', 'sending'].includes(asString(alert.emailStatus, ''))) {
      tasks.push(sendOwnerAlertEmail(doc, alert));
    }
    await Promise.allSettled(tasks);
  }
}

async function pollBetaFeedbackEmails(cutoff) {
  const [recent, retry] = await Promise.all([
    db.collection('betaFeedbackReports').where('createdAt', '>', cutoff).get(),
    db.collection('betaFeedbackReports').where('emailStatus', 'in', ['pending', 'failed', 'not_configured']).get(),
  ]);
  const reports = new Map();
  recent.docs.forEach(doc => reports.set(doc.id, doc));
  retry.docs.forEach(doc => reports.set(doc.id, doc));
  console.log('BETA_FEEDBACK_EMAIL_SCAN', JSON.stringify({ recent: recent.size, retries: retry.size }));
  for (const doc of reports.values()) {
    const report = doc.data();
    if (['sent', 'sending'].includes(asString(report.emailStatus))) continue;
    const now = Date.now();
    const lastAttempt = typeof report.emailUpdatedAt === 'number' ? report.emailUpdatedAt : 0;
    if (lastAttempt && now - lastAttempt < 5 * 60 * 1000) continue;
    if (!process.env.RESEND_API_KEY || !process.env.RESEND_FROM_EMAIL) {
      await doc.ref.update({
        emailStatus: 'not_configured',
        emailUpdatedAt: now,
        emailError: 'Configure RESEND_API_KEY and RESEND_FROM_EMAIL GitHub Actions secrets to enable email.',
      });
      continue;
    }
    const subject = '[ParkMate Beta] ' + asString(report.category, 'Feedback') + ': ' + asString(report.title, 'New report').slice(0, 100);
    const body = [
      'A new ParkMate beta report was submitted.',
      '',
      'Category: ' + asString(report.category, 'Other'),
      'Title: ' + asString(report.title, 'Untitled'),
      'Details: ' + asString(report.details, 'No details'),
      'Reporter: ' + asString(report.reporterName, 'Not provided') + ' <' + asString(report.reporterEmail, 'No email') + '>',
      'App version: ' + asString(report.appVersion, 'Unknown'),
      'Platform: ' + asString(report.platform, 'Unknown'),
      'Device: ' + asString(report.deviceInfo, 'Unavailable'),
      'Report ID: ' + doc.id,
      '',
      'Review in ParkMate Admin Center → Beta Feedback.',
    ].join('\n');
    try {
      await doc.ref.update({ emailStatus: 'sending', emailUpdatedAt: now, emailAttempts: FieldValue.increment(1), emailError: FieldValue.delete() });
      const response = await fetch('https://api.resend.com/emails', {
        method: 'POST',
        headers: {
          Authorization: 'Bearer ' + process.env.RESEND_API_KEY,
          'Content-Type': 'application/json',
          'Idempotency-Key': 'parkmate-beta-feedback-' + doc.id,
        },
        body: JSON.stringify({ from: process.env.RESEND_FROM_EMAIL, to: ['aqiffarooqui@gmail.com'], subject, text: body }),
      });
      if (!response.ok) throw new Error('Resend returned HTTP ' + response.status + ': ' + (await response.text()).slice(0, 250));
      await doc.ref.update({ emailStatus: 'sent', emailSentAt: Date.now(), emailError: FieldValue.delete() });
      console.log('BETA_FEEDBACK_EMAIL_SENT', JSON.stringify({ reportId: doc.id }));
    } catch (error) {
      await doc.ref.update({ emailStatus: 'failed', emailUpdatedAt: Date.now(), emailError: String(error.message || error).slice(0, 300) });
      console.error('BETA_FEEDBACK_EMAIL_FAILED', JSON.stringify({ reportId: doc.id, message: String(error.message || error) }));
    }
  }
}

async function main() {
  const cutoff = Date.now() - WINDOW_MS;
  console.log('PUSH_POLL_STARTED', JSON.stringify({ projectId: 'parkmate-qr', cutoff }));
  const results = await Promise.allSettled([
    pollChatMessages(cutoff),
    pollUrgentAlerts(cutoff),
    pollAdminAlerts(cutoff),
    pollBetaFeedbackEmails(cutoff),
  ]);
  const failures = results.filter(result => result.status === 'rejected');
  if (failures.length) {
    for (const failure of failures) console.error('PUSH_PIPELINE_FAILED', failure.reason);
    throw new Error(`${failures.length} notification pipeline(s) failed; workflow will report failure.`);
  }
  console.log('ParkMate free FCM polling completed.');
}
main().catch(error => { console.error(error); process.exitCode = 1; });
