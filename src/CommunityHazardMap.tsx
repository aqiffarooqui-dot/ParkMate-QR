import { useMemo, useState } from 'react'

type Hazard = { id: string; category: string; details: string; latitude: number; longitude: number; createdAt: number; status: 'open' | 'resolved' }

function distanceKm(a: { latitude: number; longitude: number }, b: { latitude: number; longitude: number }) {
  const rad = (n: number) => n * Math.PI / 180
  const dLat = rad(b.latitude - a.latitude)
  const dLon = rad(b.longitude - a.longitude)
  const x = Math.sin(dLat / 2) ** 2 + Math.cos(rad(a.latitude)) * Math.cos(rad(b.latitude)) * Math.sin(dLon / 2) ** 2
  return 6371 * 2 * Math.atan2(Math.sqrt(x), Math.sqrt(1 - x))
}

export default function CommunityHazardMap({ items }: { items: Hazard[] }) {
  const [viewerLocation, setViewerLocation] = useState<{ latitude: number; longitude: number } | null>(null)
  const [selectedId, setSelectedId] = useState('')
  const [radius, setRadius] = useState(25)
  const [note, setNote] = useState('')
  const selected = items.find(item => item.id === selectedId) ?? items[0] ?? null
  const nearby = useMemo((): (Hazard & { distance: number | null })[] => {
    if (!viewerLocation) return items.map(item => ({ ...item, distance: null }))
    return items.map(item => ({ ...item, distance: distanceKm(viewerLocation, item) }))
      .filter(item => item.distance !== null && item.distance <= radius)
      .sort((a, b) => (a.distance ?? 0) - (b.distance ?? 0))
  }, [items, viewerLocation, radius])
  const mapUrl = selected ? (() => {
    const pad = 0.012
    const bbox = [selected.longitude - pad, selected.latitude - pad, selected.longitude + pad, selected.latitude + pad].join('%2C')
    return 'https://www.openstreetmap.org/export/embed.html?bbox=' + bbox + '&layer=mapnik&marker=' + selected.latitude + '%2C' + selected.longitude
  })() : ''

  function locate() {
    setNote('')
    if (!navigator.geolocation) { setNote('Location is not supported on this device.'); return }
    navigator.geolocation.getCurrentPosition(
      p => { setViewerLocation({ latitude: p.coords.latitude, longitude: p.coords.longitude }); setNote('Nearby reports are sorted by distance. Your location stays on this device.') },
      () => setNote('Location permission was denied or unavailable.'),
      { enableHighAccuracy: false, timeout: 10000, maximumAge: 120000 }
    )
  }

  return <section className="community-hazard-map" aria-label="Community road hazard map">
    <div className="road-hub-section-heading"><div><p className="eyebrow">LIVE COMMUNITY VIEW</p><h3>Nearby hazard map</h3><p>Explore reported locations on an OpenStreetMap map. Reports are community-submitted, not verified.</p></div><span>{nearby.length} ON MAP</span></div>
    <div className="hazard-map-toolbar">
      <button type="button" className="secondary compact" onClick={locate}>◎ Find near me</button>
      <label>Search radius<select value={radius} onChange={e => setRadius(Number(e.target.value))} disabled={!viewerLocation}><option value={5}>5 km</option><option value={10}>10 km</option><option value={25}>25 km</option><option value={50}>50 km</option><option value={100}>100 km</option></select></label>
      {viewerLocation && <button type="button" className="secondary compact" onClick={() => { setViewerLocation(null); setNote('Nearby filter cleared.') }}>Clear location</button>}
    </div>
    {note && <p className="ai-guardian-disclaimer" role="status">{note}</p>}
    <div className="hazard-map-layout">
      <div className="hazard-map-list">{nearby.map(item => <button type="button" key={item.id} className={selected?.id === item.id ? 'hazard-map-item active' : 'hazard-map-item'} onClick={() => setSelectedId(item.id)}><strong>{item.category}</strong><span>{item.details}</span><small>{item.status.toUpperCase()} · {viewerLocation ? (item.distance ?? 0).toFixed(1) + ' km away' : new Date(item.createdAt).toLocaleDateString()}</small></button>)}{!nearby.length && <p className="ai-guardian-disclaimer">{viewerLocation ? 'No reports in this radius. Increase the radius to explore more.' : 'No reports available to map yet.'}</p>}</div>
      <div className="hazard-map-frame">{selected ? <iframe title={'Map location for ' + selected.category} src={mapUrl} loading="lazy" referrerPolicy="no-referrer" /> : <p>Select a report to view its location.</p>}</div>
    </div>
    <p className="road-hub-disclaimer">The “Find near me” location is used only in this browser session to sort reports; it is not submitted to ParkMate. Do not interact with the map while driving.</p>
  </section>
}
