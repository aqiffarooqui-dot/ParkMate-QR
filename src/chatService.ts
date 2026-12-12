import { addDoc, collection, doc, onSnapshot, orderBy, query, setDoc } from 'firebase/firestore'
import { signInAnonymously } from 'firebase/auth'
import { auth, db } from './firebase'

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
  await addDoc(collection(db, 'publicVehicles', token, 'chats', thread.id, 'messages'), {
    text: text.trim(), senderUid: uid, senderRole: 'visitor', createdAt: Date.now(),
  })
  return thread.id
}

export async function sendChatMessage(token: string, threadId: string, text: string, role: 'visitor' | 'owner') {
  const uid = await ensureChatIdentity()
  const threadRef = doc(db, 'publicVehicles', token, 'chats', threadId)
  await addDoc(collection(threadRef, 'messages'), { text: text.trim(), senderUid: uid, senderRole: role, createdAt: Date.now() })
  await setDoc(threadRef, { lastMessage: text.trim(), lastSenderRole: role, updatedAt: Date.now() }, { merge: true })
}

export function watchChatMessages(token: string, threadId: string, callback: (items: ChatMessage[]) => void, onError: (error: Error) => void) {
  const q = query(collection(db, 'publicVehicles', token, 'chats', threadId, 'messages'), orderBy('createdAt', 'asc'))
  return onSnapshot(q, snapshot => callback(snapshot.docs.map(d => ({ id: d.id, ...d.data() }) as ChatMessage)), onError)
}

export function watchOwnerChats(token: string, callback: (items: ChatThread[]) => void, onError: (error: Error) => void) {
  const q = query(collection(db, 'publicVehicles', token, 'chats'), orderBy('updatedAt', 'desc'))
  return onSnapshot(q, snapshot => callback(snapshot.docs.map(d => ({ id: d.id, token, ...d.data() }) as ChatThread)), onError)
}
