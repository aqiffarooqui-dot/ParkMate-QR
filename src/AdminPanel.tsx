import { useEffect, useState } from 'react'
import type { User } from 'firebase/auth'
import { subscribeAbuseReports, updateAbuseReportStatus, type AbuseReport } from './vehicleService'

export default function AdminPanel({ user, onClose }: { user: User; onClose: () => void }) {
  const [reports, setReports] = useState<AbuseReport[]>([])
  const [filter, setFilter] = useState<'all' | 'pending' | 'reviewed' | 'dismissed'>('all')
  const [busyId, setBusyId] = useState('')
  const [error, setError] = useState('')

  useEffect(() => subscribeAbuseReports(setReports, e => setError(e.message)), [])

  async function setStatus(report: AbuseReport, status: 'reviewed' | 'dismissed') {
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
  const reviewedCount = reports.filter(report => report.status === 'reviewed').length
  const dismissedCount = reports.filter(report => report.status === 'dismissed').length
  const visibleReports = reports.filter(report => filter === 'all' || (filter === 'pending' ? !report.status : report.status === filter))

  return <section className="admin-inline">
    <div className="admin-inline-heading">
      <div><p className="admin-eyebrow">PARKMATE QR · PRIVATE ADMIN</p><h2>Abuse reports</h2><p>Signed in as {user.email}</p></div>
      <button className="admin-link-button" onClick={onClose}>Close admin</button>
    </div>
    {error && <p className="admin-error">{error}</p>}
    <section className="admin-stats">
      <article><small>LOADED REPORTS · MAX 100</small><strong>{reports.length}</strong></article>
      <article><small>PENDING</small><strong>{pendingCount}</strong></article>
      <article><small>REVIEWED</small><strong>{reviewedCount}</strong></article>
      <article><small>DISMISSED</small><strong>{dismissedCount}</strong></article>
    </section>
    <section className="admin-reports">
      <div className="admin-report-heading"><div><p className="admin-eyebrow">INBOX</p><h2>Recent submitted reports</h2></div><select value={filter} onChange={e => setFilter(e.target.value as typeof filter)}><option value="all">All reports</option><option value="pending">Pending</option><option value="reviewed">Reviewed</option><option value="dismissed">Dismissed</option></select></div>
      {visibleReports.length === 0 ? <div className="admin-empty"><span>✓</span><h3>No reports here</h3><p>{filter === 'all' ? 'New abuse reports will appear here when visitors submit them.' : 'There are no reports in this status.'}</p></div> : visibleReports.map(report => <article className="admin-report-card" key={report.id}>
        <div className="admin-report-top"><span className={`admin-status ${report.status ?? 'pending'}`}>{report.status ?? 'pending'}</span><time>{new Date(report.createdAt).toLocaleString()}</time></div>
        <h3>{report.reason}</h3>
        <p className="admin-report-details">{report.details || 'No additional details provided.'}</p>
        <div className="admin-report-meta"><span>QR token: <code>{report.token}</code></span><a href={`/v/${report.token}`} target="_blank" rel="noreferrer">Open QR page ↗</a></div>
        {!report.status && <div className="admin-report-actions"><button disabled={busyId === report.id} onClick={() => setStatus(report, 'reviewed')}>{busyId === report.id ? 'Saving…' : 'Mark reviewed'}</button><button className="admin-dismiss" disabled={busyId === report.id} onClick={() => setStatus(report, 'dismissed')}>Dismiss</button></div>}
        {report.status && <p className="admin-reviewed-note">Updated {report.reviewedAt ? new Date(report.reviewedAt).toLocaleString() : ''}</p>}
      </article>)}
    </section>
  </section>
}
