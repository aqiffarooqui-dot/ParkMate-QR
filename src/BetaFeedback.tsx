import { useEffect, useState, type FormEvent } from 'react'
import type { User } from 'firebase/auth'
import { submitBetaFeedback, subscribeBetaFeedback, updateBetaFeedback, type BetaFeedbackReport, type BetaFeedbackStatus } from './betaFeedbackService'

const categories: BetaFeedbackReport['category'][] = ['Bug', 'App crash', 'Login / account', 'AI feature', 'Notifications', 'QR / parking', 'Performance', 'Suggestion', 'Other']

export function BetaFeedbackForm({ user }: { user: User }) {
  const [category, setCategory] = useState<BetaFeedbackReport['category']>('Bug')
  const [title, setTitle] = useState('')
  const [details, setDetails] = useState('')
  const [busy, setBusy] = useState(false)
  const [notice, setNotice] = useState('')
  const [error, setError] = useState('')
  async function submit(event: FormEvent) {
    event.preventDefault()
    if (busy) return
    setBusy(true); setError(''); setNotice('')
    try {
      await submitBetaFeedback({ uid: user.uid, email: user.email || '', name: user.displayName || '', category, title, details })
      setTitle(''); setDetails('')
      setNotice('Report submitted. It is now visible in the ParkMate Admin Center.')
    } catch (reason) {
      setError(reason instanceof Error ? reason.message : 'Could not submit your report. Please try again.')
    } finally { setBusy(false) }
  }
  return <section className="settings-group beta-feedback-form">
    <p className="eyebrow">PARKMATE BETA PROGRAM</p><h3>Feedback & Bug Reports</h3>
    <p className="muted">Found a bug, crash or unexpected result? Send the details directly to the ParkMate team. Please do not include passwords, OTPs or payment credentials.</p>
    <form className="stack" onSubmit={submit}>
      <label>Report category<select value={category} onChange={e => setCategory(e.target.value as BetaFeedbackReport['category'])}>{categories.map(item => <option key={item}>{item}</option>)}</select></label>
      <label>Short title<input value={title} onChange={e => setTitle(e.target.value)} maxLength={100} placeholder="e.g. AI chat stops after model download" required /></label>
      <label>What happened?<textarea value={details} onChange={e => setDetails(e.target.value)} minLength={10} maxLength={2000} rows={4} placeholder="Steps to reproduce, what you expected, and what actually happened…" required /></label>
      <button disabled={busy || !title.trim() || details.trim().length < 10}>{busy ? 'Submitting…' : 'Submit beta report'}</button>
    </form>
    {error && <p className="error">{error}</p>}{notice && <p className="success">{notice}</p>}
    <small className="muted">Your signed-in account email and basic device/app diagnostics are attached automatically.</small>
  </section>
}

export function BetaFeedbackInbox() {
  const [items, setItems] = useState<BetaFeedbackReport[]>([])
  const [filter, setFilter] = useState<'all' | BetaFeedbackStatus>('all')
  const [busyId, setBusyId] = useState('')
  const [error, setError] = useState('')
  useEffect(() => subscribeBetaFeedback(setItems, e => setError(e.message)), [])
  const visible = items.filter(item => filter === 'all' || item.status === filter)
  const counts = { pending: items.filter(x => x.status === 'pending').length, in_progress: items.filter(x => x.status === 'in_progress').length, resolved: items.filter(x => x.status === 'resolved').length }
  async function setStatus(item: BetaFeedbackReport, status: BetaFeedbackStatus) {
    setBusyId(item.id); setError('')
    try { await updateBetaFeedback(item.id, status) }
    catch (reason) { setError(reason instanceof Error ? reason.message : 'Could not update report status.') }
    finally { setBusyId('') }
  }
  return <section className="admin-reports">
    <div className="admin-report-heading"><div><p className="admin-eyebrow">BETA QUALITY & SUPPORT</p><h2>Beta Feedback Inbox</h2><p className="muted">Bug reports and suggestions submitted by signed-in ParkMate users.</p></div><select value={filter} onChange={e => setFilter(e.target.value as typeof filter)}><option value="all">All reports</option><option value="pending">Pending</option><option value="in_progress">In progress</option><option value="resolved">Resolved</option></select></div>
    <section className="admin-stats"><article><small>TOTAL</small><strong>{items.length}</strong></article><article><small>PENDING</small><strong>{counts.pending}</strong></article><article><small>IN PROGRESS</small><strong>{counts.in_progress}</strong></article><article><small>RESOLVED</small><strong>{counts.resolved}</strong></article></section>
    {error && <p className="admin-error">{error}</p>}
    {visible.length === 0 ? <div className="admin-empty"><h3>No beta reports yet</h3><p>New bug reports and feedback will appear here automatically.</p></div> : visible.map(item => <article className="admin-report-card" key={item.id}>
      <div className="admin-report-top"><span className={'admin-status ' + (item.status === 'resolved' ? 'reviewed' : item.status === 'in_progress' ? 'pending' : 'dismissed')}>{item.status.replace('_', ' ')}</span><time>{new Date(item.createdAt).toLocaleString()}</time></div>
      <p className="admin-eyebrow">{item.category} · {item.appVersion}</p><h3>{item.title}</h3><p>{item.details}</p>
      <div className="admin-report-meta"><span>Reporter: <b>{item.reporterName || 'Name not set'}</b></span><span>Email: <b>{item.reporterEmail || 'Unavailable'}</b></span><span>UID: <code>{item.reporterUid}</code></span><span>Platform: {item.platform}</span><details><summary>Device diagnostics</summary><code>{item.deviceInfo}</code></details></div>
      {item.adminNotes && <p className="muted">Admin notes: {item.adminNotes}</p>}{item.emailStatus && <p className="muted">Email notification: {item.emailStatus === 'queued' ? 'Queued for email delivery' : item.emailStatus}</p>}
      <div className="admin-report-actions"><button disabled={busyId === item.id || item.status === 'in_progress'} onClick={() => void setStatus(item, 'in_progress')}>Mark in progress</button><button disabled={busyId === item.id || item.status === 'resolved'} onClick={() => void setStatus(item, 'resolved')}>Mark resolved</button><button className="admin-dismiss" disabled={busyId === item.id || item.status === 'pending'} onClick={() => void setStatus(item, 'pending')}>Reopen</button></div>
    </article>)}
  </section>
}
