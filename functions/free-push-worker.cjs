'use strict';

const { initializeApp, applicationDefault, getApps } = require('firebase-admin/app');
const { getFirestore, FieldValue } = require('firebase-admin/firestore');
const { getMessaging } = require('firebase-admin/messaging');
const crypto = require('node:crypto');

if (!getApps().length) initializeApp({ credential: applicationDefault(), projectId: 'parkmate-qr' });
const db = getFirestore();
const messaging = getMessaging();
const WINDOW_MS = 20 * 60 * 1000;
const CLAIM_STALE_MS = 10 * 60 * 1000;

function eventKey(kind, id) {
  return crypto.createHash('sha256').update(kind + ':' + id).digest('hex');
}
function asString(value, fallback = '') {
  return typeof value === 'string' ? value : fallback;
}
async function claim(kind, id) {
  const ref = db.collection('_parkmatePushDispatch').doc(eventKey(kind, id));
  return db.runTransaction(async tx => {
    const snap = await tx.get(ref);
    const now = Date.now();
    if (snap.exists && snap.get('status') === 'sent') return null;
    if (snap.exists && snap.get('status') === 'processing' && now - (snap.get('claimedAt') || 0) < CLAIM_STALE_MS) return null;
    tx.set(ref, { kind, eventId: id, status: 'processing', claimedAt: now, updatedAt: FieldValue.serverTimestamp() }, { merge: true });
    return ref;
  });
}
async function sendToOwner(uid, data, ttlSeconds = 86400) {
  const snapshot = await db.collection('users').doc(uid).collection('devices').get();
  const devices = snapshot.docs.map(doc => ({ ref: doc.ref, token: doc.get('fcmToken') }))
    .filter(item => typeof item.token === 'string' && item.token.length > 0);
  if (!devices.length) throw new Error('No registered FCM device tokens for owner; will retry on next poll.');
  const response = await messaging.sendEachForMulticast({
    tokens: devices.map(item => item.token),
    data: Object.fromEntries(Object.entries(data).map(([k, v]) => [k, String(v ?? '')])),
    android: { priority: 'high', ttl: ttlSeconds * 1000 },
  });
  const invalid = [];
  response.responses.forEach((result, index) => {
    const code = result.error && result.error.code;
    if (code === 'messaging/registration-token-not-registered' || code === 'messaging/invalid-registration-token') invalid.push(devices[index].ref);
  });
  await Promise.all(invalid.map(ref => ref.delete()));
  const successCount = response.successCount || 0;
  if (!successCount) {
    const errors = response.responses.map(r => r.error && r.error.code).filter(Boolean).slice(0, 3);
    throw new Error('FCM did not accept any device token: ' + errors.join(', '));
  }
  return { sent: successCount, failed: response.failureCount || 0 };
}
async function dispatch(kind, id, uid, data, ttlSeconds = 86400) {
  const marker = await claim(kind, id);
  if (!marker) return;
  try {
    const result = await sendToOwner(uid, data, ttlSeconds);
    await marker.set({ status: 'sent', sentAt: Date.now(), result, updatedAt: FieldValue.serverTimestamp() }, { merge: true });
    console.log('SENT', kind, id, JSON.stringify(result));
  } catch (error) {
    await marker.set({ status: 'failed', error: String(error.message || error).slice(0, 500), updatedAt: FieldValue.serverTimestamp() }, { merge: true });
    console.error('FAILED', kind, id, error);
  }
}
async function resolveVehicle(token) {
  const found = await db.collectionGroup('vehicles').where('qrToken', '==', token).limit(1).get();
  if (found.empty) return null;
  const vehicle = found.docs[0];
  if (vehicle.get('qrDisabled') === true) return null;
  const parts = vehicle.ref.path.split('/');
  if (parts.length < 4 || parts[0] !== 'users') return null;
  return { uid: parts[1], registration: asString(vehicle.get('registration'), 'Your vehicle') };
}
async function pollChatMessages(cutoff) {
  const snapshot = await db.collectionGroup('messages').get();
  for (const doc of snapshot.docs) {
    const msg = doc.data();
    if (typeof msg.createdAt !== 'number' || msg.createdAt <= cutoff || msg.senderRole !== 'visitor') continue;
    const p = doc.ref.path.split('/');
    if (p.length !== 6 || p[0] !== 'publicVehicles' || p[2] !== 'chats' || p[4] !== 'messages') continue;
    const token = p[1], threadId = p[3];
    const vehicle = await resolveVehicle(token);
    if (!vehicle) continue;
    await dispatch('CHAT_MESSAGE', doc.ref.path, vehicle.uid, {
      kind: 'CHAT_MESSAGE', title: 'New ParkMate message',
      body: asString(msg.text, 'A visitor sent you a message.').slice(0, 160),
      registration: vehicle.registration, token, threadId,
    });
  }
}
async function pollUrgentAlerts(cutoff) {
  const snapshot = await db.collectionGroup('reports').get();
  for (const doc of snapshot.docs) {
    const report = doc.data();
    if (typeof report.createdAt !== 'number' || report.createdAt <= cutoff || report.category !== 'HIGH_LEVEL_ALERT') continue;
    const p = doc.ref.path.split('/');
    if (p.length !== 4 || p[0] !== 'publicVehicles' || p[2] !== 'reports') continue;
    const token = p[1];
    const vehicle = await resolveVehicle(token);
    if (!vehicle) continue;
    await dispatch('HIGH_LEVEL_ALERT', doc.ref.path, vehicle.uid, {
      kind: 'HIGH_LEVEL_ALERT', title: 'Urgent vehicle alert',
      body: 'A visitor needs your immediate attention. Please check your vehicle.',
      registration: vehicle.registration, reportId: doc.id, token,
    }, 60);
  }
}
async function pollAdminAlerts(cutoff) {
  const snapshot = await db.collection('adminAlerts').where('createdAt', '>', cutoff).get();
  for (const doc of snapshot.docs) {
    const alert = doc.data();
    if (!alert.uid || !alert.body) continue;
    await dispatch('ADMIN_ALERT', doc.ref.path, alert.uid, {
      kind: 'ADMIN_ALERT', title: asString(alert.title, 'ParkMate administrator alert'),
      body: asString(alert.body).slice(0, 300),
      registration: asString(alert.registration, 'Your vehicle'),
      reportId: asString(alert.reportId, doc.id), token: asString(alert.token),
    });
  }
}
async function main() {
  const cutoff = Date.now() - WINDOW_MS;
  await pollChatMessages(cutoff);
  await pollUrgentAlerts(cutoff);
  await pollAdminAlerts(cutoff);
  console.log('ParkMate free FCM polling completed.');
}
main().catch(error => { console.error(error); process.exitCode = 1; });
