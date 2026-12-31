import { useEffect, useRef, useState, type FormEvent } from 'react'
import { markChatMessageDelivered, sendChatMessage, watchChatMessages, watchOwnerChats, type ChatMessage, type ChatThread } from './chatService'
import type { Vehicle } from './types'

export default function ChatInbox({ uid, vehicles }: { uid: string; vehicles: Vehicle[] }) {
  const [threads, setThreads] = useState<ChatThread[]>([])
  const [selected, setSelected] = useState<ChatThread | null>(null)
  const [messages, setMessages] = useState<ChatMessage[]>([])
  const [draft, setDraft] = useState('')
  const [error, setError] = useState('')
  const [sending, setSending] = useState(false)
  const messagesScrollRef = useRef<HTMLDivElement | null>(null)
  useEffect(() => {
    const stops = vehicles.filter(v => v.qrToken && !v.qrDisabled).map(v => watchOwnerChats(v.qrToken!, items => setThreads(old => [...old.filter(t => t.token !== v.qrToken), ...items].sort((a,b) => b.updatedAt-a.updatedAt)), e => setError(e.message)))
    return () => stops.forEach(stop => stop())
  }, [uid, vehicles])
  useEffect(() => {
    if (!selected) { setMessages([]); return }
    return watchChatMessages(selected.token, selected.id, setMessages, e => setError(e.message))
  }, [selected])
  useEffect(() => {
    const element = messagesScrollRef.current
    if (element) element.scrollTop = element.scrollHeight
  }, [messages])
  useEffect(() => {
    if (!selected || !messages.length || typeof document === 'undefined') return
    const updateReceipts = () => {
      if (document.visibilityState !== 'visible') return
      messages.filter(item => item.senderRole === 'visitor').forEach(item => {
        void markChatMessageDelivered(selected.token, selected.id, item, true).catch(reason =>
          console.warn('Could not update owner chat delivery status.', reason)
        )
      })
    }
    updateReceipts()
    document.addEventListener('visibilitychange', updateReceipts)
    return () => document.removeEventListener('visibilitychange', updateReceipts)
  }, [selected, messages])
    async function reply(e: FormEvent) {
    e.preventDefault(); if (!selected || !draft.trim() || sending) return
    setSending(true); setError('')
    try { await sendChatMessage(selected.token, selected.id, draft.trim(), 'owner'); setDraft('') }
    catch { setError('Reply could not be sent. Check your connection and Firestore rules.') }
    finally { setSending(false) }
  }
  return <section className="panel parkmate-chat-inbox">
    <div className="panel-heading"><div><p className="eyebrow">TWO-WAY MESSAGING</p><h2>Vehicle chat inbox</h2></div><span className="count">{threads.length}</span></div>
    {error && <p className="error">{error}</p>}
    {threads.length === 0 ? <p className="muted">No chats yet. When someone starts a chat from your vehicle QR, it will appear here.</p> : <div className="parkmate-chat-layout">
      <div className="parkmate-chat-list">{threads.map(thread => <button type="button" key={thread.id} className={selected?.id === thread.id ? 'parkmate-chat-thread active' : 'parkmate-chat-thread'} onClick={() => setSelected(thread)}><b>{thread.registration}</b><span>{thread.lastMessage}</span><small>{new Date(thread.updatedAt).toLocaleString()}</small></button>)}</div>
      <div className="parkmate-chat-conversation">{selected ? <><div className="parkmate-chat-title"><b>{selected.registration}</b><small>Visitor conversation · phone number hidden</small></div><div className="parkmate-chat-messages" ref={messagesScrollRef}>{messages.map(m => <div key={m.id} className={m.senderRole === 'owner' ? 'parkmate-chat-bubble mine' : 'parkmate-chat-bubble'}><small>{m.senderRole === 'owner' ? 'You' : 'Visitor'}</small><p>{m.text}</p>{m.senderRole === 'owner' && <small className="parkmate-chat-message-status">{m.seenAt ? '✓✓ Seen' : m.deliveredAt ? '✓✓ Delivered' : '✓ Sent'}</small>}</div>)}</div><form onSubmit={reply} className="parkmate-chat-reply"><input value={draft} onChange={e => setDraft(e.target.value)} maxLength={1000} placeholder="Write a reply…" /><button disabled={sending || !draft.trim()}>{sending ? 'Sending…' : 'Reply'}</button></form></> : <p className="muted">Select a conversation to read and reply.</p>}</div>
    </div>}
  </section>
}