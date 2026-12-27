import { useEffect, useState } from 'react'
import { onAuthStateChanged, signOut, type User } from 'firebase/auth'
import { doc, getDoc } from 'firebase/firestore'
import { auth, db } from './firebase'
import { resolveAbuseReportOwners, subscribeAbuseReports, updateAbuseReportStatus, sendQROwnerAdminAlert, deleteAbuseReport, type AbuseReport } from './vehicleService'

export default function AdminDashboard() {
  const [user, setUser] = useState<User | null>(null)
  const [authReady, setAuthReady] = useState(false)
  const [adminReady, setAdminReady] = useState(false)
  const [isAdmin, setIsAdmin] = useState(false)
  const [reports, setReports] = useState<AbuseReport[]>([])
  const [filter, setFilter] = useState<'all' | 'pending' | 'reviewed' | 'dismissed'>('all')
  const [busyId, setBusyId] = useState('')
  const [error, setError] = useState('')

  useEffect(() => onAuthStateChanged(auth, next => {
    setUser(next)
    setAuthReady(true)
  }), [])

  useEffect(() => {
    if (!user) {
      setIsAdmin(false)
      setAdminReady(true)
      return
    }
    setAdminReady(false)
    getDoc(doc(db, 'adminUsers', user.uid)).then(snapshot => {
      setIsAdmin(snapshot.exists() && snapshot.data().active === true)
    }).catch(e => {
      setError(e instanceof Error ? e.message : 'Could not verify admin access.')
      setIsAdmin(false)
    }).finally(() => setAdminReady(true))
  }, [user])

  useEffect(() => {
    if (!user || !isAdmin) {
      setReports([])
      return
    }
    return subscribeAbuseReports(items => { void resolveAbuseReportOwners(items).then(setReports) }, e => setError(e.message))
  }, [user, isAdmin])

  async function setStatus(report: AbuseReport, status: 'resolved' | 'dismissed') {
    setBusyId(report.id)
    setError('')
    try {
      await updateAbuseReportStatus(report.id, status)
    } catch (e) {
      setError(e instanceof Error ? e.message : 'Could not update this report.')
    } finally {
      setBusyId('')
    }
  }

  const pendingCount = reports.filter(report => !report.status).length
  const reviewedCount = reports.filter(report => report.status === 'reviewed' || report.status === 'resolved').length
  const dismissedCount = reports.filter(report => report.status === 'dismissed').length
  const visibleReports = reports.filter(report => filter === 'all' || (filter === 'pending' ? !report.status : filter === 'reviewed' ? report.status === 'reviewed' || report.status === 'resolved' : report.status === filter))

  if (!authReady || (user && !adminReady)) return <main className="admin-shell"><div className="admin-state">Checking secure admin access…</div></main>

  if (!user) return <main className="admin-shell"><section className="admin-state"><span className="admin-mark">P</span><p className="admin-eyebrow">PARKMATE QR · ADMIN</p><h1>Sign in required</h1><p>Sign in with your ParkMate account first, then return to this page.</p><a className="admin-primary" href="/">Go to sign in</a></section></main>

  if (!isAdmin) return <main className="admin-shell"><section className="admin-state admin-setup"><span className="admin-mark">P</span><p className="admin-eyebrow">ADMIN ACCESS SETUP</p><h1>Authorisation needed</h1><p>This account is not yet listed as an administrator. Copy your UID below and add an active admin record in Firebase Console.</p><code>{user.uid}</code><button className="admin-primary" onClick={() => navigator.clipboard?.writeText(user.uid)}>Copy user UID</button><ol><li>Open Firebase Console → Firestore Database.</li><li>Create collection <b>adminUsers</b>.</li><li>Use your UID as the document ID.</li><li>Add field <b>active</b> with Boolean value <b>true</b>.</li></ol><p className="admin-small">Only an authorised project owner should create this record. Client-side users cannot grant themselves admin access.</p><button className="admin-link-button" onClick={() => signOut(auth)}>Sign out</button><a className="admin-link-button" href="/">Back to ParkMate</a></section></main>

  return <main className="admin-shell">
    <header className="admin-topbar"><a href="/" className="admin-wordmark"><span className="admin-mark small">P</span> ParkMate <b>QR</b> <em>ADMIN</em></a><div><span>{user.email}</span><button onClick={() => signOut(auth)}>Sign out</button></div></header>
    <section className="admin-hero"><p className="admin-eyebrow">TRUST & SAFETY</p><h1>Abuse reports<span>.</span></h1><p>Review reports submitted from public vehicle QR pages and record the outcome.</p></section>
    {error && <p className="admin-error">{error}</p>}
    <section className="admin-stats">
      <article><small>TOTAL REPORTS</small><strong>{reports.length}</strong></article>
      <article><small>PENDING</small><strong>{pendingCount}</strong></article>
      <article><small>REVIEWED</small><strong>{reviewedCount}</strong></article>
      <article><small>DISMISSED</small><strong>{dismissedCount}</strong></article>
    </section>
    <section className="admin-reports">
      <div className="admin-report-heading"><div><p className="admin-eyebrow">INBOX</p><h2>Submitted reports</h2></div><select value={filter} onChange={e => setFilter(e.target.value as typeof filter)}><option value="all">All reports</option><option value="pending">Pending</option><option value="reviewed">Resolved / reviewed</option><option value="dismissed">Dismissed</option></select></div>
      {visibleReports.length === 0 ? <div className="admin-empty"><span>✓</span><h3>No reports here</h3><p>{filter === 'all' ? 'New abuse reports will appear here when visitors submit them.' : 'There are no reports in this status.'}</p></div> : visibleReports.map(report => <article className="admin-report-card" key={report.id}>
        <div className="admin-report-top"><span className={`admin-status ${report.status ?? 'pending'}`}>{report.status ?? 'pending'}</span><time>{new Date(report.createdAt).toLocaleString()}</time></div>
        <h3>{report.reason}</h3>
        <p className="admin-report-details">{report.details || 'No additional details provided.'}</p>
        <div className="admin-report-meta"><span>QR token: <code>{report.token}</code></span><span>Reporter: <b>{report.reporterName?.trim() || (report.reporterUid ? 'Name not provided' : 'Anonymous visitor')}</b></span>{report.reporterEmail && <span>Email: <b>{report.reporterEmail}</b></span>}{report.reporterUid && <span>UID: <code>{report.reporterUid}</code></span>}<a href={`/v/${report.token}`} target="_blank" rel="noreferrer">Open QR page ↗</a></div>{report.owner && <div className="admin-report-meta"><span>Owner: <b>{report.owner.displayName}</b></span><span>Email: <b>{report.owner.email}</b></span><span>UID: <code>{report.owner.uid}</code></span><span>Vehicle: <b>{report.owner.registration}</b>{report.owner.makeModel ? ' · ' + report.owner.makeModel : ''}</span><span>QR name: <b>{report.owner.vehicleDisplayName || report.owner.makeModel || report.owner.registration}</b></span></div>}{report.ownerLookupError && <p className="admin-error">Owner lookup: {report.ownerLookupError}</p>}
        <div className="admin-report-actions">{!report.status && <button disabled={!report.owner || busyId === 'alert-' + report.id} title={report.owner ? 'Send an administrator alert to this QR owner.' : (report.ownerLookupError || 'Owner details are still being resolved.')} onClick={() => { setBusyId('alert-' + report.id); setError(''); sendQROwnerAdminAlert(report).then(result => setError(result.emailStatus === 'sent' ? 'In-app alert and email sent to QR owner.' : result.emailStatus === 'pending' ? 'Owner alert queued. App push and email will be processed by the free notification worker.' : result.emailStatus === 'not_configured' ? 'In-app alert queued. Email provider is not configured yet.' : result.emailStatus === 'no_owner_email' ? 'In-app alert queued. Owner account has no email address.' : 'In-app alert queued, but email delivery failed.')).catch(e => setError(e instanceof Error ? e.message : 'Could not send owner alert.')).finally(() => setBusyId('')) }}>{busyId === 'alert-' + report.id ? 'Sending…' : 'Send alert to owner'}</button>}{report.status !== 'resolved' && report.status !== 'reviewed' && <button disabled={busyId === report.id} onClick={() => setStatus(report, 'resolved')}>Mark as resolved</button>}{report.status !== 'dismissed' && report.status !== 'resolved' && report.status !== 'reviewed' && <button className="admin-dismiss" disabled={busyId === report.id} onClick={() => setStatus(report, 'dismissed')}>Dismiss</button>}{report.status === 'dismissed' && <span className="admin-reviewed-note">Dismissed · can still be resolved.</span>}</div>
        <div className="admin-report-actions">{report.status && <span className="admin-reviewed-note">Updated {report.reviewedAt ? new Date(report.reviewedAt).toLocaleString() : ''}</span>}<button className="admin-dismiss" disabled={busyId === 'delete-' + report.id} onClick={() => { if (window.confirm('Delete this report permanently?')) { setBusyId('delete-' + report.id); setError(''); deleteAbuseReport(report.id).then(() => setReports(old => old.filter(item => item.id !== report.id))).catch(e => setError(e instanceof Error ? e.message : 'Could not delete report.')).finally(() => setBusyId('')) } }}>{busyId === 'delete-' + report.id ? 'Deleting…' : 'Delete report'}</button></div>
      </article>)}
    </section>
    <footer className="admin-footer">ParkMate QR · Private administration</footer>
  </main>
}
