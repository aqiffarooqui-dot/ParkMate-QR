import { useEffect, useState, type FormEvent } from 'react'
import { onAuthStateChanged, createUserWithEmailAndPassword, signInWithEmailAndPassword, signOut, type User } from 'firebase/auth'
import { auth } from './firebase'
import { addVehicle, editVehicle, removeVehicle, subscribeVehicles } from './vehicleService'
import type { Vehicle, VehicleInput } from './types'

const empty: VehicleInput = { registration: '', type: 'Car', makeModel: '', color: '', displayName: '', notes: '' }

export default function App() {
  const [user, setUser] = useState<User | null>(null)
  const [authReady, setAuthReady] = useState(false)
  const [mode, setMode] = useState<'login' | 'signup'>('login')
  const [email, setEmail] = useState('')
  const [password, setPassword] = useState('')
  const [vehicles, setVehicles] = useState<Vehicle[]>([])
  const [form, setForm] = useState<VehicleInput>(empty)
  const [editing, setEditing] = useState<string | null>(null)
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')
  const [notice, setNotice] = useState('')

  useEffect(() => onAuthStateChanged(auth, next => { setUser(next); setAuthReady(true) }), [])
  useEffect(() => {
    if (!user) { setVehicles([]); return }
    return subscribeVehicles(user.uid, setVehicles, e => setError(e.message))
  }, [user])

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
      const clean = { ...form, registration: form.registration.trim().toUpperCase(), makeModel: form.makeModel.trim(), displayName: form.displayName.trim() }
      if (!clean.registration || !clean.makeModel) throw new Error('Registration number and make/model are required.')
      if (editing) await editVehicle(user.uid, editing, clean)
      else await addVehicle(user.uid, clean)
      setForm(empty); setEditing(null); setNotice(editing ? 'Vehicle updated.' : 'Vehicle added.')
    } catch (e) { setError(e instanceof Error ? e.message : 'Could not save vehicle') }
    finally { setBusy(false) }
  }

  function startEdit(vehicle: Vehicle) {
    setEditing(vehicle.id)
    setForm({ registration: vehicle.registration, type: vehicle.type, makeModel: vehicle.makeModel, color: vehicle.color, displayName: vehicle.displayName, notes: vehicle.notes })
    window.scrollTo({ top: 0, behavior: 'smooth' })
  }

  async function deleteVehicle(id: string) {
    if (!user || !window.confirm('Delete this vehicle record?')) return
    try { await removeVehicle(user.uid, id); setNotice('Vehicle deleted.') }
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

  return <main className="app-shell">
    <header className="topbar"><a className="wordmark" href="#"><span className="brand-mark small">P</span> ParkMate <b>QR</b></a><div className="user-menu"><span>{user.email}</span><button className="secondary compact" onClick={() => signOut(auth)}>Sign out</button></div></header>
    <section className="hero"><div><p className="eyebrow">OWNER DASHBOARD</p><h1>Your vehicles,<br /><span>one safe place.</span></h1><p className="muted">Manage your vehicle details. Your records are private to your account.</p></div><div className="hero-art">🚘</div></section>
    <section className="content-grid">
      <div className="panel form-panel"><div className="panel-heading"><div><p className="eyebrow">VEHICLE PROFILE</p><h2>{editing ? 'Edit vehicle' : 'Add a vehicle'}</h2></div><span className="step">01</span></div>
        <form onSubmit={saveVehicle} className="stack">
          <label>Registration number<input value={form.registration} onChange={e => setForm({...form, registration:e.target.value})} placeholder="e.g. UP 23 AB 1234" required /></label>
          <div className="two-col"><label>Vehicle type<select value={form.type} onChange={e => setForm({...form, type:e.target.value as VehicleInput['type']})}><option>Car</option><option>Bike</option><option>Scooter</option><option>Other</option></select></label><label>Color<input value={form.color} onChange={e => setForm({...form, color:e.target.value})} placeholder="White" /></label></div>
          <label>Make / model<input value={form.makeModel} onChange={e => setForm({...form, makeModel:e.target.value})} placeholder="e.g. Hyundai i20" required /></label>
          <label>Display name <span className="optional">optional</span><input value={form.displayName} onChange={e => setForm({...form, displayName:e.target.value})} placeholder="Name shown on your private dashboard" /></label>
          <label>Private notes <span className="optional">optional</span><textarea value={form.notes} onChange={e => setForm({...form, notes:e.target.value})} placeholder="Any details to remember…" rows={3} /></label>
          {error && <p className="error">{error}</p>}{notice && <p className="success">{notice}</p>}
          <div className="button-row"><button disabled={busy}>{busy ? 'Saving…' : editing ? 'Save changes' : 'Add vehicle'}</button>{editing && <button type="button" className="secondary" onClick={() => {setEditing(null);setForm(empty)}}>Cancel</button>}</div>
        </form>
      </div>
      <div className="vehicle-section"><div className="section-heading"><div><p className="eyebrow">YOUR GARAGE</p><h2>Saved vehicles <span className="count">{vehicles.length}</span></h2></div></div>
        {vehicles.length === 0 ? <div className="empty-state"><div className="empty-icon">＋</div><h3>Your garage is waiting</h3><p>Add your first vehicle using the form.</p></div> : <div className="vehicle-list">{vehicles.map(v => <article className="vehicle-card" key={v.id}><div className="vehicle-icon">{v.type === 'Car' ? '🚘' : v.type === 'Bike' ? '🏍️' : v.type === 'Scooter' ? '🛵' : '🚗'}</div><div className="vehicle-info"><span className="plate">{v.registration}</span><h3>{v.makeModel}</h3><p>{v.type}{v.color ? ' · ' + v.color : ''}</p></div><div className="card-actions"><button className="secondary compact" onClick={() => startEdit(v)}>Edit</button><button className="danger compact" onClick={() => deleteVehicle(v.id)}>Delete</button></div></article>)}</div>}
        <div className="privacy-note"><span>🔒</span><p><b>Privacy first</b><br />Your phone number and live location are not collected or displayed in Phase 1. Public QR features will be added in a later phase.</p></div>
      </div>
    </section>
    <footer>ParkMate QR <span>Phase 1 · Private vehicle management</span></footer>
  </main>
}