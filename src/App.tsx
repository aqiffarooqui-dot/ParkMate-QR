import { useEffect, useRef, useState, type FormEvent } from 'react'
import { onAuthStateChanged, createUserWithEmailAndPassword, signInWithEmailAndPassword, signInWithPopup, GoogleAuthProvider, sendPasswordResetEmail, signOut, type User } from 'firebase/auth'
import { QRCodeCanvas } from 'qrcode.react'
import './sticker.css'
import { auth, db } from './firebase'
import { doc, getDoc, onSnapshot } from 'firebase/firestore'
import { syncUserProfile, subscribeMyPremium, subscribeFeatureFlags, type FeatureFlags, type Subscription } from './premiumService'
import { getPlanVehicleLimit, hasPremiumFeature, subscribeUserFeatureOverrides, type UserFeatureOverrides } from './premiumAccess'
import VehicleCare from './VehicleCare'
import AdminPanel from './AdminPanel'
import ChatInbox from './ChatInbox'
import NotificationCenter from './NotificationCenter'
import PremiumCenter from './PremiumCenter'
import RoadSafetyHub from './RoadSafetyHub'
import AIGuardian from './AIGuardian'
import CommunityRoadHazards from './CommunityRoadHazards'
import { BetaFeedbackForm } from './BetaFeedback'
import { addVehicle, createVehicleQR, deleteParkingLocation, disableVehicleQR, editVehicle, removeVehicle, saveParkingLocation, subscribeParkingHistory, subscribeQrAnalytics, subscribeReports, subscribeVehicles, updateVehicleContactSettings, migratePublicQrOwnerUid, type QrAnalyticsEvent } from './vehicleService'
import type { ParkingLocation, ParkingReport, Vehicle, VehicleInput } from './types'

const ANDROID_APK_URL = 'https://github.com/aqiffarooqui-dot/ParkMate-QR/releases/download/parkmate-v1.2.10-beta.9/ParkMate-Companion.apk'

const empty: VehicleInput = { registration: '', type: 'Car', makeModel: '', color: '', displayName: '', notes: '', contactPhone: '', shareContact: false }

export default function App() {
  const [user, setUser] = useState<User | null>(null)
  const [authReady, setAuthReady] = useState(false)
  const [accountAccessChecked, setAccountAccessChecked] = useState(false)
  const [accountAccessEnabled, setAccountAccessEnabled] = useState(true)
  const [isAdmin, setIsAdmin] = useState(false)
  const [subscription, setSubscription] = useState<Subscription | null>(null)
  const [featureFlags, setFeatureFlags] = useState<FeatureFlags | null>(null)
  const [featureOverrides, setFeatureOverrides] = useState<UserFeatureOverrides>({})
  const [qrAnalytics, setQrAnalytics] = useState<Record<string, QrAnalyticsEvent[]>>({})
  const [adminChecked, setAdminChecked] = useState(false)
  const [showAdmin, setShowAdmin] = useState(false)
  const [showSettings, setShowSettings] = useState(false)
  const [showNotifications, setShowNotifications] = useState(false)
  const [selectedVehicleId, setSelectedVehicleId] = useState('')
  const [theme, setTheme] = useState(() => { const saved = localStorage.getItem('parkmate-theme') || 'essential'; return ['essential', 'glass', 'flow', 'aurora', 'obsidian', 'ember'].includes(saved) ? saved : 'essential' })
  const [mode, setMode] = useState<'login' | 'signup'>('login')
  const [email, setEmail] = useState('')
  const [password, setPassword] = useState('')
  const [vehicles, setVehicles] = useState<Vehicle[]>([])
  const [reports, setReports] = useState<Record<string, ParkingReport[]>>({})
  const [parkingHistory, setParkingHistory] = useState<Record<string, ParkingLocation[]>>({})
  const [contactDrafts, setContactDrafts] = useState<Record<string, { phone: string; phoneVisible: boolean; call: boolean; sms: boolean; whatsapp: boolean }>>({})
  const [form, setForm] = useState<VehicleInput>(empty)
  const [showVehicleForm, setShowVehicleForm] = useState(false)
  const [editing, setEditing] = useState<string | null>(null)
  const [selectedQR, setSelectedQR] = useState<Vehicle | null>(null)
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')
  const [notice, setNotice] = useState('')
  const qrCanvas = useRef<HTMLCanvasElement>(null)
  const vehicleFormRef = useRef<HTMLDivElement>(null)

  useEffect(() => {
    if (!showVehicleForm) return
    let secondFrame = 0
    const frame = window.requestAnimationFrame(() => {
      secondFrame = window.requestAnimationFrame(() => vehicleFormRef.current?.scrollIntoView({ behavior: 'smooth', block: 'start' }))
    })
    return () => { window.cancelAnimationFrame(frame); window.cancelAnimationFrame(secondFrame) }
  }, [showVehicleForm])

  useEffect(() => onAuthStateChanged(auth, next => { setUser(next); setAuthReady(true); if (!next) { setAccountAccessChecked(true); setAccountAccessEnabled(true) } else setAccountAccessChecked(false) }), [])
  useEffect(() => {
    if (!user) { setAccountAccessChecked(true); setAccountAccessEnabled(true); return }
    setAccountAccessChecked(false)
    return onSnapshot(doc(db, 'accountAccess', user.uid), snapshot => {
      const enabled = !snapshot.exists() || snapshot.data().enabled !== false
      setAccountAccessEnabled(enabled)
      setAccountAccessChecked(true)
      if (!enabled) { setError('Your ParkMate account access has been disabled by an administrator.'); void signOut(auth) }
    }, e => {
      setAccountAccessEnabled(false)
      setAccountAccessChecked(true)
      setError(e instanceof Error ? e.message : 'Could not verify account access. Please try again.')
      void signOut(auth)
    })
  }, [user])
  useEffect(() => { if (user && accountAccessChecked && accountAccessEnabled) syncUserProfile(user.uid, user.email || '', user.displayName || '').catch(e => setError(e instanceof Error ? e.message : 'Could not sync account profile.')) }, [user, accountAccessChecked, accountAccessEnabled])
  useEffect(() => { if (!user) { setSubscription(null); setFeatureOverrides({}); return } return subscribeMyPremium(user.uid, setSubscription, e => setError(e.message)) }, [user])
  useEffect(() => subscribeFeatureFlags(setFeatureFlags, e => setError(e.message)), [])
  useEffect(() => { if (!user) { setFeatureOverrides({}); return } return subscribeUserFeatureOverrides(user.uid, setFeatureOverrides, e => setError(e.message)) }, [user])
  useEffect(() => {
    let active = true
    setIsAdmin(false)
    setShowAdmin(false)
    if (!user) {
      setAdminChecked(true)
      return
    }
    setAdminChecked(false)
    // The adminUsers document is the source of truth. Avoid a stale hard-coded
    // UID gate so the configured administrator can access the panel on every build.
    getDoc(doc(db, 'adminUsers', user.uid)).then(snapshot => {
      if (active) setIsAdmin(snapshot.exists() && snapshot.data().active === true)
    }).catch(e => {
      if (active) setError(e instanceof Error ? e.message : 'Could not verify admin access.')
    }).finally(() => { if (active) setAdminChecked(true) })
    return () => { active = false }
  }, [user])
  useEffect(() => {
    if (!user) { setVehicles([]); setReports({}); setParkingHistory({}); setSelectedVehicleId(''); return }
    return subscribeVehicles(user.uid, setVehicles, e => setError(e.message))
  }, [user])
  useEffect(() => {
    if (!user || !vehicles.length) return
    migratePublicQrOwnerUid(vehicles).catch(e => setError(e instanceof Error ? e.message : 'Could not secure legacy QR records.'))
  }, [user, vehicles])
  useEffect(() => {
    if (!vehicles.length) { setSelectedVehicleId(''); return }
    if (!selectedVehicleId || !vehicles.some(vehicle => vehicle.id === selectedVehicleId)) setSelectedVehicleId(vehicles[0].id)
  }, [vehicles, selectedVehicleId])
  useEffect(() => { localStorage.setItem('parkmate-theme', theme) }, [theme])
  useEffect(() => {
    setContactDrafts(old => {
      const next = { ...old }
      for (const v of vehicles) {
        next[v.id] = {
          phone: v.contactPhone ?? '',
          phoneVisible: v.showPhone ?? false,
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
  useEffect(() => {
    if (!user || !hasPremiumFeature('qrAnalytics', subscription, featureFlags, featureOverrides)) { setQrAnalytics({}); return }
    const stops = vehicles.filter(v => v.qrToken && !v.qrDisabled).map(v => subscribeQrAnalytics(v.qrToken!, items => setQrAnalytics(old => ({ ...old, [v.id]: items })), e => setError(e.message)))
    return () => stops.forEach(stop => stop())
  }, [user, vehicles, subscription, featureFlags, featureOverrides])

  async function resetPassword() {
    setError(''); setNotice('')
    if (!email.trim()) { setError('Enter your account email first.'); return }
    setBusy(true)
    try { await sendPasswordResetEmail(auth, email.trim()); setNotice('Password reset link sent. Check your inbox and spam folder.') }
    catch (e) { setError(e instanceof Error ? e.message : 'Could not send password reset email.') }
    finally { setBusy(false) }
  }

  async function authenticate(e: FormEvent) {
    e.preventDefault(); setBusy(true); setError('')
    try {
      if (mode === 'signup') await createUserWithEmailAndPassword(auth, email.trim(), password)
      else await signInWithEmailAndPassword(auth, email.trim(), password)
    } catch (e) { setError(e instanceof Error ? e.message : 'Authentication failed') }
    finally { setBusy(false) }
  }

  async function signInWithGoogle() {
    setBusy(true); setError('')
    try {
      const provider = new GoogleAuthProvider()
      provider.setCustomParameters({ prompt: 'select_account' })
      await signInWithPopup(auth, provider)
    } catch (e) {
      const code = e && typeof e === 'object' && 'code' in e ? String(e.code) : ''
      setError(code === 'auth/popup-closed-by-user' ? 'Google sign-in was cancelled. Please try again.' : e instanceof Error ? e.message : 'Google sign-in failed. Please try again.')
    } finally { setBusy(false) }
  }

  async function saveVehicle(e: FormEvent) {
    e.preventDefault()
    if (!user) return
    setBusy(true); setError(''); setNotice('')
    try {
      const clean = { ...form, shareContact: !!(form.showCall || form.showSms || form.showWhatsApp), registration: form.registration.trim().toUpperCase(), makeModel: form.makeModel.trim(), displayName: form.displayName.trim() }
      if (!clean.registration || !clean.makeModel) throw new Error('Registration number and make/model are required.')
      const vehicleLimit = getPlanVehicleLimit(subscription, featureFlags, featureOverrides)
      if (!editing && vehicles.length >= vehicleLimit) throw new Error(hasPremiumFeature('multipleVehicles', subscription, featureFlags, featureOverrides) ? 'Your current plan vehicle limit has been reached.' : 'Your current plan allows 1 vehicle. Upgrade to Plus or Pro to add more vehicles.')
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
      setNotice('Your vehicle QR is ready. You can print, share or download the sticker.')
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

  function createStickerImage(): Promise<File | null> {
    const qr = qrCanvas.current
    if (!qr || !selectedQR) return Promise.resolve(null)
    // Square, compact windshield decal: 3.5 × 3.5 inches at 400 DPI.
    const canvas = document.createElement('canvas')
    canvas.width = 1400
    canvas.height = 1400
    const ctx = canvas.getContext('2d')
    if (!ctx) return Promise.resolve(null)
    const gradient = ctx.createLinearGradient(0, 0, 1400, 1400)
    gradient.addColorStop(0, '#102a43')
    gradient.addColorStop(.52, '#174c65')
    gradient.addColorStop(1, '#1d3557')
    ctx.fillStyle = gradient
    ctx.fillRect(0, 0, 1400, 1400)
    ctx.strokeStyle = '#70e1d1'
    ctx.lineWidth = 12
    ctx.strokeRect(18, 18, 1364, 1364)
    ctx.fillStyle = '#ffbd7b'
    ctx.beginPath(); ctx.roundRect(105, 95, 112, 112, 30); ctx.fill()
    ctx.fillStyle = '#102a43'; ctx.font = 'bold 78px Arial'; ctx.textAlign = 'center'; ctx.fillText('P', 161, 174)
    ctx.textAlign = 'left'; ctx.fillStyle = '#ffffff'; ctx.font = 'bold 76px Arial'; ctx.fillText('ParkMate', 250, 160)
    ctx.fillStyle = '#70e1d1'; ctx.font = 'bold 30px Arial'; ctx.fillText('WINDSHIELD PARKING QR', 254, 211)
    ctx.textAlign = 'center'; ctx.fillStyle = '#ffffff'; ctx.font = 'bold 72px Arial'
    ctx.fillText(selectedQR.registration.toUpperCase(), 700, 330, 1160)
    ctx.fillStyle = '#d8e8f2'; ctx.font = '36px Arial'
    ctx.fillText(selectedQR.makeModel || selectedQR.type, 700, 390, 1160)
    ctx.shadowColor = '#06142188'; ctx.shadowBlur = 38; ctx.shadowOffsetY = 15
    ctx.fillStyle = '#ffffff'; ctx.beginPath(); ctx.roundRect(365, 455, 670, 670, 48); ctx.fill()
    ctx.shadowColor = 'transparent'; ctx.shadowBlur = 0; ctx.shadowOffsetY = 0
    ctx.strokeStyle = '#70e1d1'; ctx.lineWidth = 8; ctx.stroke()
    ctx.drawImage(qr, 405, 495, 590, 590)
    ctx.fillStyle = '#ffffff'; ctx.font = 'bold 39px Arial'; ctx.fillText('SCAN FOR PARKING HELP', 700, 1210)
    ctx.fillStyle = '#c5d8e5'; ctx.font = '29px Arial'; ctx.fillText('Contact the vehicle owner', 700, 1260)
    ctx.fillStyle = '#70e1d1'; ctx.font = 'bold 25px Arial'; ctx.fillText('PARKMATE QR  •  PRIVATE BY DESIGN', 700, 1325)
    return new Promise(resolve => canvas.toBlob(blob => {
      if (!blob) return resolve(null)
      resolve(new File([blob], `parkmate-${selectedQR.registration.replace(/\\s+/g, '-')}-windshield-sticker.png`, { type: 'image/png' }))
    }, 'image/png'))
  }

  async function sharePoster() {
    if (!selectedQR) return
    const file = await createStickerImage()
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
      if (e instanceof Error && e.name !== 'AbortError') setError('Could not share the sticker. Try downloading it instead.')
    }
  }

  async function downloadPoster() {
    const file = await createStickerImage()
    if (!file) { setError('Could not create the sticker. Please try again.'); return }
    const url = URL.createObjectURL(file)
    const link = document.createElement('a')
    link.href = url
    link.download = file.name
    link.click()
    URL.revokeObjectURL(url)
  }

  async function printSticker() {
    // Open the print tab synchronously from the tap so mobile browsers do not block it.
    const printWindow = window.open('', '_blank')
    if (!printWindow) {
      setError('Print window was blocked. Allow pop-ups for ParkMate and try again.')
      return
    }
    const file = await createStickerImage()
    if (!file) {
      printWindow.close()
      setError('Could not prepare the sticker for printing. Please try again.')
      return
    }
    const imageUrl = URL.createObjectURL(file)
    printWindow.document.open()
    printWindow.document.write(`<!doctype html><html><head><meta name="viewport" content="width=device-width, initial-scale=1"><title>ParkMate Windshield Sticker</title><style>
      @page{size:3.5in 3.5in;margin:0}
      *{box-sizing:border-box}
      html,body{width:3.5in;height:3.5in;margin:0;padding:0;background:#fff}
      body{display:flex;align-items:center;justify-content:center}
      img{display:block;width:3.5in;height:3.5in;max-width:none;object-fit:fill}
      @media screen{body{width:100vw;height:100vh;background:#e9edf1}img{width:min(88vw,420px);height:auto;aspect-ratio:1;box-shadow:0 8px 30px #0003}}
    </style></head><body><img id="sticker" src="${imageUrl}" alt="ParkMate windshield QR sticker"><script>
      const sticker=document.getElementById('sticker');
      sticker.onload=()=>{setTimeout(()=>{window.focus();window.print()},350)};
      sticker.onerror=()=>{document.body.textContent='Could not load sticker image. Please close this tab and try again.'};
      window.onafterprint=()=>{URL.revokeObjectURL('${imageUrl}')};
    </script></body></html>`)
    printWindow.document.close()
  }

  async function saveContactSettings(vehicle: Vehicle) {
    if (!user) return
    const draft = contactDrafts[vehicle.id]
    if (!draft) return
    setBusy(true); setError(''); setNotice('')
    try {
      await updateVehicleContactSettings(user.uid, vehicle.id, {
        contactPhone: draft.phone.trim(),
        showPhone: draft.phoneVisible,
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

  async function deleteSavedParkingLocation(vehicle: Vehicle, location: ParkingLocation) {
    if (!user || !window.confirm('Delete this saved parking location? This cannot be undone.')) return
    setBusy(true); setError(''); setNotice('')
    try {
      await deleteParkingLocation(user.uid, vehicle.id, location.id)
      setNotice('Saved parking location deleted.')
    } catch (e) {
      setError(e instanceof Error ? e.message : 'Could not delete saved parking location.')
    } finally { setBusy(false) }
  }

  async function deleteVehicle(vehicle: Vehicle) {
    if (!user || !window.confirm('Delete this vehicle record and deactivate its QR?')) return
    try { await removeVehicle(user.uid, vehicle.id, vehicle.qrToken); setNotice('Vehicle and its QR deleted.') }
    catch (e) { setError(e instanceof Error ? e.message : 'Could not delete vehicle') }
  }

  if (!authReady || (user && !accountAccessChecked)) return <main className="center"><div className="loader">Checking ParkMate account access…</div></main>

  if (user && !accountAccessEnabled) return <main className="center"><div className="loader">Account access is disabled. Signing out…</div></main>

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
      <div className="auth-divider"><span>OR CONTINUE WITH</span></div>
      <button type="button" className="google-signin-button" disabled={busy} onClick={signInWithGoogle}>
        <svg aria-hidden="true" viewBox="0 0 48 48" width="20" height="20"><path fill="#EA4335" d="M24 9.5c3.54 0 6.71 1.22 9.21 3.6l6.85-6.85C35.9 2.38 30.47 0 24 0 14.62 0 6.51 5.38 2.56 13.22l7.98 6.19C12.43 13.72 17.74 9.5 24 9.5Z"/><path fill="#4285F4" d="M46.98 24.55c0-1.57-.15-3.09-.38-4.55H24v9.02h12.93c-.58 2.96-2.25 5.48-4.73 7.18l7.65 5.93c4.47-4.13 7.13-10.2 7.13-17.58Z"/><path fill="#FBBC05" d="M10.53 28.59A14.4 14.4 0 0 1 9.75 24c0-1.59.27-3.13.76-4.59l-7.98-6.19A23.9 23.9 0 0 0 0 24c0 3.87.93 7.54 2.56 10.78l7.97-6.19Z"/><path fill="#34A853" d="M24 48c6.48 0 11.93-2.13 15.9-5.87l-7.65-5.93c-2.12 1.42-4.83 2.26-8.25 2.26-6.26 0-11.57-4.22-13.47-9.91l-7.98 6.19C6.51 42.62 14.62 48 24 48Z"/></svg>
        <span>{busy ? 'Please wait…' : 'Continue with Google'}</span>
      </button>
      {mode === 'login' && <button type="button" className="text-button forgot-password" disabled={busy} onClick={resetPassword}>Forgot password?</button>}
      <p className="switch">{mode === 'login' ? 'New to ParkMate?' : 'Already have an account?'} <button className="text-button" onClick={() => { setMode(mode === 'login' ? 'signup' : 'login'); setError('') }}>{mode === 'login' ? 'Create account' : 'Sign in'}</button></p>
      <a className="app-download-link auth-download-link" href={ANDROID_APK_URL}><span aria-hidden="true">↓</span> Download ParkMate for Android</a>
      <p className="download-note">Latest version · Android APK</p>
    </section>
  </main>

  const qrUrl = selectedQR?.qrToken ? `${window.location.origin}/v/${selectedQR.qrToken}` : ''
  const selectedVehicle = vehicles.find(vehicle => vehicle.id === selectedVehicleId) ?? null
  const activeSubscription = !!subscription?.active && (subscription.expiresAt ?? 0) > Date.now()
  const planName = activeSubscription ? (subscription?.plan ?? 'premium').toUpperCase() : 'FREE'
  const planExpiryLabel = activeSubscription && subscription?.expiresAt
    ? new Date(subscription.expiresAt).toLocaleDateString('en-IN', { day: 'numeric', month: 'short', year: 'numeric' })
    : 'No active premium subscription'

  return <main className={`app-shell theme-${theme}`}>
    <header className="topbar"><a className="wordmark" href="#"><span className="brand-mark small">P</span> ParkMate <b>QR</b></a><div className="user-menu"><a className="app-download-link header-download-link" href={ANDROID_APK_URL}>↓ <span>Download App</span></a><button type="button" className={`notification-bell ${showNotifications ? "active" : ""}`} aria-label="Notifications" title="Notifications" onClick={() => { setShowSettings(false); setShowNotifications(value => !value) }}>♢</button><button className="account-avatar" aria-label="Account settings" onClick={() => { setShowNotifications(false); setShowSettings(true) }}>👤</button></div></header>
    <section className="vehicle-switcher"><div className="vehicle-switcher-copy"><p className="eyebrow">SELECT VEHICLE</p><strong>{selectedVehicle ? selectedVehicle.makeModel : 'Your garage'}</strong><small>{selectedVehicle ? selectedVehicle.registration : 'Add your first vehicle to get started'}</small></div><div className="vehicle-switcher-actions"><select aria-label="Select vehicle" value={selectedVehicleId} onChange={e => setSelectedVehicleId(e.target.value)} disabled={!vehicles.length}><option value="" disabled>Select vehicle</option>{vehicles.map(vehicle => <option key={vehicle.id} value={vehicle.id}>{vehicle.registration} · {vehicle.makeModel}</option>)}</select><button className="secondary compact" onClick={() => { setEditing(null); setForm(empty); setShowVehicleForm(true); setShowSettings(false) }}>＋ Add</button></div><span className="plan-chip">{planName} PLAN</span></section>
    {isAdmin && adminChecked && showAdmin && <div id="admin-control-centre"><AdminPanel user={user} onClose={() => setShowAdmin(false)} /></div>}
    {showSettings && <section className="settings-panel"><div className="settings-heading"><div><p className="eyebrow">PREFERENCES & ACCOUNT</p><h2>Settings</h2></div><button className="secondary compact" onClick={() => setShowSettings(false)}>Close</button></div><div className="settings-account"><strong>{user.displayName || 'ParkMate account'}</strong><span>{user.email}</span><button className="secondary compact" onClick={() => signOut(auth)}>Sign out</button></div><div className="settings-group beta-program-summary"><p className="eyebrow">BETA PROGRAM · EARLY ACCESS</p><h3>ParkMate QR Beta</h3><p className="muted">You are using an actively developed beta. Core vehicle and QR tools are available; notification delivery, Bluetooth automation and optional AI features are still being validated across devices.</p><p><strong>Available:</strong> vehicle garage, public QR pages, owner-controlled contact options, visitor chat and reports, parking history, themes, road-safety guidance and account settings.</p><p><strong>Beta / device-dependent:</strong> instant push alerts require network access and notification permission; Bluetooth parking requires a paired car device, location permission and battery settings; local AI requires an optional model download.</p><p><strong>Known validation:</strong> email notifications are not yet confirmed for all accounts. Do not rely on beta notifications or guidance for emergencies or safety-critical decisions.</p><small className="muted">Developer: ParkMate Team · Channel: Beta · Updates are optional and never installed without your confirmation. Use Feedback & Bug Reports below to share issues.</small></div><div className="settings-group"><h3>Appearance</h3><div className="theme-options">{[['essential','Essential','FREE · Flat, crisp and shadow-free'],['glass','Glass','PRO · iOS liquid-glass layers and floating pill navigation'],['aurora','Aurora','PRO · Ambient colour, luminous depth and soft transitions'],['obsidian','Obsidian','PRO · Deep black surfaces, sharp contrast and precision layout'],['flow','Flow','PRO · One UI-inspired spacious hierarchy and bottom reach'],['ember','Ember','PRO · Warm editorial surfaces and copper accents']].map(([id,label,description]) => <button key={id} type="button" title={description} aria-pressed={theme === id} className={theme === id ? 'theme-option active' : 'theme-option'} onClick={() => { if (id !== 'essential' && !hasPremiumFeature('personalization', subscription, featureFlags, featureOverrides)) { setNotice('All five premium appearance collections are available with an active ParkMate Pro membership.'); return } setNotice(''); setTheme(id) }}>{label}{id !== 'essential' ? ' · PRO' : ' · FREE'}</button>)}</div></div><div className="settings-group"><h3>Subscription & payments</h3><PremiumCenter uid={user.uid} email={user.email ?? ''} /></div><BetaFeedbackForm user={user} /></section>}
    <section className="hero"><div><p className="eyebrow">YOUR PARKMATE SPACE</p><h1>Parking made<br /><span>more thoughtful.</span></h1><p className="muted">Your vehicles, QR access and visitor alerts — all in one secure dashboard.</p><div className="hero-meta"><span><i /> PRIVATE BY DESIGN</span><span>•</span><span>SMART PARKING</span></div></div><div className="hero-art"><span>🚘</span><small>YOUR GARAGE</small></div></section>
    <section className={`membership-highlight membership-${activeSubscription ? planName.toLowerCase() : 'free'}`} aria-label="Current membership plan">
      <div className="membership-copy"><p className="eyebrow">YOUR MEMBERSHIP</p><h2>{activeSubscription ? `${planName} MEMBER` : 'FREE PLAN'}</h2><p>{activeSubscription ? `Active until ${planExpiryLabel}` : 'You are currently using the Free plan.'}</p></div>
      <div className="membership-actions"><span className="membership-badge">{activeSubscription ? `${planName} PLAN` : 'FREE MEMBER'}</span>{(!activeSubscription || planName !== 'PRO') && <button type="button" className="secondary compact" onClick={() => setShowSettings(true)}>Explore plans</button>}</div>
    </section>
    {error && <p className="error global-message">{error}</p>}{notice && <p className="success global-message">{notice}</p>}
    {showNotifications && <NotificationCenter uid={user.uid} />}
    <ChatInbox uid={user.uid} vehicles={selectedVehicle ? [selectedVehicle] : []} />
    <AIGuardian vehicle={selectedVehicle} uid={user?.uid ?? ''} />
    <RoadSafetyHub />
    <CommunityRoadHazards uid={user.uid} />
    <section className="dashboard-overview">
      <div className="dashboard-section-title"><div><p className="eyebrow">OVERVIEW</p><h2>Your garage at a glance</h2></div><span>LIVE ACCOUNT</span></div>
      <div className="dashboard-stats">
        <article className="stat-card"><span className="stat-icon">🚘</span><div><small>REGISTERED VEHICLES</small><strong>{vehicles.length}</strong></div><span className="stat-caption">In your garage</span></article>
        <article className="stat-card"><span className="stat-icon">⌗</span><div><small>ACTIVE QR CODES</small><strong>{vehicles.filter(v => v.qrToken && !v.qrDisabled).length}</strong></div><span className="stat-caption">Ready to scan</span></article>
        <article className="stat-card"><span className="stat-icon">↗</span><div><small>PARKING ALERTS</small><strong>{Object.values(reports).reduce((sum, items) => sum + items.length, 0)}</strong></div><span className="stat-caption">Visitor messages</span></article>
      </div>
    </section>
    <section className={`content-grid ${showVehicleForm ? 'form-open' : 'garage-only'}`}>
      {showVehicleForm && <div className="panel form-panel" ref={vehicleFormRef}><div className="panel-heading"><div><p className="eyebrow">VEHICLE PROFILE</p><h2>{editing ? 'Edit vehicle' : 'Add a vehicle'}</h2></div><button type="button" className="form-close" aria-label="Close vehicle form" onClick={() => { setShowVehicleForm(false); setEditing(null); setForm(empty); setError('') }}>×</button></div>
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
        {vehicles.length === 0 ? <div className="empty-state"><div className="empty-icon">＋</div><h3>Your garage is waiting</h3><p>Your vehicle list will appear here once you add one.</p><button className="add-vehicle-trigger empty-add" onClick={() => { setEditing(null); setForm(empty); setShowVehicleForm(true) }}>＋ Add your first vehicle</button></div> : <div className="vehicle-list">{(selectedVehicle ? [selectedVehicle] : []).map(v => <article className="vehicle-card" key={v.id}><div className="vehicle-icon">{v.type === 'Car' ? '🚘' : v.type === 'Bike' ? '🏍️' : v.type === 'Scooter' ? '🛵' : '🚗'}</div><div className="vehicle-info"><span className="plate">{v.registration}</span><h3>{v.makeModel}</h3><p>{v.type}{v.color ? ' · ' + v.color : ''}</p></div><div className="card-actions"><button className="secondary compact" onClick={() => startEdit(v)}>Edit</button><button className="secondary compact" disabled={busy} onClick={() => generateQR(v)}>{v.qrToken ? (v.qrDisabled ? 'Enable QR' : 'View QR') : 'Generate QR'}</button><button className="danger compact" onClick={() => deleteVehicle(v)}>Delete</button></div><details className="contact-manager">
            <summary className="contact-manager-summary"><span><b>Contact sharing</b><small>Manage phone number and visitor actions</small></span><span className={(contactDrafts[v.id]?.call || contactDrafts[v.id]?.sms || contactDrafts[v.id]?.whatsapp) ? 'sharing-status active' : 'sharing-status'}>{(contactDrafts[v.id]?.call || contactDrafts[v.id]?.sms || contactDrafts[v.id]?.whatsapp) ? 'Sharing on' : 'Private'}</span></summary>
            <div className="contact-manager-content">
              <input aria-label="Contact phone number" type="tel" value={contactDrafts[v.id]?.phone ?? v.contactPhone ?? ''} onChange={e => setContactDrafts(old => ({...old, [v.id]: {...(old[v.id] ?? {phone: v.contactPhone ?? '', phoneVisible: false, call: false, sms: false, whatsapp: false}), phone:e.target.value}}))} placeholder="Contact number (e.g. +91 98765 43210)" />
              <div className="contact-manager-toggles">
                <label className="privacy-toggle"><input type="checkbox" checked={!!contactDrafts[v.id]?.phoneVisible} onChange={e => setContactDrafts(old => ({...old, [v.id]: {...(old[v.id] ?? {phone: v.contactPhone ?? '', phoneVisible: false, call: false, sms: false, whatsapp: false}), phoneVisible:e.target.checked}}))} /> Show number</label>
                <label className="privacy-toggle"><input type="checkbox" checked={!!contactDrafts[v.id]?.call} onChange={e => setContactDrafts(old => ({...old, [v.id]: {...(old[v.id] ?? {phone: v.contactPhone ?? '', call: false, sms: false, whatsapp: false}), call:e.target.checked}}))} /> Call</label>
                <label className="privacy-toggle"><input type="checkbox" checked={!!contactDrafts[v.id]?.sms} onChange={e => setContactDrafts(old => ({...old, [v.id]: {...(old[v.id] ?? {phone: v.contactPhone ?? '', call: false, sms: false, whatsapp: false}), sms:e.target.checked}}))} /> Text</label>
                <label className="privacy-toggle"><input type="checkbox" checked={!!contactDrafts[v.id]?.whatsapp} onChange={e => setContactDrafts(old => ({...old, [v.id]: {...(old[v.id] ?? {phone: v.contactPhone ?? '', call: false, sms: false, whatsapp: false}), whatsapp:e.target.checked}}))} /> WhatsApp</label>
              </div>
              <button className="secondary compact" disabled={busy} onClick={() => saveContactSettings(v)}>Save contact settings</button>
            </div>
          </details>{v.qrToken && <div className="qr-actions">{!v.qrDisabled && <button className="secondary compact" disabled={busy} onClick={() => disableQR(v)}>Disable QR</button>}</div>}
          {v.qrToken && <div className="report-list"><b>Parking alerts ({reports[v.id]?.length ?? 0})</b>{(reports[v.id] ?? []).length === 0 ? <p>No visitor alerts yet.</p> : reports[v.id].map(r => <div className="report-item" key={r.id}><strong>{r.category}</strong><p>{r.message}</p><small>{new Date(r.createdAt).toLocaleString()}</small></div>)}</div>}
          <section className="parking-location-panel">
            <div className="parking-location-heading"><div><b>Parking location</b><small>Private to your account · never shown on QR</small></div><span>📍</span></div>
            <button className="secondary compact parking-save-button" disabled={busy} onClick={() => captureParkingLocation(v)}>{busy ? 'Please wait…' : '◎ Save current location'}</button>
            {(parkingHistory[v.id] ?? []).length === 0 ? <p className="parking-empty">No saved parking locations yet.</p> : <div className="parking-history-list">{(parkingHistory[v.id] ?? []).slice(0, subscription?.active && (subscription.expiresAt ?? 0) > Date.now() ? 10 : 3).map((item, index) => <div className="parking-history-item" key={item.id}><div><strong>{index === 0 ? 'Latest location' : 'Saved location'}</strong><small>{new Date(item.createdAt).toLocaleString()} · GPS accuracy ±{item.accuracy} m</small><small>{item.latitude.toFixed(6)}, {item.longitude.toFixed(6)}</small></div><div className="parking-location-actions"><a href={`https://www.google.com/maps?q=${item.latitude},${item.longitude}`} target="_blank" rel="noreferrer">View map ↗</a><button type="button" className="danger compact" disabled={busy} onClick={() => deleteSavedParkingLocation(v, item)}>Delete</button></div></div>)}</div>}
          </section>
        </article>)}</div>}
        <div className="privacy-note"><span>🔒</span><p><b>Privacy first</b><br />The visitor QR page shows only your vehicle details. Your email, phone number, private notes and live location stay hidden.</p></div>
      </div>
    </section>
    {selectedQR && <div className="modal-backdrop" role="presentation" onClick={() => setSelectedQR(null)}><section className="qr-modal qr-modal-premium" role="dialog" aria-modal="true" aria-label="Windshield QR sticker" onClick={e => e.stopPropagation()}><button className="modal-close secondary compact" onClick={() => setSelectedQR(null)}>Close</button><p className="eyebrow">WINDSHIELD QR DECAL</p><h2>{selectedQR.registration}</h2><div className="qr-poster-print">
        <div className="poster-brand"><span className="poster-mark">P</span><div><b>ParkMate</b><small>WINDSHIELD PARKING QR</small></div></div>
        <div className="poster-vehicle"><strong>{selectedQR.registration}</strong><span>{selectedQR.makeModel || selectedQR.type}</span></div>
        <div className="qr-paper"><QRCodeCanvas ref={qrCanvas} value={qrUrl} size={600} level="H" includeMargin /></div>
        <div className="poster-scan"><b>SCAN FOR PARKING HELP</b><span>Contact the vehicle owner</span></div>
        <div className="poster-footer"><span>PRIVATE BY DESIGN</span><span>PARKMATE QR</span></div>
      </div><p className="muted qr-hint">Compact 3.5 × 3.5 inch square decal — similar to a windshield PUC sticker. Print on adhesive sticker paper at 100% scale.</p><div className="qr-modal-actions"><button onClick={printSticker}>Print sticker</button><button className="secondary" onClick={sharePoster}>Share sticker</button><button className="secondary" onClick={downloadPoster}>Download sticker</button></div><button className="qr-link-copy" onClick={() => { navigator.clipboard.writeText(qrUrl).then(() => setNotice('QR page link copied.')); }}>Copy QR page link</button><p className="privacy-foot">Only public vehicle details appear on this sticker. Private notes and parking history are never printed.</p></section></div>}
    <section className="qr-analytics-panel"><div className="dashboard-section-title"><div><p className="eyebrow">QR PERFORMANCE · LAST 30 DAYS</p><h2>QR Analytics</h2></div><span>{hasPremiumFeature('qrAnalytics', subscription, featureFlags, featureOverrides) ? 'PREMIUM' : 'LOCKED'}</span></div>{hasPremiumFeature('qrAnalytics', subscription, featureFlags, featureOverrides) ? (() => { const events = selectedVehicle ? (qrAnalytics[selectedVehicle.id] ?? []) : []; const count = (type: QrAnalyticsEvent['eventType']) => events.filter(event => event.eventType === type).length; return <div className="dashboard-stats"><article className="stat-card"><span className="stat-icon">⌗</span><div><small>QR PAGE VISITS</small><strong>{count('page_view')}</strong></div><span className="stat-caption">Last 30 days</span></article><article className="stat-card"><span className="stat-icon">☎</span><div><small>CALL CLICKS</small><strong>{count('call_click')}</strong></div></article><article className="stat-card"><span className="stat-icon">✉</span><div><small>SMS CLICKS</small><strong>{count('sms_click')}</strong></div></article><article className="stat-card"><span className="stat-icon">◉</span><div><small>WHATSAPP CLICKS</small><strong>{count('whatsapp_click')}</strong></div></article></div> })() : <p className="muted">QR Analytics is included with an active Pro subscription. Visitor identity and phone details are not collected.</p>}</section>
    {selectedVehicle && hasPremiumFeature('vehicleCare', subscription, featureFlags, featureOverrides) && <VehicleCare uid={user.uid} vehicle={selectedVehicle} />}
    {selectedVehicle && !hasPremiumFeature('vehicleCare', subscription, featureFlags, featureOverrides) && <section className="care-locked"><p className="eyebrow">PRO FEATURE</p><h2>Vehicle Care & Reminders</h2><p>Track RC, Insurance, PUC expiry dates and service history in one private dashboard.</p><span>Included with Pro · ₹30 / month</span></section>}
    <nav className="dashboard-nav" aria-label="Main navigation"><button className={!showSettings && !showNotifications && !showAdmin ? "active" : ""} onClick={() => { setShowSettings(false); setShowNotifications(false); setShowAdmin(false) }}>⌂ <span>Home</span></button><button onClick={() => { setShowSettings(false); setShowNotifications(false); setShowAdmin(false); document.querySelector(".vehicle-section")?.scrollIntoView({behavior:"smooth"}) }}>🚘 <span>Vehicle</span></button><button className={showNotifications ? "active" : ""} onClick={() => { setShowSettings(false); setShowAdmin(false); setShowNotifications(value => !value) }}>♢ <span>Notifications</span></button><button onClick={() => { setShowSettings(false); setShowNotifications(false); setShowAdmin(false); document.querySelector(".road-safety-hub")?.scrollIntoView({behavior:"smooth"}) }}>🛡 <span>Safety</span></button>{isAdmin && adminChecked && <button className={showAdmin ? "active" : ""} onClick={() => { setShowSettings(false); setShowNotifications(false); setShowAdmin(value => !value); window.setTimeout(() => document.getElementById("admin-control-centre")?.scrollIntoView({behavior:"smooth",block:"start"}), 0) }}>⚙ <span>Admin</span></button>}<button className={showSettings ? "active" : ""} onClick={() => { setShowNotifications(false); setShowAdmin(false); setShowSettings(true) }}>⚙ <span>Settings</span></button></nav>
    <footer>ParkMate QR <span>Phase 3 · Private parking locations</span></footer>
  </main>
}
