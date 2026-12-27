import { useEffect, useMemo, useState, type FormEvent } from 'react'
import { addDoc, collection, limit, onSnapshot, orderBy, query } from 'firebase/firestore'
import CommunityHazardMap from './CommunityHazardMap'
import { db } from './firebase'

type Hazard = { id: string; category: string; details: string; latitude: number; longitude: number; createdAt: number; status: 'open' | 'resolved' }

const categories = ['Pothole', 'Waterlogging', 'Accident risk', 'Road damage', 'Streetlight issue', 'Other']

export default function CommunityRoadHazards({ uid }: { uid: string }) {
  const [items, setItems] = useState<Hazard[]>([])
  const [category, setCategory] = useState(categories[0])
  const [filterCategory, setFilterCategory] = useState('All types')
  const [filterStatus, setFilterStatus] = useState('open')
  const [details, setDetails] = useState('')
  const [location, setLocation] = useState<{ latitude: number; longitude: number; accuracy: number } | null>(null)
  const [busy, setBusy] = useState(false)
  const [note, setNote] = useState('')

  useEffect(() => onSnapshot(query(collection(db, 'communityRoadHazards'), orderBy('createdAt', 'desc'), limit(50)),
    snapshot => setItems(snapshot.docs.map(d => ({ id: d.id, ...d.data() } as Hazard))),
    () => setNote('Could not load community reports. Please try again later.')), [])

  const visibleItems = useMemo(() => items.filter(item =>
    (filterCategory === 'All types' || item.category === filterCategory) &&
    (filterStatus === 'all' || item.status === filterStatus)
  ), [items, filterCategory, filterStatus])

  function captureLocation() {
    setNote('')
    if (!navigator.geolocation) { setNote('Location is not supported on this device.'); return }
    navigator.geolocation.getCurrentPosition(
      p => { setLocation({ latitude: p.coords.latitude, longitude: p.coords.longitude, accuracy: p.coords.accuracy }); setNote('Location captured. Review before submitting.') },
      () => setNote('Location permission was denied or unavailable. Enable it and try again.'),
      { enableHighAccuracy: true, timeout: 12000, maximumAge: 60000 }
    )
  }

  async function submit(e: FormEvent) {
    e.preventDefault()
    if (!uid || !location || !details.trim()) return
    setBusy(true); setNote('')
    try {
      await addDoc(collection(db, 'communityRoadHazards'), {
        category, details: details.trim().slice(0, 300),
        latitude: location.latitude, longitude: location.longitude, accuracy: Math.round(location.accuracy),
        uid, status: 'open', createdAt: Date.now()
      })
      setDetails(''); setLocation(null); setNote('Report shared with the ParkMate community. Please stay safe.')
    } catch {
      setNote('Report could not be submitted. Check your connection and try again.')
    } finally { setBusy(false) }
  }

  return <section className="road-safety-hub community-hazards">
    <div className="road-hub-section-heading"><div><p className="eyebrow">COMMUNITY SAFETY NETWORK</p><h3>Road hazard reports</h3><p>Share potholes, waterlogging and other road risks with nearby ParkMate users.</p></div><span>{visibleItems.length} SHOWN / {items.length} RECENT</span></div>
    <form className="care-form" onSubmit={submit}>
      <label>Hazard type<select value={category} onChange={e => setCategory(e.target.value)}>{categories.map(c => <option key={c}>{c}</option>)}</select></label>
      <label>What should drivers know?<input value={details} maxLength={300} onChange={e => setDetails(e.target.value)} placeholder="e.g. Deep pothole near the left lane" required /></label>
      <button type="button" onClick={captureLocation}>Use current location</button>
      <small>{location ? 'Location ready · accuracy about '+Math.round(location.accuracy)+' m' : 'Location is only attached when you choose to capture it.'}</small>
      <button type="submit" disabled={!location || !details.trim() || busy}>{busy ? 'Sharing…' : 'Share hazard report'}</button>
    </form>
    {note && <p className="ai-guardian-disclaimer" role="status">{note}</p>}
    <CommunityHazardMap items={visibleItems} />
    <div className="community-hazard-filters" aria-label="Filter road hazard reports">
      <label>Hazard type
        <select value={filterCategory} onChange={e => setFilterCategory(e.target.value)}>
          <option>All types</option>{categories.map(c => <option key={c}>{c}</option>)}
        </select>
      </label>
      <label>Report status
        <select value={filterStatus} onChange={e => setFilterStatus(e.target.value)}>
          <option value="open">Open reports</option><option value="resolved">Resolved reports</option><option value="all">All reports</option>
        </select>
      </label>
    </div>
    <div className="road-hub-grid">{visibleItems.map(item => <article className="road-hub-card" key={item.id}><p className="eyebrow">{item.category} · {item.status.toUpperCase()}</p><p>{item.details}</p><small>{new Date(item.createdAt).toLocaleString()} · Approx. location shared</small><a className="road-hub-link" href={'https://www.google.com/maps?q='+item.latitude+','+item.longitude} target="_blank" rel="noreferrer">Open location ↗</a></article>)}{!visibleItems.length && <p className="ai-guardian-disclaimer">No reports match these filters. Try another category or status.</p>}</div>
    <p className="road-hub-disclaimer">Do not use this feed while driving. Reports are community-submitted and may be inaccurate or outdated; verify conditions safely and follow authorities. Exact coordinates are visible to signed-in ParkMate users.</p>
  </section>
}
