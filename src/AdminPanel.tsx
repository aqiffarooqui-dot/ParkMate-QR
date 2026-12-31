import { useEffect, useRef, useState, type FormEvent } from 'react'
import type { User } from 'firebase/auth'
import { addDoc, collection, doc, getDoc, limit, onSnapshot, orderBy, query, updateDoc, writeBatch } from 'firebase/firestore'
import { db } from './firebase'
import { notifyParkMateRelay } from './pushRelay'
import { resolveAbuseReportOwners, sendQROwnerAdminAlert, subscribeAbuseReports, updateAbuseReportStatus, deleteAbuseReport, type AbuseReport } from './vehicleService'
import { DEFAULT_FEATURE_FLAGS, PREMIUM_FEATURES, PREMIUM_PLANS, reviewPremiumRequest, saveFeatureFlags, savePaymentConfig, setUserPremium, subscribeAllPremiumRequests, subscribeAllUserProfiles, subscribeFeatureFlags, subscribePaymentConfig, type FeatureFlags, type PremiumPlan, type PremiumRequest, type UserProfile, setUserAccountAccess } from './premiumService'
import { saveUserFeatureOverrides, subscribeUserFeatureOverrides, type UserFeatureOverrides } from './premiumAccess'
import { BetaFeedbackInbox } from './BetaFeedback'

export default function AdminPanel({ user, onClose }: { user: User; onClose: () => void }) {
  const [reports, setReports] = useState<AbuseReport[]>([])
  const [requests, setRequests] = useState<PremiumRequest[]>([])
  const [profiles, setProfiles] = useState<UserProfile[]>([])
  const [upiId, setUpiId] = useState('')
  const [payeeName, setPayeeName] = useState('')
  const [instructions, setInstructions] = useState('')
  const [filter, setFilter] = useState<'all' | 'pending' | 'reviewed' | 'dismissed'>('all')
  const [tab, setTab] = useState<'payments' | 'users' | 'settings' | 'reports' | 'beta-feedback' | 'updates' | 'features' | 'chats' | 'messages' | 'new'>('new')
  const [busyId, setBusyId] = useState('')
  const [error, setError] = useState('')
  const [notice, setNotice] = useState('')
  const [updateTitle, setUpdateTitle] = useState('')
  const [updateBody, setUpdateBody] = useState('')
  const [featureFlags, setFeatureFlags] = useState<FeatureFlags>(DEFAULT_FEATURE_FLAGS)
  const [conversations, setConversations] = useState<Array<{id:string; uid:string; token?:string; registration?:string; status?:string; lastMessage?:string; lastMessageAt?:number}>>([])
  const [selectedConversationId, setSelectedConversationId] = useState('')
  const [conversationMessages, setConversationMessages] = useState<Array<{id:string; text:string; senderRole:string; createdAt:number}>>([])
  const [chatDraft, setChatDraft] = useState('')
  const [chatSending, setChatSending] = useState(false)
  const [messageMode, setMessageMode] = useState<'all' | 'individual'>('all')
  const [messageTargetUid, setMessageTargetUid] = useState('')
  const [messageTitle, setMessageTitle] = useState('')
  const [messageBody, setMessageBody] = useState('')
  const [messageSending, setMessageSending] = useState(false)
  const adminChatScrollRef = useRef<HTMLDivElement | null>(null)
  const [broadcasts, setBroadcasts] = useState<Array<{id:string; title:string; body:string; createdAt:number}>>([])
  const [broadcastReadCounts, setBroadcastReadCounts] = useState<Record<string, number>>({})
  const [directMessageHistory, setDirectMessageHistory] = useState<Array<{id:string; text:string; senderRole:string; createdAt:number}>>([])
  useEffect(() => subscribeAbuseReports(items => { void resolveAbuseReportOwners(items).then(setReports) }, e => setError(e.message)), [])
  useEffect(() => subscribeAllPremiumRequests(setRequests, e => setError(e.message)), [])
  useEffect(() => subscribeAllUserProfiles(setProfiles, e => setError(e.message)), [])
  useEffect(() => subscribePaymentConfig(value => { setUpiId(value.upiId || ''); setPayeeName(value.payeeName || ''); setInstructions(value.instructions || '') }, e => setError(e.message)), [])
  useEffect(() => subscribeFeatureFlags(setFeatureFlags, e => setError(e.message)), [])
  useEffect(() => {
    if (tab !== 'messages') return
    let receiptStops: Array<() => void> = []
    const stop = onSnapshot(query(collection(db, 'adminBroadcasts'), orderBy('createdAt', 'desc'), limit(30)), snapshot => {
      const rows = snapshot.docs.map(item => {
        const data = item.data()
        return { id: item.id, title: String(data.title || 'ParkMate announcement'), body: String(data.body || ''), createdAt: Number(data.createdAt || 0) }
      })
      setBroadcasts(rows)
      receiptStops.forEach(unsubscribe => unsubscribe())
      receiptStops = rows.map(row => onSnapshot(collection(db, 'adminBroadcasts', row.id, 'receipts'), receipts => {
        setBroadcastReadCounts(current => ({ ...current, [row.id]: receipts.docs.filter(receipt => receipt.data().read === true).length }))
      }, e => setError(e.message)))
    }, e => setError(e.message))
    return () => { stop(); receiptStops.forEach(unsubscribe => unsubscribe()) }
  }, [tab])
  useEffect(() => {
    if (tab !== 'messages' || messageMode !== 'individual' || !messageTargetUid) {
      setDirectMessageHistory([])
      return
    }
    const conversationId = `direct_${messageTargetUid}`
    return onSnapshot(query(collection(db, 'adminConversations', conversationId, 'messages'), orderBy('createdAt', 'asc'), limit(100)), snapshot => {
      setDirectMessageHistory(snapshot.docs.map(item => {
        const data = item.data()
        return { id: item.id, text: String(data.text || ''), senderRole: String(data.senderRole || 'admin'), createdAt: Number(data.createdAt || 0) }
      }))
    }, e => setError(e.message))
  }, [tab, messageMode, messageTargetUid])
  useEffect(() => onSnapshot(collection(db, 'adminConversations'), snapshot => {
    const items = snapshot.docs.map(item => ({ id: item.id, ...item.data() })) as typeof conversations
    items.sort((a, b) => (b.lastMessageAt || 0) - (a.lastMessageAt || 0))
    setConversations(items)
    if (!selectedConversationId && items.find(item => item.status === 'open')) setSelectedConversationId(items.find(item => item.status === 'open')!.id)
  }, e => setError(e.message)), [selectedConversationId])
  useEffect(() => {
    if (!selectedConversationId) { setConversationMessages([]); return }
    return onSnapshot(query(collection(db, 'adminConversations', selectedConversationId, 'messages'), orderBy('createdAt', 'asc'), limit(150)), snapshot => {
      setConversationMessages(snapshot.docs.map(item => ({ id: item.id, ...item.data() })) as typeof conversationMessages)
    }, e => setError(e.message))
  }, [selectedConversationId])
  useEffect(() => {
    const element = adminChatScrollRef.current
    if (element) element.scrollTop = element.scrollHeight
  }, [conversationMessages])
  async function replyToConversation(event: FormEvent) {
    event.preventDefault()
    const text = chatDraft.trim()
    const conversation = conversations.find(item => item.id === selectedConversationId)
    if (!text || !conversation || conversation.status !== 'open' || chatSending) return
    setChatSending(true); setError('')
    try {
      const now = Date.now()
      const message = await addDoc(collection(db, 'adminConversations', conversation.id, 'messages'), { text, senderUid: user.uid, senderRole: 'admin', createdAt: now })
      await updateDoc(doc(db, 'adminConversations', conversation.id), { lastMessage: text.slice(0, 1000), lastSenderRole: 'admin', lastMessageAt: now, updatedAt: now })
      void notifyParkMateRelay('ADMIN_CONVERSATION_MESSAGE', message.path)
      setChatDraft('')
    } catch (e) { setError(e instanceof Error ? e.message : 'Could not send the support reply.') }
    finally { setChatSending(false) }
  }
  async function sendAdminMessage(event: FormEvent) {
    event.preventDefault()
    const title = messageTitle.trim()
    const body = messageBody.trim()
    if (!title || !body || messageSending || (messageMode === 'individual' && !messageTargetUid)) return
    setMessageSending(true); setError(''); setNotice('')
    try {
      const now = Date.now()
      if (messageMode === 'all') {
        const broadcast = await addDoc(collection(db, 'adminBroadcasts'), { title, body, senderLabel: 'ParkMate Team', senderUid: user.uid, createdAt: now })
        void notifyParkMateRelay('ADMIN_BROADCAST', broadcast.path)
        setNotice('Broadcast published. It will appear in every active user inbox; push delivery is best-effort.')
      } else {
        const conversationId = `direct_${messageTargetUid}`
        const conversationRef = doc(db, 'adminConversations', conversationId)
        const existing = await getDoc(conversationRef)
        const messageRef = doc(collection(db, 'adminConversations', conversationId, 'messages'))
        const profile = users.find(item => item.uid === messageTargetUid)
        const registration = profile?.displayName || profile?.email || 'ParkMate user'
        const chatText = `${title}\n\n${body}`.slice(0, 1000)
        const batch = writeBatch(db)
        if (existing.exists()) {
          batch.update(conversationRef, { status: 'open', lastMessage: chatText, lastSenderRole: 'admin', lastMessageAt: now, updatedAt: now })
        } else {
          batch.set(conversationRef, { uid: messageTargetUid, token: '', registration, reportId: 'direct-message', status: 'open', createdAt: now, updatedAt: now, lastMessageAt: now, lastMessage: chatText, lastSenderRole: 'admin' })
        }
        batch.set(messageRef, { text: chatText, senderUid: user.uid, senderRole: 'admin', createdAt: now })
        await batch.commit()
        void notifyParkMateRelay('ADMIN_CONVERSATION_MESSAGE', messageRef.path)
        setSelectedConversationId(conversationId)
        setNotice('Private message sent. Its permanent chat history is now available below and in Support chats.')
      }
      setMessageTitle(''); setMessageBody('')
    } catch (e) { setError(e instanceof Error ? e.message : 'Could not send the message. Check the Firestore rules deployment.') }
    finally { setMessageSending(false) }
  }
  async function run(id: string, task: () => Promise<unknown>, success: string) {
    setBusyId(id); setError(''); setNotice('')
    try { await task(); setNotice(success) } catch (e) { setError(e instanceof Error ? e.message : 'Action failed.') } finally { setBusyId('') }
  }
  async function approve(request: PremiumRequest) {
    const selected = window.prompt('Plan to activate: basic, plus or pro', request.plan)
    if (!selected || !['basic', 'plus', 'pro'].includes(selected)) return
    await run(request.id, () => reviewPremiumRequest(request, true, selected as PremiumPlan), 'Payment approved and 30-day subscription activated.')
  }
  const pending = requests.filter(r => r.status === 'pending')
  const users = profiles
  const visibleReports = reports.filter(r => filter === 'all' || (filter === 'pending' ? !r.status : filter === 'reviewed' ? r.status === 'reviewed' || r.status === 'resolved' : r.status === filter))
  return <section className="admin-inline">
    <div className="admin-inline-heading"><div><p className="admin-eyebrow">PARKMATE QR · PRIVATE ADMIN</p><h2>Admin control centre</h2><p>Signed in as {user.email}</p></div><button className="admin-link-button" onClick={onClose}>Close admin</button></div>
    <nav className="premium-admin-tabs"><button className={tab === 'new' ? 'active' : ''} onClick={() => setTab('new')}>New in Admin</button><button className={tab === 'chats' ? 'active' : ''} onClick={() => setTab('chats')}>Support chats ({conversations.filter(item => item.status === 'open').length})</button><button className={tab === 'messages' ? 'active' : ''} onClick={() => setTab('messages')}>Broadcast & messages</button><button className={tab === 'payments' ? 'active' : ''} onClick={() => setTab('payments')}>Payments ({pending.length})</button><button className={tab === 'users' ? 'active' : ''} onClick={() => setTab('users')}>Users & plans</button><button className={tab === 'settings' ? 'active' : ''} onClick={() => setTab('settings')}>UPI settings</button><button className={tab === 'reports' ? 'active' : ''} onClick={() => setTab('reports')}>Abuse reports</button><button className={tab === 'beta-feedback' ? 'active' : ''} onClick={() => setTab('beta-feedback')}>Beta feedback</button><button className={tab === 'updates' ? 'active' : ''} onClick={() => setTab('updates')}>App updates</button><button className={tab === 'features' ? 'active' : ''} onClick={() => setTab('features')}>Premium features</button></nav>
    {error && <p className="admin-error">{error}</p>}{notice && <p className="success">{notice}</p>}
    {tab === 'new' && <section className="admin-reports"><p className="admin-eyebrow">LATEST ADMIN TOOLS</p><h2>New in Admin</h2><p className="muted">Internal tools and operational updates for verified administrators.</p><article className="admin-report-card"><h3>Live support inbox</h3><p>View owner support conversations as they arrive, read message history and reply from one place. Open conversations update live.</p></article><article className="admin-report-card"><h3>Dedicated Admin navigation</h3><p>Verified administrators now have a separate Admin entry in the main navigation, independent of Settings.</p></article><article className="admin-report-card"><h3>Real-time activity notifications</h3><p>Push routing is available for public QR visitor messages, parking reports, urgent alerts, beta feedback and payment requests. Delivery depends on active device registration and the published notification relay.</p></article><article className="admin-report-card"><h3>Support reply notifications</h3><p>Support conversation replies can notify the other participant when their device has an active push token.</p></article></section>}\n    {tab === 'chats' && <section className="admin-reports"><div className="admin-report-heading"><div><p className="admin-eyebrow">LIVE SUPPORT INBOX</p><h2>Admin conversations</h2></div><span>{conversations.filter(item => item.status === 'open').length} open</span></div>{conversations.length === 0 ? <div className="admin-empty"><h3>No support conversations yet</h3><p>QR owner support conversations will appear here as soon as they are created.</p></div> : <div className="parkmate-chat-layout"><div className="parkmate-chat-list">{conversations.map(item => <button type="button" key={item.id} className={selectedConversationId === item.id ? 'parkmate-chat-thread active' : 'parkmate-chat-thread'} onClick={() => setSelectedConversationId(item.id)}><b>{item.registration || 'ParkMate support'}</b><span>{item.lastMessage || 'No messages yet'}</span><small>{item.status || 'open'} · {item.lastMessageAt ? new Date(item.lastMessageAt).toLocaleString() : 'Recently'}</small></button>)}</div><div className="parkmate-chat-conversation">{selectedConversationId ? <><div className="parkmate-chat-title"><b>{conversations.find(item => item.id === selectedConversationId)?.registration || 'Support conversation'}</b><small>QR owner support · {conversations.find(item => item.id === selectedConversationId)?.status || 'open'}</small></div><div className="parkmate-chat-messages" ref={adminChatScrollRef}>{conversationMessages.map(message => <div key={message.id} className={message.senderRole === 'admin' ? 'parkmate-chat-bubble mine' : 'parkmate-chat-bubble'}><small>{message.senderRole === 'admin' ? 'Admin' : 'QR owner'}</small><p>{message.text}</p></div>)}</div>{conversations.find(item => item.id === selectedConversationId)?.status === 'open' ? <form onSubmit={replyToConversation} className="parkmate-chat-reply"><input value={chatDraft} onChange={event => setChatDraft(event.target.value)} maxLength={1000} placeholder="Reply to QR owner…"/><button disabled={chatSending || !chatDraft.trim()}>{chatSending ? 'Sending…' : 'Send reply'}</button></form> : <p className="muted">This support conversation is closed.</p>}</> : <p className="muted">Select a conversation to read and reply.</p>}</div></div>}</section>}

    {tab === 'messages' && <section className="admin-reports"><p className="admin-eyebrow">PRIVATE USER COMMUNICATION</p><h2>Broadcast & direct messages</h2><p className="muted">Send an announcement to all active users or a private message to one account. Recipients see “ParkMate Team”; administrator identity remains restricted to internal audit data.</p><form onSubmit={sendAdminMessage} className="premium-submit-grid"><label>Audience<select value={messageMode} onChange={e => setMessageMode(e.target.value as 'all' | 'individual')}><option value="all">All active users</option><option value="individual">One user only</option></select></label>{messageMode === 'individual' && <label>Recipient<select value={messageTargetUid} onChange={e => setMessageTargetUid(e.target.value)}><option value="">Select a user</option>{users.filter(profile => profile.uid !== user.uid).map(profile => <option key={profile.uid} value={profile.uid}>{profile.email || profile.displayName || profile.uid}</option>)}</select></label>}<label>Message title<input value={messageTitle} onChange={e => setMessageTitle(e.target.value)} maxLength={90} placeholder="ParkMate announcement"/></label><label>Message<textarea value={messageBody} onChange={e => setMessageBody(e.target.value)} maxLength={1000} rows={4} placeholder="Write your message…"/></label><button type="submit" disabled={messageSending || !messageTitle.trim() || !messageBody.trim() || (messageMode === 'individual' && !messageTargetUid)}>{messageSending ? 'Sending…' : messageMode === 'all' ? 'Send to all users' : 'Send private message'}</button></form>{messageMode === 'individual' && messageTargetUid && <section className="admin-report-card"><div className="admin-report-heading"><div><p className="admin-eyebrow">PRIVATE MESSAGE RECEIPTS</p><h3>Selected user's message status</h3><p className="muted">Read status updates live when the recipient opens a message.</p></div><span>{directMessageHistory.length} recent</span></div>{directMessageHistory.length === 0 ? <p className="muted">No private chat history yet. Messages you send will remain here.</p> : directMessageHistory.map(item => <article className="admin-report-card" key={item.id}><div className="admin-report-top"><b>{item.senderRole === 'admin' ? 'ParkMate Team' : 'User reply'}</b><small>{item.createdAt ? new Date(item.createdAt).toLocaleString() : 'Recently'}</small></div><p>{item.text}</p><button type="button" className="admin-link-button" onClick={() => { setSelectedConversationId(`direct_${messageTargetUid}`); setTab('chats') }}>Open this chat ↗</button></article>)}</section>}<section className="admin-report-card"><div className="admin-report-heading"><div><p className="admin-eyebrow">ANNOUNCEMENT ANALYTICS</p><h3>Broadcast read status</h3><p className="muted">Read counts update live as recipients open announcements.</p></div><span>{broadcasts.length} recent</span></div>{broadcasts.length === 0 ? <p className="muted">No broadcasts published yet.</p> : broadcasts.map(item => <article className="admin-report-card" key={item.id}><div className="admin-report-top"><b>{item.title}</b><span>{broadcastReadCounts[item.id] || 0} read</span></div><p>{item.body}</p><small>{item.createdAt ? new Date(item.createdAt).toLocaleString() : 'Recently'}</small></article>)}</section></section>}
    {tab === 'payments' && <section className="admin-reports"><div className="admin-report-heading"><div><p className="admin-eyebrow">PAYMENT VERIFICATION</p><h2>Pending UPI payments</h2></div><span>{pending.length} pending</span></div>
      {pending.length === 0 ? <div className="admin-empty"><h3>No pending payments</h3><p>New user payment requests will appear here.</p></div> : pending.map(r => <article className="admin-report-card" key={r.id}><div className="admin-report-top"><span className="admin-status pending">pending</span><time>{new Date(r.createdAt).toLocaleString()}</time></div><h3>{PREMIUM_PLANS[r.plan].name} · ₹{r.amount} / 30 days</h3><p>{r.email}</p><p>UID: <code>{r.uid}</code></p><p>UPI reference / UTR: <b>{r.utr}</b></p>{r.note && <p>Note: {r.note}</p>}<div className="admin-report-actions"><button disabled={busyId === r.id} onClick={() => approve(r)}>Approve & activate</button><button className="admin-dismiss" disabled={busyId === r.id} onClick={() => run(r.id, () => reviewPremiumRequest(r, false), 'Payment request rejected.')}>Reject</button></div></article>)}</section>}
    {tab === 'users' && <section className="admin-reports"><p className="admin-eyebrow">SUBSCRIBER CONTROL</p><h2>Registered users & access</h2><p className="muted">Control app access separately from paid-plan activation. Disabling an account blocks protected app data access and signs the user out.</p>{users.length === 0 ? <div className="admin-empty"><h3>No subscriber records yet</h3><p>Registered accounts appear here after signing in to ParkMate.</p></div> : users.map(profile => <UserSubscriptionRow key={profile.uid} profile={profile} adminUid={user.uid} busyId={busyId} onRun={run}/>)}</section>}
    {tab === 'settings' && <section className="admin-reports"><p className="admin-eyebrow">PAYMENT DESTINATION</p><h2>UPI configuration</h2><p className="muted">These details are shown to every user in the Premium section.</p><div className="premium-submit-grid"><label>UPI ID<input value={upiId} onChange={e => setUpiId(e.target.value)} placeholder="yourname@upi"/></label><label>Payee name<input value={payeeName} onChange={e => setPayeeName(e.target.value)} placeholder="ParkMate QR"/></label><label>Payment instructions<input value={instructions} onChange={e => setInstructions(e.target.value)} placeholder="Pay exact amount and submit UTR"/></label></div><button disabled={busyId === 'settings'} onClick={() => run('settings', () => savePaymentConfig({ upiId: upiId.trim(), payeeName: payeeName.trim(), instructions: instructions.trim() }), 'UPI payment settings saved.')}>Save UPI settings</button></section>}
    {tab === 'reports' && <section className="admin-reports"><div className="admin-report-heading"><div><p className="admin-eyebrow">TRUST & SAFETY</p><h2>Abuse reports</h2></div><select value={filter} onChange={e => setFilter(e.target.value as typeof filter)}><option value="all">All reports</option><option value="pending">Pending</option><option value="reviewed">Resolved / reviewed</option><option value="dismissed">Dismissed</option></select></div><section className="admin-stats"><article><small>LOADED</small><strong>{reports.length}</strong></article><article><small>PENDING</small><strong>{reports.filter(r => !r.status).length}</strong></article><article><small>RESOLVED</small><strong>{reports.filter(r => r.status === 'reviewed' || r.status === 'resolved').length}</strong></article><article><small>DISMISSED</small><strong>{reports.filter(r => r.status === 'dismissed').length}</strong></article></section>{visibleReports.map(r => <article className="admin-report-card" key={r.id}><div className="admin-report-top"><span className={'admin-status ' + (r.status || 'pending')}>{r.status === 'reviewed' ? 'resolved' : r.status || 'pending'}</span><time>{new Date(r.createdAt).toLocaleString()}</time></div><h3>{r.reason}</h3><p>{r.details || 'No additional details provided.'}</p><div className="admin-report-meta"><span>QR token: <code>{r.token}</code></span><span>Reporter: <b>{r.reporterName?.trim() || (r.reporterUid ? 'Name not provided' : 'Anonymous visitor')}</b></span>{r.reporterEmail && <span>Email: <b>{r.reporterEmail}</b></span>}{r.reporterUid && <span>UID: <code>{r.reporterUid}</code></span>}<a href={'/v/' + r.token} target="_blank" rel="noreferrer">Open QR page ↗</a></div>{r.owner && <div className="admin-report-meta"><span>Owner: <b>{r.owner.displayName}</b></span><span>Email: <b>{r.owner.email}</b></span><span>UID: <code>{r.owner.uid}</code></span><span>Vehicle: <b>{r.owner.registration}</b>{r.owner.makeModel ? ' · ' + r.owner.makeModel : ''}</span><span>QR name: <b>{r.owner.vehicleDisplayName || r.owner.makeModel || r.owner.registration}</b></span></div>}{r.ownerLookupError && <p className="admin-error">Owner lookup: {r.ownerLookupError}</p>}<div className="admin-report-actions">{!r.status && <button disabled={busyId === 'alert-' + r.id || !r.owner} title={r.owner ? 'Send an administrator alert to this QR owner.' : (r.ownerLookupError || 'Owner details are still being resolved.')} onClick={() => { setBusyId('alert-' + r.id); setError(''); setNotice(''); void sendQROwnerAdminAlert(r).then(result => setNotice(result.emailStatus === 'sent' ? 'In-app alert and email sent to QR owner.' : result.emailStatus === 'pending' ? 'Owner alert queued. App push and email will be processed by the free notification worker.' : result.emailStatus === 'not_configured' ? 'In-app alert queued. Email provider is not configured yet.' : result.emailStatus === 'no_owner_email' ? 'In-app alert queued. Owner account has no email address.' : 'In-app alert queued, but email delivery failed.')).catch(e => setError(e instanceof Error ? e.message : 'Could not send owner alert.')).finally(() => setBusyId('')) }}>{busyId === 'alert-' + r.id ? 'Sending alert…' : r.owner ? 'Send alert to QR owner' : 'Owner details unavailable'}</button>}{r.status !== 'resolved' && r.status !== 'reviewed' && <button disabled={busyId === r.id} onClick={() => run(r.id, () => updateAbuseReportStatus(r.id, 'resolved'), 'Report marked resolved.')}>Mark as resolved</button>}{r.status !== 'dismissed' && r.status !== 'resolved' && r.status !== 'reviewed' && <button className="admin-dismiss" disabled={busyId === r.id} onClick={() => run(r.id, () => updateAbuseReportStatus(r.id, 'dismissed'), 'Report dismissed.')}>Dismiss</button>}{r.status === 'dismissed' && <span className="admin-reviewed-note">Dismissed · you can still mark this resolved.</span>}</div><div className="admin-report-actions"><button className="admin-dismiss" disabled={busyId === 'delete-' + r.id} onClick={() => { if (window.confirm('Delete this report permanently?')) void run('delete-' + r.id, () => deleteAbuseReport(r.id), 'Report deleted.') }}>{busyId === 'delete-' + r.id ? 'Deleting…' : 'Delete report'}</button></div></article>)}</section>}
    {tab === 'features' && <section className="admin-reports"><p className="admin-eyebrow">REMOTE FEATURE ROLLOUT</p><h2>Premium feature controls</h2><p className="muted">These switches control global availability only. A feature still requires an active subscription with an eligible plan; this panel cannot grant premium access to an individual account.</p>{PREMIUM_FEATURES.map(feature => <article className="admin-report-card" key={feature.key}><div className="admin-report-top"><div><b>{feature.name}</b><p className="muted">{feature.description}</p><small>{feature.phase}</small></div><span className={'admin-status ' + (featureFlags[feature.key] ? 'reviewed' : 'dismissed')}>{featureFlags[feature.key] ? 'enabled' : 'disabled'}</span></div><button disabled={busyId === 'feature-' + feature.key} onClick={() => { const next = { ...featureFlags, [feature.key]: !featureFlags[feature.key] }; setFeatureFlags(next); void run('feature-' + feature.key, () => saveFeatureFlags(next), feature.name + ' rollout setting saved.') }}>{busyId === 'feature-' + feature.key ? 'Saving…' : featureFlags[feature.key] ? 'Disable feature rollout' : 'Enable feature rollout'}</button></article>)}</section>}
    {tab === 'beta-feedback' && <BetaFeedbackInbox />}
    {tab === 'updates' && <section className="admin-reports"><p className="admin-eyebrow">USER COMMUNICATION</p><h2>Publish an app update</h2><p className="muted">This announcement will appear in the Notifications area for every signed-in user.</p><div className="premium-submit-grid"><label>Update title<input value={updateTitle} onChange={e => setUpdateTitle(e.target.value)} maxLength={90} placeholder="New feature available"/></label><label>Message<textarea value={updateBody} onChange={e => setUpdateBody(e.target.value)} maxLength={500} rows={3} placeholder="Describe what's new or changed."/></label></div><button disabled={busyId === 'app-update' || !updateTitle.trim() || !updateBody.trim()} onClick={() => run('app-update', async () => { await addDoc(collection(db, 'appUpdates'), { title: updateTitle.trim(), body: updateBody.trim(), createdAt: Date.now() }); setUpdateTitle(''); setUpdateBody('') }, 'App update published to all users.')}>Publish update</button></section>}
  </section>
}
function UserSubscriptionRow({ profile, adminUid, busyId, onRun }: { profile: UserProfile; adminUid: string; busyId: string; onRun: (id: string, task: () => Promise<unknown>, success: string) => Promise<void> }) {
  const [plan, setPlan] = useState<PremiumPlan>('basic')
  const [active, setActive] = useState(true)
  const [subscription, setSubscription] = useState<{plan?: string; active?: boolean; expiresAt?: number} | null>(null)
  const [accountEnabled, setAccountEnabled] = useState(true)
  useEffect(() => onSnapshot(doc(db, 'subscriptions', profile.uid), snap => setSubscription(snap.exists() ? snap.data() as {plan?: string; active?: boolean; expiresAt?: number} : null)), [profile.uid])
  useEffect(() => onSnapshot(doc(db, 'accountAccess', profile.uid), snap => setAccountEnabled(!snap.exists() || snap.data().enabled !== false)), [profile.uid])
  const [overrides, setOverrides] = useState<UserFeatureOverrides>({})
  useEffect(() => subscribeUserFeatureOverrides(profile.uid, setOverrides, () => {}), [profile.uid])
  const currentlyActive = !!subscription?.active && (subscription.expiresAt ?? 0) > Date.now()
  const isSelf = profile.uid === adminUid
  return <article className="admin-report-card">
    <div className="admin-report-top"><b>{profile.email || 'No email'}</b><span className={'admin-status ' + (accountEnabled ? 'reviewed' : 'dismissed')}>{accountEnabled ? 'account enabled' : 'account disabled'}</span></div>
    <p>UID: <code>{profile.uid}</code></p>
    <p>Premium: <span className={'admin-status ' + (currentlyActive ? 'reviewed' : 'dismissed')}>{currentlyActive ? 'active' : 'inactive'}</span> · {subscription?.plan || 'free'} {subscription?.expiresAt ? '· expires ' + new Date(subscription.expiresAt).toLocaleDateString() : ''}</p>
    <div className="admin-report-actions">
      <button className={accountEnabled ? 'admin-dismiss' : ''} disabled={isSelf || busyId === 'account-' + profile.uid} title={isSelf ? 'You cannot disable the currently signed-in administrator account.' : ''} onClick={() => { const next = !accountEnabled; if (window.confirm(next ? 'Enable this user account?' : 'Disable this user account? The user will be signed out and blocked from protected app data.')) void onRun('account-' + profile.uid, () => setUserAccountAccess(profile.uid, next, adminUid), next ? 'User account access enabled.' : 'User account access disabled.') }}>{busyId === 'account-' + profile.uid ? 'Saving…' : accountEnabled ? 'Disable user access' : 'Enable user access'}</button>
    </div>
    <div className="premium-submit-grid"><label>Premium plan<select value={plan} onChange={e => setPlan(e.target.value as PremiumPlan)}><option value="basic">Basic · ₹10</option><option value="plus">Plus · ₹20</option><option value="pro">Pro · ₹30</option></select></label><label>Premium access<select value={active ? 'active' : 'inactive'} onChange={e => setActive(e.target.value === 'active')}><option value="active">Active</option><option value="inactive">Deactivate</option></select></label></div>
    <button disabled={busyId === profile.uid} onClick={() => onRun(profile.uid, () => setUserPremium(profile.uid, plan, active), active ? 'Subscription activated for 30 days.' : 'Premium deactivated.')}>{busyId === profile.uid ? 'Saving…' : active ? 'Activate / extend 30 days' : 'Deactivate premium'}</button>
    <details className="admin-feature-overrides"><summary>Individual feature overrides</summary>
      <p className="muted">Grant or deny a specific feature for this account. Global feature disable always wins; a grant is limited to the selected account.</p>
      <div className="premium-submit-grid">{PREMIUM_FEATURES.map(feature => <label key={feature.key}>{feature.name}
        <select value={overrides[feature.key] === true ? 'grant' : overrides[feature.key] === false ? 'deny' : 'inherit'} onChange={e => setOverrides(old => { const next = { ...old }; if (e.target.value === 'inherit') delete next[feature.key]; else next[feature.key] = e.target.value === 'grant'; return next })}>
          <option value="inherit">Use plan default</option><option value="grant">Grant access</option><option value="deny">Deny access</option>
        </select>
      </label>)}</div>
      <button disabled={busyId === 'override-' + profile.uid} onClick={() => onRun('override-' + profile.uid, () => saveUserFeatureOverrides(profile.uid, overrides), 'Individual feature restrictions saved.')}>{busyId === 'override-' + profile.uid ? 'Saving…' : 'Save individual restrictions'}</button>
    </details>
  </article>
}
