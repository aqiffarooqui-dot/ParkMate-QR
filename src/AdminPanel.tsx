import { useEffect, useState } from 'react'
import type { User } from 'firebase/auth'
import { addDoc, collection, doc, onSnapshot } from 'firebase/firestore'
import { db } from './firebase'
import { resolveAbuseReportOwners, subscribeAbuseReports, updateAbuseReportStatus, type AbuseReport } from './vehicleService'
import { DEFAULT_FEATURE_FLAGS, PREMIUM_FEATURES, PREMIUM_PLANS, reviewPremiumRequest, saveFeatureFlags, savePaymentConfig, setUserPremium, subscribeAllPremiumRequests, subscribeAllUserProfiles, subscribeFeatureFlags, subscribePaymentConfig, type FeatureFlags, type PremiumPlan, type PremiumRequest, type UserProfile } from './premiumService'
import { saveUserFeatureOverrides, subscribeUserFeatureOverrides, type UserFeatureOverrides } from './premiumAccess'

export default function AdminPanel({ user, onClose }: { user: User; onClose: () => void }) {
  const [reports, setReports] = useState<AbuseReport[]>([])
  const [requests, setRequests] = useState<PremiumRequest[]>([])
  const [profiles, setProfiles] = useState<UserProfile[]>([])
  const [upiId, setUpiId] = useState('')
  const [payeeName, setPayeeName] = useState('')
  const [instructions, setInstructions] = useState('')
  const [filter, setFilter] = useState<'all' | 'pending' | 'reviewed' | 'dismissed'>('all')
  const [tab, setTab] = useState<'payments' | 'users' | 'settings' | 'reports' | 'updates' | 'features'>('payments')
  const [busyId, setBusyId] = useState('')
  const [error, setError] = useState('')
  const [notice, setNotice] = useState('')
  const [updateTitle, setUpdateTitle] = useState('')
  const [updateBody, setUpdateBody] = useState('')
  const [featureFlags, setFeatureFlags] = useState<FeatureFlags>(DEFAULT_FEATURE_FLAGS)
  useEffect(() => subscribeAbuseReports(items => { void resolveAbuseReportOwners(items).then(setReports) }, e => setError(e.message)), [])
  useEffect(() => subscribeAllPremiumRequests(setRequests, e => setError(e.message)), [])
  useEffect(() => subscribeAllUserProfiles(setProfiles, e => setError(e.message)), [])
  useEffect(() => subscribePaymentConfig(value => { setUpiId(value.upiId || ''); setPayeeName(value.payeeName || ''); setInstructions(value.instructions || '') }, e => setError(e.message)), [])
  useEffect(() => subscribeFeatureFlags(setFeatureFlags, e => setError(e.message)), [])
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
  const visibleReports = reports.filter(r => filter === 'all' || (filter === 'pending' ? !r.status : r.status === filter))
  return <section className="admin-inline">
    <div className="admin-inline-heading"><div><p className="admin-eyebrow">PARKMATE QR · PRIVATE ADMIN</p><h2>Admin control centre</h2><p>Signed in as {user.email}</p></div><button className="admin-link-button" onClick={onClose}>Close admin</button></div>
    <nav className="premium-admin-tabs"><button className={tab === 'payments' ? 'active' : ''} onClick={() => setTab('payments')}>Payments ({pending.length})</button><button className={tab === 'users' ? 'active' : ''} onClick={() => setTab('users')}>Users & plans</button><button className={tab === 'settings' ? 'active' : ''} onClick={() => setTab('settings')}>UPI settings</button><button className={tab === 'reports' ? 'active' : ''} onClick={() => setTab('reports')}>Abuse reports</button><button className={tab === 'updates' ? 'active' : ''} onClick={() => setTab('updates')}>App updates</button><button className={tab === 'features' ? 'active' : ''} onClick={() => setTab('features')}>Premium features</button></nav>
    {error && <p className="admin-error">{error}</p>}{notice && <p className="success">{notice}</p>}
    {tab === 'payments' && <section className="admin-reports"><div className="admin-report-heading"><div><p className="admin-eyebrow">PAYMENT VERIFICATION</p><h2>Pending UPI payments</h2></div><span>{pending.length} pending</span></div>
      {pending.length === 0 ? <div className="admin-empty"><h3>No pending payments</h3><p>New user payment requests will appear here.</p></div> : pending.map(r => <article className="admin-report-card" key={r.id}><div className="admin-report-top"><span className="admin-status pending">pending</span><time>{new Date(r.createdAt).toLocaleString()}</time></div><h3>{PREMIUM_PLANS[r.plan].name} · ₹{r.amount} / 30 days</h3><p>{r.email}</p><p>UID: <code>{r.uid}</code></p><p>UPI reference / UTR: <b>{r.utr}</b></p>{r.note && <p>Note: {r.note}</p>}<div className="admin-report-actions"><button disabled={busyId === r.id} onClick={() => approve(r)}>Approve & activate</button><button className="admin-dismiss" disabled={busyId === r.id} onClick={() => run(r.id, () => reviewPremiumRequest(r, false), 'Payment request rejected.')}>Reject</button></div></article>)}</section>}
    {tab === 'users' && <section className="admin-reports"><p className="admin-eyebrow">SUBSCRIBER CONTROL</p><h2>Users with payment activity</h2><p className="muted">Manage access individually. Deactivation immediately changes the subscription record.</p>{users.length === 0 ? <div className="admin-empty"><h3>No subscriber records yet</h3><p>Users appear after submitting a payment request.</p></div> : users.map(profile => <UserSubscriptionRow key={profile.uid} profile={profile} busyId={busyId} onRun={run}/>)}</section>}
    {tab === 'settings' && <section className="admin-reports"><p className="admin-eyebrow">PAYMENT DESTINATION</p><h2>UPI configuration</h2><p className="muted">These details are shown to every user in the Premium section.</p><div className="premium-submit-grid"><label>UPI ID<input value={upiId} onChange={e => setUpiId(e.target.value)} placeholder="yourname@upi"/></label><label>Payee name<input value={payeeName} onChange={e => setPayeeName(e.target.value)} placeholder="ParkMate QR"/></label><label>Payment instructions<input value={instructions} onChange={e => setInstructions(e.target.value)} placeholder="Pay exact amount and submit UTR"/></label></div><button disabled={busyId === 'settings'} onClick={() => run('settings', () => savePaymentConfig({ upiId: upiId.trim(), payeeName: payeeName.trim(), instructions: instructions.trim() }), 'UPI payment settings saved.')}>Save UPI settings</button></section>}
    {tab === 'reports' && <section className="admin-reports"><div className="admin-report-heading"><div><p className="admin-eyebrow">TRUST & SAFETY</p><h2>Abuse reports</h2></div><select value={filter} onChange={e => setFilter(e.target.value as typeof filter)}><option value="all">All reports</option><option value="pending">Pending</option><option value="reviewed">Reviewed</option><option value="dismissed">Dismissed</option></select></div><section className="admin-stats"><article><small>LOADED</small><strong>{reports.length}</strong></article><article><small>PENDING</small><strong>{reports.filter(r => !r.status).length}</strong></article><article><small>REVIEWED</small><strong>{reports.filter(r => r.status === 'reviewed').length}</strong></article><article><small>DISMISSED</small><strong>{reports.filter(r => r.status === 'dismissed').length}</strong></article></section>{visibleReports.map(r => <article className="admin-report-card" key={r.id}><div className="admin-report-top"><span className={'admin-status ' + (r.status || 'pending')}>{r.status || 'pending'}</span><time>{new Date(r.createdAt).toLocaleString()}</time></div><h3>{r.reason}</h3><p>{r.details || 'No additional details provided.'}</p><div className="admin-report-meta"><span>QR token: <code>{r.token}</code></span><a href={'/v/' + r.token} target="_blank" rel="noreferrer">Open QR page ↗</a></div>{r.owner && <div className="admin-report-meta"><span>Owner: <b>{r.owner.displayName}</b></span><span>Email: <b>{r.owner.email}</b></span><span>UID: <code>{r.owner.uid}</code></span><span>Vehicle: <b>{r.owner.registration}</b>{r.owner.makeModel ? ' · ' + r.owner.makeModel : ''}</span></div>}{!r.status && <div className="admin-report-actions"><button disabled={busyId === r.id} onClick={() => run(r.id, () => updateAbuseReportStatus(r.id, 'reviewed'), 'Report marked reviewed.')}>Mark reviewed</button><button className="admin-dismiss" onClick={() => run(r.id, () => updateAbuseReportStatus(r.id, 'dismissed'), 'Report dismissed.')}>Dismiss</button></div>}</article>)}</section>}
    {tab === 'features' && <section className="admin-reports"><p className="admin-eyebrow">REMOTE FEATURE ROLLOUT</p><h2>Premium feature controls</h2><p className="muted">These switches control global availability only. A feature still requires an active subscription with an eligible plan; this panel cannot grant premium access to an individual account.</p>{PREMIUM_FEATURES.map(feature => <article className="admin-report-card" key={feature.key}><div className="admin-report-top"><div><b>{feature.name}</b><p className="muted">{feature.description}</p><small>{feature.phase}</small></div><span className={'admin-status ' + (featureFlags[feature.key] ? 'reviewed' : 'dismissed')}>{featureFlags[feature.key] ? 'enabled' : 'disabled'}</span></div><button disabled={busyId === 'feature-' + feature.key} onClick={() => { const next = { ...featureFlags, [feature.key]: !featureFlags[feature.key] }; setFeatureFlags(next); void run('feature-' + feature.key, () => saveFeatureFlags(next), feature.name + ' rollout setting saved.') }}>{busyId === 'feature-' + feature.key ? 'Saving…' : featureFlags[feature.key] ? 'Disable feature rollout' : 'Enable feature rollout'}</button></article>)}</section>}
    {tab === 'updates' && <section className="admin-reports"><p className="admin-eyebrow">USER COMMUNICATION</p><h2>Publish an app update</h2><p className="muted">This announcement will appear in the Notifications area for every signed-in user.</p><div className="premium-submit-grid"><label>Update title<input value={updateTitle} onChange={e => setUpdateTitle(e.target.value)} maxLength={90} placeholder="New feature available"/></label><label>Message<textarea value={updateBody} onChange={e => setUpdateBody(e.target.value)} maxLength={500} rows={3} placeholder="Describe what's new or changed."/></label></div><button disabled={busyId === 'app-update' || !updateTitle.trim() || !updateBody.trim()} onClick={() => run('app-update', async () => { await addDoc(collection(db, 'appUpdates'), { title: updateTitle.trim(), body: updateBody.trim(), createdAt: Date.now() }); setUpdateTitle(''); setUpdateBody('') }, 'App update published to all users.')}>Publish update</button></section>}
  </section>
}
function UserSubscriptionRow({ profile, busyId, onRun }: { profile: UserProfile; busyId: string; onRun: (id: string, task: () => Promise<unknown>, success: string) => Promise<void> }) {
  const [plan, setPlan] = useState<PremiumPlan>('basic')
  const [active, setActive] = useState(true)
  const [subscription, setSubscription] = useState<{plan?: string; active?: boolean; expiresAt?: number} | null>(null)
  useEffect(() => onSnapshot(doc(db, 'subscriptions', profile.uid), snap => setSubscription(snap.exists() ? snap.data() as {plan?: string; active?: boolean; expiresAt?: number} : null)), [profile.uid])
  const [overrides, setOverrides] = useState<UserFeatureOverrides>({})
  useEffect(() => subscribeUserFeatureOverrides(profile.uid, setOverrides, () => {}), [profile.uid])
  const currentlyActive = !!subscription?.active && (subscription.expiresAt ?? 0) > Date.now()
  return <article className="admin-report-card"><div className="admin-report-top"><b>{profile.email || 'No email'}</b><span className={'admin-status ' + (currentlyActive ? 'reviewed' : 'dismissed')}>{currentlyActive ? 'active' : 'inactive'}</span></div><p>UID: <code>{profile.uid}</code></p><p>Current: {subscription?.plan || 'free'} {subscription?.expiresAt ? '· expires ' + new Date(subscription.expiresAt).toLocaleDateString() : ''}</p><div className="premium-submit-grid"><label>Plan<select value={plan} onChange={e => setPlan(e.target.value as PremiumPlan)}><option value="basic">Basic · ₹10</option><option value="plus">Plus · ₹20</option><option value="pro">Pro · ₹30</option></select></label><label>Access<select value={active ? 'active' : 'inactive'} onChange={e => setActive(e.target.value === 'active')}><option value="active">Active</option><option value="inactive">Deactivate</option></select></label></div><button disabled={busyId === profile.uid} onClick={() => onRun(profile.uid, () => setUserPremium(profile.uid, plan, active), active ? 'Subscription activated for 30 days.' : 'Premium deactivated.')}>{busyId === profile.uid ? 'Saving…' : active ? 'Activate / extend 30 days' : 'Deactivate premium'}</button>
  <details className="admin-feature-overrides"><summary>Individual feature overrides</summary>
    <p className="muted">Grant or deny a specific feature for this account. Global feature disable always wins; a grant is limited to the selected account.</p>
    <div className="premium-submit-grid">{PREMIUM_FEATURES.map(feature => <label key={feature.key}>{feature.name}
      <select value={overrides[feature.key] === true ? 'grant' : overrides[feature.key] === false ? 'deny' : 'inherit'} onChange={e => setOverrides(old => { const next = { ...old }; if (e.target.value === 'inherit') delete next[feature.key]; else next[feature.key] = e.target.value === 'grant'; return next })}>
        <option value="inherit">Use plan default</option><option value="grant">Grant access</option><option value="deny">Deny access</option>
      </select>
    </label>)}</div>
    <button disabled={busyId === 'override-' + profile.uid} onClick={() => onRun('override-' + profile.uid, () => saveUserFeatureOverrides(profile.uid, overrides), 'Individual feature restrictions saved.')}>{busyId === 'override-' + profile.uid ? 'Saving…' : 'Save individual restrictions'}</button>
  </details></article>
}
