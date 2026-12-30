import { addDoc, collection, doc, onSnapshot, orderBy, query, setDoc, updateDoc } from 'firebase/firestore'
import { signInAnonymously } from 'firebase/auth'
import { app, auth, db } from './firebase'
import { notifyParkMateRelay } from './pushRelay'

export type ChatMessage = { id: string; text: string; senderUid: string; senderRole: 'visitor' | 'owner'; createdAt?: number; deliveredAt?: number; seenAt?: number }
export type ChatThread = { id: string; token: string; vehicleId: string; registration: string; visitorUid: string; lastMessage: string; updatedAt: number }

export async function ensureChatIdentity() {
  await auth.authStateReady()
  const user = auth.currentUser ?? (await signInAnonymously(auth)).user
  // Firebase manages token refresh automatically. Avoid forcing a network refresh
  // on every chat send; the relay obtains the cached/current token when needed.
  return user.uid
}

export async function startVehicleChat(token: string, vehicle: { vehicleId: string; registration: string }, text: string) {
  const uid = await ensureChatIdentity()
  const thread = await addDoc(collection(db, 'publicVehicles', token, 'chats'), {
    vehicleId: vehicle.vehicleId,
    registration: vehicle.registration,
    visitorUid: uid,
    lastMessage: text.trim(),
    lastSenderRole: 'visitor',
    updatedAt: Date.now(),
    createdAt: Date.now(),
  })
  const message = await addDoc(collection(db, 'publicVehicles', token, 'chats', thread.id, 'messages'), {
    text: text.trim(), senderUid: uid, senderRole: 'visitor', createdAt: Date.now(),
  })
  void notifyParkMateRelay('CHAT_MESSAGE', message.path)
  return thread.id
}

export async function sendChatMessage(token: string, threadId: string, text: string, role: 'visitor' | 'owner') {
  const uid = await ensureChatIdentity()
  const threadRef = doc(db, 'publicVehicles', token, 'chats', threadId)
  const message = await addDoc(collection(threadRef, 'messages'), { text: text.trim(), senderUid: uid, senderRole: role, createdAt: Date.now() })
  // Start the fast push relay immediately after the message is persisted.
  // Updating thread preview metadata can continue without delaying notification dispatch.
  void notifyParkMateRelay('CHAT_MESSAGE', message.path)
  await setDoc(threadRef, { lastMessage: text.trim(), lastSenderRole: role, updatedAt: Date.now() }, { merge: true })
}

export function watchChatMessages(token: string, threadId: string, callback: (items: ChatMessage[]) => void, onError: (error: Error) => void) {
  const q = query(collection(db, 'publicVehicles', token, 'chats', threadId, 'messages'), orderBy('createdAt', 'asc'))
  return onSnapshot(q, snapshot => callback(snapshot.docs.map(d => ({ id: d.id, ...d.data() }) as ChatMessage)), onError)
}

export async function markChatMessageDelivered(token: string, threadId: string, message: ChatMessage, markSeen = false) {
  const changes: Record<string, number> = {}
  if (!message.deliveredAt) changes.deliveredAt = Date.now()
  if (markSeen && !message.seenAt) changes.seenAt = Date.now()
  if (Object.keys(changes).length) {
    await updateDoc(doc(db, 'publicVehicles', token, 'chats', threadId, 'messages', message.id), changes)
  }
}

export function watchOwnerChats(token: string, callback: (items: ChatThread[]) => void, onError: (error: Error) => void) {
  const q = query(collection(db, 'publicVehicles', token, 'chats'), orderBy('updatedAt', 'desc'))
  return onSnapshot(q, snapshot => callback(snapshot.docs.map(d => ({ id: d.id, token, ...d.data() }) as ChatThread)), onError)
}


/**
 * Opt-in browser push for replies in a public QR chat.
 * Permission is requested only after the visitor presses the enable button.
 */
/**
 * Register or refresh the visitor's browser token for owner replies.
 * This is safe to call again after a page reload when permission is already granted.
 */
export async function registerVisitorChatNotifications(token: string, threadId: string) {
  if (typeof window === 'undefined' || !('Notification' in window) || !('serviceWorker' in navigator)) {
    throw new Error('This browser does not support web notifications.')
  }
  if (Notification.permission !== 'granted') {
    throw new Error('Allow notifications in your browser first, then try again.')
  }
  const vapidKey = import.meta.env.VITE_FIREBASE_VAPID_KEY
  if (!vapidKey) throw new Error('Web notifications are not configured on this ParkMate website yet.')

  const { isSupported, getMessaging, getToken } = await import('firebase/messaging')
  if (!(await isSupported())) throw new Error('This browser does not support Firebase web push.')

  const registration = await navigator.serviceWorker.register('/firebase-messaging-sw.js', { updateViaCache: 'none' })
  await registration.update().catch(() => undefined)
  await navigator.serviceWorker.ready
  const messaging = getMessaging(app)
  const fcmToken = await getToken(messaging, { vapidKey, serviceWorkerRegistration: registration })
  if (!fcmToken) throw new Error('The browser did not return a push token. Please try again.')

  const uid = await ensureChatIdentity()
  await setDoc(doc(db, 'publicVehicles', token, 'chats', threadId, 'visitorDevices', uid), {
    fcmToken,
    updatedAt: Date.now(),
  }, { merge: true })
  return true
}

/**
 * Ask permission from the button gesture, then register this chat's browser token.
 */
export async function enableVisitorChatNotifications(token: string, threadId: string) {
  if (typeof window === 'undefined' || !('Notification' in window) || !('serviceWorker' in navigator)) {
    throw new Error('This browser does not support web notifications.')
  }
  if (Notification.permission === 'denied') {
    throw new Error('Notifications are blocked in browser settings. Open site settings for parkmate-qr.web.app and allow notifications.')
  }
  const permission = Notification.permission === 'granted'
    ? 'granted'
    : await Notification.requestPermission()
  if (permission !== 'granted') throw new Error('Notification permission was not granted.')
  return registerVisitorChatNotifications(token, threadId)
}
