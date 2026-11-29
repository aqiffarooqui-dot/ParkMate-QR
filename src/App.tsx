import { useEffect, useRef, useState, type FormEvent } from 'react'
import { onAuthStateChanged, createUserWithEmailAndPassword, signInWithEmailAndPassword, signOut, type User } from 'firebase/auth'
import { QRCodeCanvas } from 'qrcode.react'
import { auth, db } from './firebase'
import { doc, getDoc } from 'firebase/firestore'
import AdminPanel from './AdminPanel'
import { addVehicle, createVehicleQR, disableVehicleQR, editVehicle, regenerateVehicleQR, removeVehicle, saveParkingLocation, subscribeParkingHistory, subscribeReports, subscribeVehicles, updateVehicleContactSettings } from './vehicleService'
import type { ParkingLocation, ParkingReport, Vehicle, VehicleInput } from './types'

const ADMIN_UID = 'TNgeP3B7iJf3NevBAGVBXyy8igg1'

const empty: VehicleInput = { registration: '', type: 'Car', makeModel: '', color: '', displayName: '', notes: '', contactPhone: '', shareContact: false }

export default function App() {
  const [user, setUser] = useState<User | null>(null)
  const [authReady, setAuthReady] = useState(false)
  const [isAdmin, setIsAdmin] = useState(false)
  const [adminChecked, setAdminChecked] = useState(false)
  const [showAdmin, setShowAdmin] = useState(false)
  const [mode, setMode] = useState<'login' | 'signup'>('login')
  const [email, setEmail] = useState('')
  const [password, setPassword] = useState('')
  const [vehicles, setVehicles] = useState<Vehicle[]>([])
  const [reports, setReports] = useState<Record<string, ParkingReport[]>>({})
  const [parkingHistory, setParkingHistory] = useState<Record<string, ParkingLocation[]>>({})
  const [contactDrafts, setContactDrafts] = useState<Record<string, { phone: string; call: boolean; sms: boolean; whatsapp: boolean }>>({})
  const [form, setForm] = useState<VehicleInput>(empty)
  const [showVehicleForm, setShowVehicleForm] = useState(false)
  const [editing, setEditing] = useState<string | null>(null)
  const [selectedQR, setSelectedQR] = useState<Vehicle | null>(null)
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')
  const [notice, setNotice] = useState('')
  const qrCanvas = useRef<HTMLCanvasElement>(null)

  useEffect(() => onAuthStateChanged(auth, next => { setUser(next); setAuthReady(true) }), [])
  useEffect(() => {
    let active = true
    setIsAdmin(false)
    setShowAdmin(false)
    if (!user || user.uid !== ADMIN_UID) {
      setAdminChecked(true)
      return
    }
    setAdminChecked(false)
    getDoc(doc(db, 'adminUsers', user.uid)).then(snapshot => {
      if (active) setIsAdmin(snapshot.exists() && snapshot.data().active === true)
    }).catch(e => {
      if (active) setError(e instanceof Error ? e.message : 'Could not verify admin access.')
    }).finally(() => { if (active) setAdminChecked(true) })
    return () => { active = false }
  }, [user])
  useEffect(() => {
    if (!user) { setVehicles([]); setReports({}); setParkingHistory({}); return }
    return subscribeVehicles(user.uid, setVehicles, e => setError(e.message))
  }, [user])
  useEffect(() => {
    setContactDrafts(old => {
      const next = { ...old }
      for (const v of vehicles) {
        next[v.id] = {
          phone: v.contactPhone ?? '',
          call: v.showCall ?? v.shareContact ?? false,
          sms: v.showSms ?? v.shareContact ?? false,
          whatsapp: v.showWhatsApp ?? v.shareContact ?? false,
        }
      }
      return next
    })
  }, [vehicles])
  useEffect(() => {
    if (!user) return
    const stops = vehicles.filter(v => v.qrToken).map(v => subscribeReports(v.qrToken!, items => setReports(old => ({ ...old, [v.id]: items })), e => setError(e.message)))
    return () => stops.forEach(stop => stop())
  }, [user, vehicles])
  useEffect(() => {
    if (!user) return
    const stops = vehicles.map(v => subscribeParkingHistory(user.uid, v.id, items => setParkingHistory(old => ({ ...old, [v.id]: items })), e => setError(e.message)))
    return () => stops.forEach(stop => stop())
  }, [user, vehicles])

  async function authenticate(e: FormEvent) {
    e.preventDefault(); setBusy(true); setError('')
    try {
      if (mode === 'signup') await createUserWithEmailAndPassword(auth, email.trim(), password)
      else await signInWithEmailAndPassword(auth, email.trim(), password)
    } catch (e) { setError(e instanceof Error ? e.message : 'Authentication failed') }
    finally { setBusy(false) }
  }

  async function saveVehicle(e: FormEvent) {
    e.preventDefault()
    if (!user) return
    setBusy(true); setError(''); setNotice('')
    try {
      const clean = { ...form, shareContact: !!(form.showCall || form.showSms || form.showWhatsApp), registration: form.registration.trim().toUpperCase(), makeModel: form.makeModel.trim(), displayName: form.displayName.trim() }
      if (!clean.registration || !clean.makeModel) throw new Error('Registration number and make/model are required.')
      if (editing) await editVehicle(user.uid, editing, clean)
      else await addVehicle(user.uid, clean)
      setForm(empty); setEditing(null); setShowVehicleForm(false); setNotice(editing ? 'Vehicle updated.' : 'Vehicle added.')
    } catch (e) { setError(e instanceof Error ? e.message : 'Could not save vehicle') }
    finally { setBusy(false) }
  }

  function startEdit(vehicle: Vehicle) {
    setEditing(vehicle.id)
    setShowVehicleForm(true)
    setForm({ registration: vehicle.registration, type: vehicle.type, makeModel: vehicle.makeModel, color: vehicle.color, displayName: vehicle.displayName, notes: vehicle.notes, qrToken: vehicle.qrToken, qrDisabled: vehicle.qrDisabled ?? false, contactPhone: vehicle.contactPhone ?? '', shareContact: vehicle.shareContact ?? false, showCall: vehicle.showCall ?? vehicle.shareContact ?? false, showSms: vehicle.showSms ?? vehicle.shareContact ?? false, showWhatsApp: vehicle.showWhatsApp ?? vehicle.shareContact ?? false })
    window.scrollTo({ top: 0, behavior: 'smooth' })
  }

  async function generateQR(vehicle: Vehicle) {
    if (!user) return
    setBusy(true); setError('')
    try {
      const token = await createVehicleQR(user.uid, vehicle)
      setSelectedQR({ ...vehicle, qrToken: token })
      setNotice('Your vehicle QR is ready. You can print or save it.')
    } catch (e) { setError(e instanceof Error ? e.message : 'Could not generate QR') }
    finally { setBusy(false) }
  }

  async function disableQR(vehicle: Vehicle) {
    if (!user || !vehicle.qrToken || !window.confirm('Disable this QR? Anyone scanning it will no longer be able to open the vehicle page.')) return
    setBusy(true); setError(''); setNotice('')
    try { await disableVehicleQR(user.uid, vehicle); setNotice('QR disabled. You can enable it again anytime.') }
    catch (e) { setError(e instanceof Error ? e.message : 'Could not disable QR') }
    finally { setBusy(false) }
  }

  async function replaceQR(vehicle: Vehicle) {
    if (!user || !window.confirm('Replace this QR? The old printed QR will stop working permanently.')) return
    setBusy(true); setError(''); setNotice('')
    try {
      const token = await regenerateVehicleQR(user.uid, vehicle)
      setSelectedQR({ ...vehicle, qrToken: token, qrDisabled: false })
      setNotice('New QR created. Download and replace any old printed QR.')
    } catch (e) { setError(e instanceof Error ? e.message : 'Could not replace QR') }
    finally { setBusy(false) }
  }

  function downloadQR() {
    const canvas = qrCanvas.current
    if (!canvas || !selectedQR) return
    const link = document.createElement('a')
    link.download = `parkmate-${selectedQR.registration.replace(/\\s+/g, '-')}-qr.png`
    link.href = canvas.toDataURL('image/png')
    link.click()
  }

  function createPosterImage(): Promise<File | null> {
    const qr = qrCanvas.current
    if (!qr || !selectedQR) return Promise.resolve(null)
    const canvas = document.createElement('canvas')
    canvas.width = 1200
    canvas.height = 1600
    const ctx = canvas.getContext('2d')
    if (!ctx) return Promise.resolve(null)
    ctx.fillStyle = '#f4f6f2'
    ctx.fillRect(0, 0, canvas.width, canvas.height)
    ctx.fillStyle = '#101d2b'
    ctx.fillRect(0, 0, canvas.width, 390)
    ctx.fillStyle = '#c7f36b'
    ctx.beginPath(); ctx.roundRect(78, 76, 82, 82, 22); ctx.fill()
    ctx.fillStyle = '#101d2b'; ctx.font = 'bold 56px Arial'; ctx.textAlign = 'center'; ctx.fillText('P', 119, 135)
    ctx.textAlign = 'left'; ctx.fillStyle = '#f4f8fc'; ctx.font = 'bold 54px Arial'; ctx.fillText('ParkMate', 190, 124)
    ctx.fillStyle = '#c7f36b'; ctx.font = 'bold 26px Arial'; ctx.fillText('QR PARKING ASSIST', 194, 172)
    ctx.fillStyle = '#a8b8c8'; ctx.font = '28px Arial'; ctx.fillText('A little help goes a long way.', 80, 270)
    ctx.fillStyle = '#101d2b'; ctx.textAlign = 'center'; ctx.font = 'bold 60px Arial'
    ctx.fillText(selectedQR.registration.toUpperCase(), 600, 490, 1030)
    ctx.fillStyle = '#526174'; ctx.font = '32px Arial'
    ctx.fillText(selectedQR.makeModel || selectedQR.type, 600, 550, 1030)
    ctx.fillStyle = '#ffffff'; ctx.beginPath(); ctx.roundRect(210, 610, 780, 780, 42); ctx.fill()
    ctx.strokeStyle = '#dce4dc'; ctx.lineWidth = 3; ctx.stroke()
    ctx.drawImage(qr, 280, 680, 640, 640)
    ctx.fillStyle = '#101d2b'; ctx.font = 'bold 35px Arial'; ctx.fillText('SCAN TO CONTACT THE OWNER', 600, 1470)
    ctx.fillStyle = '#64748b'; ctx.font = '25px Arial'; ctx.fillText('Parking assistance • Call / message options', 600, 1520)
    return new Promise(resolve => canvas.toBlob(blob => {
      if (!blob) return resolve(null)
      resolve(new File([blob], `parkmate-${selectedQR.registration.replace(/\\s+/g, '-')}-poster.png`, { type: 'image/png' }))
    }, 'image/png'))
  }

  async function sharePoster() {
    if (!selectedQR) return
    const file = await createPosterImage()
    try {
      if (file && navigator.canShare?.({ files: [file] }) && navigator.share) {
        await navigator.share({ title: `ParkMate QR · ${selectedQR.registration}`, text: 'Scan this QR for parking assistance.', files: [file] })
      } else if (navigator.share) {
        await navigator.share({ title: `ParkMate QR · ${selectedQR.registration}`, text: 'Scan this QR for parking assistance.', url: qrUrl })
      } else {
        await navigator.clipboard.writeText(qrUrl)
        setNotice('Vehicle QR link copied. You can share it anywhere.')
      }
    } catch (e) {
      if (e instanceof Error && e.name !== 'AbortError') setError('Could not share the QR poster. Try downloading it instead.')
    }
  }

  async function downloadPoster() {
    const file = await createPosterImage()
    if (!file) { setError('Could not create the poster. Please try again.'); return }
    const url = URL.createObjectURL(file)
    const link = document.createElement('a')
    link.href = url
    link.download = file.name
    link.click()
    URL.revokeObjectURL(url)
  }

  async function saveContactSettings(vehicle: Vehicle) {
    if (!user) return
    const draft = contactDrafts[vehicle.id]
    if (!draft) return
    setBusy(true); setError(''); setNotice('')
    try {
      await updateVehicleContactSettings(user.uid, vehicle.id, {
        contactPhone: draft.phone.trim(),
        showCall: draft.call,
        showSms: draft.sms,
        showWhatsApp: draft.whatsapp,
      })
      setNotice('Contact options updated and QR page synced.')
    } catch (e) { setError(e instanceof Error ? e.message : 'Could not update contact options') }
    finally { setBusy(false) }
  }

  async function captureParkingLocation(vehicle: Vehicle) {
    if (!user) return
    if (!navigator.geolocation) {
      setError('Location is not supported by this browser. Please use a modern browser with GPS access.')
      return
    }
    setBusy(true); setError(''); setNotice('')
    navigator.geolocation.getCurrentPosition(async position => {
      try {
        await saveParkingLocation(user.uid, vehicle.id, {
          latitude: position.coords.latitude,
          longitude: position.coords.longitude,
          accuracy: Math.round(position.coords.accuracy),
          createdAt: Date.now(),
        })
        setNotice(`Parking location saved for ${vehicle.registration}.`)
      } catch (e) {
        setError(e instanceof Error ? e.message : 'Could not save parking location.')
      } finally { setBusy(false) }
    }, geoError => {
      const message = geoError.code === 1
        ? 'Location permission was denied. Allow location access in your browser settings and try again.'
        : geoError.code === 2
          ? 'Your current location could not be determined. Check GPS and try again.'
          : 'Location request timed out. Please try again.'
      setError(message); setBusy(false)
    }, { enableHighAccuracy: true, timeout: 15000, maximumAge: 0 })
  }

  async function deleteVehicle(vehicle: Vehicle) {
    if (!user || !window.confirm('Delete this vehicle record and deactivate its QR?')) return
    try { await removeVehicle(user.uid, vehicle.id, vehicle.qrToken); setNotice('Vehicle and its QR deleted.') }
    catch (e) { setError(e instanceof Error ? e.message : 'Could not delete vehicle') }
  }

  if (!authReady) return <main className="center"><div className="loader">Loading ParkMate QR…</div></main>

  if (!user) return <main className="auth-shell">
    <section className="auth-card">
      <div className="brand-mark">P</div>
      <p className="eyebrow">YOUR VEHICLE. YOUR PRIVACY.</p>
      <h1>ParkMate <span>QR</span></h1>
      <p className="muted">A simpler way to stay connected when your vehicle is parked.</p>
      <form onSubmit={authenticate} className="stack">
        <label>Email address<input type="email" value={email} onChange={e => setEmail(e.target.value)} placeholder="you@example.com" required /></label>
        <label>Password<input type="password" minLength={6} value={password} onChange={e => setPassword(e.target.value)} placeholder="At least 6 characters" required /></label>
        {error && <p className="error">{error}</p>}
        <button disabled={busy}>{busy ? 'Please wait…' : mode === 'login' ? 'Sign in' : 'Create account'}</button>
      </form>
      <p className="switch">{mode === 'login' ? 'New to ParkMate?' : 'Already have an account?'} <button className="text-button" onClick={() => { setMode(mode === 'login' ? 'signup' : 'login'); setError('') }}>{mode === 'login' ? 'Create account' : 'Sign in'}</button></p>
    </section>
  </main>

  const qrUrl = selectedQR?.qrToken ? `${window.location.origin}/v/${selectedQR.qrToken}` : ''

  return <main className="app-shell">
    <header className="topbar"><a className="wordmark" href="#"><span className="brand-mark small">P</span> ParkMate <b>QR</b></a><div className="user-menu">{isAdmin && adminChecked && <button className="secondary compact admin-toggle" aria-expanded={showAdmin} onClick={() => setShowAdmin(value => !value)}>{showAdmin ? 'Close admin' : 'Admin'}</button>}<span>{user.email}</span><button className="secondary compact" onClick={() => signOut(auth)}>Sign out</button></div></header>
    {isAdmin && adminChecked && showAdmin && <AdminPanel user={user} onClose={() => setShowAdmin(false)} />}
    <section className="hero"><div><p className="eyebrow">YOUR PARKMATE SPACE</p><h1>Parking made<br /><span>more thoughtful.</span></h1><p className="muted">Your vehicles, QR access and visitor alerts — all in one secure dashboard.</p><div className="hero-meta"><span><i /> PRIVATE BY DESIGN</span><span>•</span><span>SMART PARKING</span></div></div><div className="hero-art"><span>🚘</span><small>YOUR GARAGE</small></div></section>
    {error && <p className="error global-message">{error}</p>}{notice && <p className="success global-message">{notice}</p>}
    <section className="dashboard-overview">
      <div className="dashboard-section-title"><div><p className="eyebrow">OVERVIEW</p><h2>Your garage at a glance</h2></div><span>LIVE ACCOUNT</span></div>
      <div className="dashboard-stats">
        <article className="stat-card"><span className="stat-icon">🚘</span><div><small>REGISTERED VEHICLES</small><strong>{vehicles.length}</strong></div><span className="stat-caption">In your garage</span></article>
        <article className="stat-card"><span className="stat-icon">⌗</span><div><small>ACTIVE QR CODES</small><strong>{vehicles.filter(v => v.qrToken && !v.qrDisabled).length}</strong></div><span className="stat-caption">Ready to scan</span></article>
        <article className="stat-card"><span className="stat-icon">↗</span><div><small>PARKING ALERTS</small><strong>{Object.values(reports).reduce((sum, items) => sum + items.length, 0)}</strong></div><span className="stat-caption">Visitor messages</span></article>
      </div>
    </section>
    <section className={`content-grid ${showVehicleForm ? 'form-open' : 'garage-only'}`}>
      {showVehicleForm && <div className="panel form-panel"><div className="panel-heading"><div><p className="eyebrow">VEHICLE PROFILE</p><h2>{editing ? 'Edit vehicle' : 'Add a vehicle'}</h2></div><button type="button" className="form-close" aria-label="Close vehicle form" onClick={() => { setShowVehicleForm(false); setEditing(null); setForm(empty); setError('') }}>×</button></div>
        <form onSubmit={saveVehicle} className="stack">
          <label>Registration number<input value={form.registration} onChange={e => setForm({...form, registration:e.target.value})} placeholder="e.g. UP 23 AB 1234" required /></label>
          <div className="two-col"><label>Vehicle type<select value={form.type} onChange={e => setForm({...form, type:e.target.value as VehicleInput['type']})}><option>Car</option><option>Bike</option><option>Scooter</option><option>Other</option></select></label><label>Color<input value={form.color} onChange={e => setForm({...form, color:e.target.value})} placeholder="White" /></label></div>
          <label>Make / model<input value={form.makeModel} onChange={e => setForm({...form, makeModel:e.target.value})} placeholder="e.g. Hyundai i20" required /></label>
          <label>Display name <span className="optional">optional</span><input value={form.displayName} onChange={e => setForm({...form, displayName:e.target.value})} placeholder="Name shown on your private dashboard" /></label>
          <label>Private notes <span className="optional">optional</span><textarea value={form.notes} onChange={e => setForm({...form, notes:e.target.value})} placeholder="Any details to remember…" rows={3} /></label>
          <label>Contact number <span className="optional">optional</span><input type="tel" value={form.contactPhone ?? ''} onChange={e => setForm({...form, contactPhone:e.target.value})} placeholder="e.g. +91 98765 43210" /></label>
          <div className="contact-pref-grid">
            <label className="privacy-toggle"><input type="checkbox" checked={!!form.showCall} onChange={e => setForm({...form, showCall:e.target.checked})} /> Enable Call</label>
            <label className="privacy-toggle"><input type="checkbox" checked={!!form.showSms} onChange={e => setForm({...form, showSms:e.target.checked})} /> Enable SMS / Text</label>
            <label className="privacy-toggle"><input type="checkbox" checked={!!form.showWhatsApp} onChange={e => setForm({...form, showWhatsApp:e.target.checked})} /> Enable WhatsApp</label>
          </div>
          <p className="field-hint">All contact options are OFF by default. You can also manage them directly from each saved vehicle card.</p>
          <div className="button-row"><button disabled={busy}>{busy ? 'Saving…' : editing ? 'Save changes' : 'Add vehicle'}</button>{editing && <button type="button" className="secondary" onClick={() => {setEditing(null);setForm(empty);setShowVehicleForm(false)}}>Cancel</button>}</div>
        </form>
      </div>}
      <div className="vehicle-section"><div className="section-heading"><div><p className="eyebrow">YOUR GARAGE</p><h2>Saved vehicles <span className="count">{vehicles.length}</span></h2></div><button className="add-vehicle-trigger" onClick={() => { setEditing(null); setForm(empty); setError(''); setShowVehicleForm(value => !value) }}><span>＋</span>{showVehicleForm ? 'Close form' : 'Add vehicle'}</button></div>
        {vehicles.length === 0 ? <div className="empty-state"><div className="empty-icon">＋</div><h3>Your garage is waiting</h3><p>Your vehicle list will appear here once you add one.</p><button className="add-vehicle-trigger empty-add" onClick={() => { setEditing(null); setForm(empty); setShowVehicleForm(true) }}>＋ Add your first vehicle</button></div> : <div className="vehicle-list">{vehicles.map(v => <article className="vehicle-card" key={v.id}><div className="vehicle-icon">{v.type === 'Car' ? '🚘' : v.type === 'Bike' ? '🏍️' : v.type === 'Scooter' ? '🛵' : '🚗'}</div><div className="vehicle-info"><span className="plate">{v.registration}</span><h3>{v.makeModel}</h3><p>{v.type}{v.color ? ' · ' + v.color : ''}</p></div><div className="card-actions"><button className="secondary compact" onClick={() => startEdit(v)}>Edit</button><button className="secondary compact" disabled={busy} onClick={() => generateQR(v)}>{v.qrToken ? (v.qrDisabled ? 'Enable QR' : 'View QR') : 'Generate QR'}</button><button className="danger compact" onClick={() => deleteVehicle(v)}>Delete</button></div><details className="contact-manager">
            <summary className="contact-manager-summary"><span><b>Contact sharing</b><small>Manage phone number and visitor actions</small></span><span className={(contactDrafts[v.id]?.call || contactDrafts[v.id]?.sms || contactDrafts[v.id]?.whatsapp) ? 'sharing-status active' : 'sharing-status'}>{(contactDrafts[v.id]?.call || contactDrafts[v.id]?.sms || contactDrafts[v.id]?.whatsapp) ? 'Sharing on' : 'Private'}</span></summary>
            <div className="contact-manager-content">
              <input aria-label="Contact phone number" type="tel" value={contactDrafts[v.id]?.phone ?? v.contactPhone ?? ''} onChange={e => setContactDrafts(old => ({...old, [v.id]: {...(old[v.id] ?? {phone: v.contactPhone ?? '', call: false, sms: false, whatsapp: false}), phone:e.target.value}}))} placeholder="Contact number (e.g. +91 98765 43210)" />
              <div className="contact-manager-toggles">
                <label className="privacy-toggle"><input type="checkbox" checked={!!contactDrafts[v.id]?.call} onChange={e => setContactDrafts(old => ({...old, [v.id]: {...(old[v.id] ?? {phone: v.contactPhone ?? '', call: false, sms: false, whatsapp: false}), call:e.target.checked}}))} /> Call</label>
                <label className="privacy-toggle"><input type="checkbox" checked={!!contactDrafts[v.id]?.sms} onChange={e => setContactDrafts(old => ({...old, [v.id]: {...(old[v.id] ?? {phone: v.contactPhone ?? '', call: false, sms: false, whatsapp: false}), sms:e.target.checked}}))} /> Text</label>
                <label className="privacy-toggle"><input type="checkbox" checked={!!contactDrafts[v.id]?.whatsapp} onChange={e => setContactDrafts(old => ({...old, [v.id]: {...(old[v.id] ?? {phone: v.contactPhone ?? '', call: false, sms: false, whatsapp: false}), whatsapp:e.target.checked}}))} /> WhatsApp</label>
              </div>
              <button className="secondary compact" disabled={busy} onClick={() => saveContactSettings(v)}>Save contact settings</button>
            </div>
          </details>{v.qrToken && <div className="qr-actions">{!v.qrDisabled && <button className="secondary compact" disabled={busy} onClick={() => disableQR(v)}>Disable QR</button>}<button className="secondary compact" disabled={busy} onClick={() => replaceQR(v)}>Replace QR</button></div>}
          {v.qrToken && <div className="report-list"><b>Parking alerts ({reports[v.id]?.length ?? 0})</b>{(reports[v.id] ?? []).length === 0 ? <p>No visitor alerts yet.</p> : reports[v.id].map(r => <div className="report-item" key={r.id}><strong>{r.category}</strong><p>{r.message}</p><small>{new Date(r.createdAt).toLocaleString()}</small></div>)}</div>}
          <section className="parking-location-panel">
            <div className="parking-location-heading"><div><b>Parking location</b><small>Private to your account · never shown on QR</small></div><span>📍</span></div>
            <button className="secondary compact parking-save-button" disabled={busy} onClick={() => captureParkingLocation(v)}>{busy ? 'Please wait…' : '◎ Save current location'}</button>
            {(parkingHistory[v.id] ?? []).length === 0 ? <p className="parking-empty">No saved parking locations yet.</p> : <div className="parking-history-list">{(parkingHistory[v.id] ?? []).map((item, index) => <div className="parking-history-item" key={item.id}><div><strong>{index === 0 ? 'Latest location' : 'Saved location'}</strong><small>{new Date(item.createdAt).toLocaleString()} · GPS accuracy ±{item.accuracy} m</small><small>{item.latitude.toFixed(6)}, {item.longitude.toFixed(6)}</small></div><a href={`https://www.google.com/maps?q=${item.latitude},${item.longitude}`} target="_blank" rel="noreferrer">View map ↗</a></div>)}</div>}
          </section>
        </article>)}</div>}
        <div className="privacy-note"><span>🔒</span><p><b>Privacy first</b><br />The visitor QR page shows only your vehicle details. Your email, phone number, private notes and live location stay hidden.</p></div>
      </div>
    </section>
    {selectedQR && <div className="modal-backdrop" role="presentation" onClick={() => setSelectedQR(null)}><section className="qr-modal qr-modal-premium" role="dialog" aria-modal="true" aria-label="Vehicle QR code" onClick={e => e.stopPropagation()}><button className="modal-close secondary compact" onClick={() => setSelectedQR(null)}>Close</button><p className="eyebrow">YOUR PARKMATE QR</p><h2>{selectedQR.registration}</h2><div className="qr-poster-print">
        <div className="poster-brand"><span className="poster-mark">P</span><div><b>ParkMate</b><small>QR PARKING ASSIST</small></div></div>
        <p className="poster-kicker">A LITTLE HELP GOES A LONG WAY</p>
        <div className="poster-vehicle"><strong>{selectedQR.registration}</strong><span>{selectedQR.makeModel || selectedQR.type}</span><small>{selectedQR.type}{selectedQR.color ? ` · ${selectedQR.color}` : ''}</small></div>
        <div className="qr-paper"><QRCodeCanvas ref={qrCanvas} value={qrUrl} size={240} level="H" includeMargin /></div>
        <div className="poster-scan"><b>SCAN FOR PARKING ASSISTANCE</b><span>Need to reach the vehicle owner? Scan this code.</span></div>
        <div className="poster-footer"><span>PRIVATE BY DESIGN</span><span>parkmate-qr.web.app</span></div>
      </div><p className="muted qr-hint">This print-ready design includes your vehicle details and a scannable QR code.</p><div className="qr-modal-actions"><button onClick={() => window.print()}>Print poster</button><button className="secondary" onClick={sharePoster}>Share poster</button><button className="secondary" onClick={downloadPoster}>Download poster</button></div><button className="qr-link-copy" onClick={() => { navigator.clipboard.writeText(qrUrl).then(() => setNotice('QR page link copied.')); }}>Copy QR page link</button><p className="privacy-foot">Only public vehicle details appear on this poster. Private notes and parking history are never printed.</p></section></div>}
    <footer>ParkMate QR <span>Phase 3 · Private parking locations</span></footer>
  </main>
}
