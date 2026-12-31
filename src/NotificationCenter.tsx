import { useEffect, useState, type FormEvent } from 'react'
import { addDoc, collection, doc, getDoc, limit, onSnapshot, orderBy, query, setDoc, updateDoc, where } from 'firebase/firestore'
import { db } from './firebase'
import { enableParkMateNotifications, notifyParkMateRelay } from './pushRelay'

type Notice = { id: string; title: string; body: string; createdAt: number; kind: 'admin' | 'update' | 'message' | 'broadcast'; registration?: string; read?: boolean }

export default function NotificationCenter({ uid }: { uid: string }) {
  const [items, setItems] = useState<Notice[]>([])
  const [error, setError] = useState('')
  const [conversations, setConversations] = useState<Array<{id:string; registration?:string; status?:string; lastMessage?:string; lastMessageAt?:number}>>([])
  const [selectedConversationId, setSelectedConversationId] = useState('')
  const [messages, setMessages] = useState<Array<{id:string; text:string; senderRole:string; createdAt:number}>>([])
  const [draft, setDraft] = useState('')
  const [sending, setSending] = useState(false)
  const [pushEnabled, setPushEnabled] = useState(false)
  const [pushBusy, setPushBusy] = useState(false)
  const [pushMessage, setPushMessage] = useState('')

  useEffect(() => {
    const adminQuery = query(collection(db, 'adminAlerts'), where('uid', '==', uid), limit(50))
    const conversationQuery = query(collection(db, 'adminConversations'), where('uid', '==', uid), limit(50))
    const updateQuery = query(collection(db, 'appUpdates'), limit(50))
    const directQuery = query(collection(db, 'adminDirectMessages', uid, 'messages'), orderBy('createdAt', 'desc'), limit(50))
    const broadcastQuery = query(collection(db, 'adminBroadcasts'), orderBy('createdAt', 'desc'), limit(50))
    const adminStop = onSnapshot(adminQuery, snapshot => {
      const adminItems = snapshot.docs.map(item => {
        const data = item.data()
        return { id: item.id, title: String(data.title || 'Administrator alert'), body: String(data.body || ''), createdAt: Number(data.createdAt || 0), kind: 'admin' as const, registration: String(data.registration || '') }
      })
      setItems(current => [...current.filter(item => item.kind !== 'admin'), ...adminItems].sort((a, b) => b.createdAt - a.createdAt))
      setError('')
    }, e => setError(e.message))
    const conversationStop = onSnapshot(conversationQuery, snapshot => {
      const rows = snapshot.docs.map(item => ({ id: item.id, ...item.data() })) as typeof conversations
      rows.sort((a, b) => (b.lastMessageAt || 0) - (a.lastMessageAt || 0))
      setConversations(rows)
      if (!selectedConversationId && rows.find(item => item.status === 'open')) setSelectedConversationId(rows.find(item => item.status === 'open')!.id)
    }, e => setError(e.message))
    const updateStop = onSnapshot(updateQuery, snapshot => {
      const updates = snapshot.docs.map(item => {
        const data = item.data()
        return { id: item.id, title: String(data.title || 'ParkMate app update'), body: String(data.body || ''), createdAt: Number(data.createdAt || 0), kind: 'update' as const }
      })
      setItems(current => [...current.filter(item => item.kind !== 'update'), ...updates].sort((a, b) => b.createdAt - a.createdAt))
      setError('')
    }, e => setError(e.message))
    const directStop = onSnapshot(directQuery, snapshot => {
      const directItems = snapshot.docs.map(item => {
        const data = item.data()
        return { id: item.id, title: String(data.title || 'Message from ParkMate Team'), body: String(data.body || ''), createdAt: Number(data.createdAt || 0), kind: 'message' as const, read: data.read === true }
      })
      setItems(current => [...current.filter(item => item.kind !== 'message'), ...directItems].sort((a, b) => b.createdAt - a.createdAt))
    }, e => setError(e.message))
    const broadcastStop = onSnapshot(broadcastQuery, snapshot => {
      void Promise.all(snapshot.docs.map(async item => {
        const data = item.data()
        const receipt = await getDoc(doc(db, 'adminBroadcasts', item.id, 'receipts', uid)).catch(() => null)
        return { id: item.id, title: String(data.title || 'ParkMate announcement'), body: String(data.body || ''), createdAt: Number(data.createdAt || 0), kind: 'broadcast' as const, read: receipt?.exists() === true && receipt.data()?.read === true }
      })).then(broadcastItems => {
        setItems(current => [...current.filter(item => item.kind !== 'broadcast'), ...broadcastItems].sort((a, b) => b.createdAt - a.createdAt))
      }).catch(e => setError(e instanceof Error ? e.message : 'Could not load announcement read status.'))
    }, e => setError(e.message))
    return () => { adminStop(); conversationStop(); updateStop(); directStop(); broadcastStop() }
  }, [uid, selectedConversationId])

  async function markNoticeRead(item: Notice) {
    if ((item.kind !== 'broadcast' && item.kind !== 'message') || item.read === true) return
    try {
      if (item.kind === 'broadcast') {
        await setDoc(doc(db, 'adminBroadcasts', item.id, 'receipts', uid), { read: true, readAt: Date.now() }, { merge: true })
      } else {
        await updateDoc(doc(db, 'adminDirectMessages', uid, 'messages', item.id), { read: true, readAt: Date.now() })
      }
      setItems(current => current.map(row => row.id === item.id && row.kind === item.kind ? { ...row, read: true } : row))
    } catch (reason) {
      setError(reason instanceof Error ? reason.message : 'Could not save message read status.')
    }
  }


  useEffect(() => {
    if (!selectedConversationId) { setMessages([]); return }
    return onSnapshot(query(collection(db, 'adminConversations', selectedConversationId, 'messages'), orderBy('createdAt', 'asc'), limit(150)), snapshot => {
      setMessages(snapshot.docs.map(item => ({ id: item.id, ...item.data() })) as typeof messages)
    }, e => setError(e.message))
  }, [selectedConversationId])

  async function enableNotifications() {
    setPushBusy(true); setPushMessage('')
    try { await enableParkMateNotifications(uid); setPushEnabled(true); setPushMessage('Notifications enabled on this browser.') }
    catch (reason) { setPushMessage(reason instanceof Error ? reason.message : 'Could not enable notifications.') }
    finally { setPushBusy(false) }
  }

  async function replyToSupport(event: FormEvent) {
    event.preventDefault()
    const text = draft.trim()
    const conversation = conversations.find(item => item.id === selectedConversationId)
    if (!text || !conversation || conversation.status !== 'open' || sending) return
    setSending(true); setError('')
    try {
      const now = Date.now()
      const message = await addDoc(collection(db, 'adminConversations', conversation.id, 'messages'), { text, senderUid: uid, senderRole: 'user', createdAt: now })
      await updateDoc(doc(db, 'adminConversations', conversation.id), { lastMessage: text.slice(0, 1000), lastSenderRole: 'user', lastMessageAt: now, updatedAt: now })
      void notifyParkMateRelay('ADMIN_CONVERSATION_MESSAGE', message.path)
      setDraft('')
    } catch (e) { setError(e instanceof Error ? e.message : 'Could not send your support reply.') }
    finally { setSending(false) }
  }

  return <section className="notification-center">
    <div className="notification-heading"><div><p className="eyebrow">YOUR INBOX</p><h2>Notifications</h2><p>Admin alerts, support chat and ParkMate updates.</p></div><span>{items.length} items</span></div><div className="notification-push-controls">{pushEnabled ? <p className="success">✓ Notifications enabled on this browser.</p> : <button type="button" disabled={pushBusy} onClick={enableNotifications}>{pushBusy ? "Enabling…" : "Enable real-time notifications"}</button>}{pushMessage && <p className={pushEnabled ? "success" : "muted"}>{pushMessage}</p>}</div>
    {error && <p className="admin-error">Could not load all notifications: {error}</p>}
    {conversations.length > 0 && <section className="admin-reports"><div className="notification-heading"><div><p className="eyebrow">PARKMATE SUPPORT</p><h2>Support chat</h2><p>Replies from the ParkMate admin team.</p></div><span>{conversations.filter(item => item.status === 'open').length} open</span></div><div className="parkmate-chat-layout"><div className="parkmate-chat-list">{conversations.map(item => <button type="button" key={item.id} className={selectedConversationId === item.id ? 'parkmate-chat-thread active' : 'parkmate-chat-thread'} onClick={() => setSelectedConversationId(item.id)}><b>{item.registration || 'ParkMate support'}</b><span>{item.lastMessage || 'Support conversation'}</span><small>{item.status || 'open'}</small></button>)}</div><div className="parkmate-chat-conversation">{selectedConversationId ? <><div className="parkmate-chat-messages">{messages.map(message => <div key={message.id} className={message.senderRole === 'user' ? 'parkmate-chat-bubble mine' : 'parkmate-chat-bubble'}><small>{message.senderRole === 'user' ? 'You' : 'ParkMate Admin'}</small><p>{message.text}</p></div>)}</div>{conversations.find(item => item.id === selectedConversationId)?.status === 'open' ? <form onSubmit={replyToSupport} className="parkmate-chat-reply"><input value={draft} onChange={event => setDraft(event.target.value)} maxLength={1000} placeholder="Reply to ParkMate support…"/><button disabled={sending || !draft.trim()}>{sending ? 'Sending…' : 'Send reply'}</button></form> : <p className="muted">This conversation is closed.</p>}</> : <p className="muted">Select a support conversation.</p>}</div></div></section>}

    {items.length === 0 ? <div className="notification-empty"><b>You're all caught up.</b><p>New alerts, messages and ParkMate announcements will appear here.</p></div> : <div className="notification-list">{items.map(item => <article className="notification-item" key={item.kind + item.id} role={item.kind === 'broadcast' || item.kind === 'message' ? 'button' : undefined} tabIndex={item.kind === 'broadcast' || item.kind === 'message' ? 0 : undefined} onClick={() => { if (item.kind === 'broadcast' || item.kind === 'message') void markNoticeRead(item) }} onKeyDown={event => { if ((item.kind === 'broadcast' || item.kind === 'message') && (event.key === 'Enter' || event.key === ' ')) { event.preventDefault(); void markNoticeRead(item) } }}><div className={'notification-type ' + item.kind}>{item.kind === 'admin' ? 'ADMIN ALERT' : item.kind === 'update' ? 'APP UPDATE' : item.kind === 'message' ? 'PARKMATE TEAM · PRIVATE MESSAGE' : 'PARKMATE TEAM · ANNOUNCEMENT'}</div><div className="notification-copy"><h3>{item.title}</h3>{item.registration && <small>Vehicle: {item.registration}</small>}<p>{item.body}</p><time>{item.createdAt ? new Date(item.createdAt).toLocaleString() : 'Recently'}</time>{(item.kind === 'broadcast' || item.kind === 'message') && <small className="muted">{item.read ? 'Read' : 'Unread'}</small>}</div></article>)}</div>}
  </section>
}
