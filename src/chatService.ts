import { addDoc, collection, doc, onSnapshot, orderBy, query, setDoc } from 'firebase/firestore'
import { signInAnonymously } from 'firebase/auth'
import { app, auth, db } from './firebase'
import { notifyParkMateRelay } from './pushRelay'

export type ChatMessage = { id: string; text: string; senderUid: string; senderRole: 'visitor' | 'owner'; createdAt?: number }
export type ChatThread = { id: string; token: string; vehicleId: string; registration: string; visitorUid: string; lastMessage: string; updatedAt: number }

export async function ensureChatIdentity() {
  await auth.authStateReady()
  const user = auth.currentUser ?? (await signInAnonymously(auth)).user
  await user.getIdToken(true)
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
  await setDoc(threadRef, { lastMessage: text.trim(), lastSenderRole: role, updatedAt: Date.now() }, { merge: true })
  void notifyParkMateRelay('CHAT_MESSAGE', message.path)
}

export function watchChatMessages(token: string, threadId: string, callback: (items: ChatMessage[]) => void, onError: (error: Error) => void) {
  const q = query(collection(db, 'publicVehicles', token, 'chats', threadId, 'messages'), orderBy('createdAt', 'asc'))
  return onSnapshot(q, snapshot => callback(snapshot.docs.map(d => ({ id: d.id, ...d.data() }) as ChatMessage)), onError)
}

export function watchOwnerChats(token: string, callback: (items: ChatThread[]) => void, onError: (error: Error) => void) {
  const q = query(collection(db, 'publicVehicles', token, 'chats'), orderBy('updatedAt', 'desc'))
  return onSnapshot(q, snapshot => callback(snapshot.docs.map(d => ({ id: d.id, token, ...d.data() }) as ChatThread)), onError)
}


/**
 * Opt-in browser push for replies in a public QR chat.
 * Permission is requested only after the visitor presses the enable button.
 */
export async function enableVisitorChatNotifications(token: string, threadId: string) {
  if (typeof window === 'undefined' || !('Notification' in window) || !('serviceWorker' in navigator)) {
    throw new Error('This browser does not support web notifications.')
  }
  const vapidKey = import.meta.env.VITE_FIREBASE_VAPID_KEY
  if (!vapidKey) throw new Error('Web notifications are not configured on this ParkMate website yet.')
  if (Notification.permission === 'denied') {
    throw new Error('Notifications are blocked in browser settings. Allow them for parkmate-qr.web.app and try again.')
  }
  // Trigger the permission prompt directly from the visitor's button click,
  // before any asynchronous imports can consume the browser user gesture.
  const permission = Notification.permission === 'granted'
    ? 'granted'
    : await Notification.requestPermission()
  if (permission !== 'granted') throw new Error('Notification permission was not granted.')
  const { isSupported, getMessaging, getToken } = await import('firebase/messaging')
  if (!(await isSupported())) throw new Error('This browser does not support Firebase web push.')
  const registration = await navigator.serviceWorker.register('/firebase-messaging-sw.js')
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
