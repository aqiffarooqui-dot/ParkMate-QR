import { useEffect, useState, type FormEvent } from 'react'
import { getPublicVehicle, submitParkingReport } from './vehicleService'

type PublicVehicleData = {
  registration: string
  type: string
  makeModel: string
  color?: string
  contactPhone?: string
  showCall?: boolean
  showSms?: boolean
  showWhatsApp?: boolean
}

export default function PublicVehicle({ token }: { token: string }) {
  const [vehicle, setVehicle] = useState<PublicVehicleData | null>(null)
  const [loading, setLoading] = useState(true)
  const [category, setCategory] = useState('Please move your vehicle')
  const [message, setMessage] = useState('')
  const [sending, setSending] = useState(false)
  const [sent, setSent] = useState(false)
  const [error, setError] = useState('')

  useEffect(() => {
    getPublicVehicle(token).then(data => setVehicle(data)).catch(() => setError('Could not load this vehicle. Please try again.')).finally(() => setLoading(false))
  }, [token])

  async function report(e: FormEvent) {
    e.preventDefault()
    if (!message.trim()) return
    setSending(true); setError('')
    try {
      await submitParkingReport(token, category, message)
      setSent(true); setMessage('')
    } catch {
      setError('Your report could not be sent. Please try again.')
    } finally { setSending(false) }
  }

  return <main className="public-shell">
    <section className="public-card">
      <div className="brand-mark">P</div>
      <p className="eyebrow">PARKMATE QR · VISITOR PAGE</p>
      {loading ? <p className="muted">Loading vehicle details…</p> : !vehicle ? <><h1>QR not found</h1><p className="muted">This QR may be invalid or no longer active.</p></> : <>
        <h1>Need to reach the <span>vehicle owner?</span></h1>
        {vehicle.contactPhone && <div className="contact-actions">
          {(vehicle.showCall ?? true) && <a className="button-link" href={`tel:${vehicle.contactPhone}`}>Call owner</a>}
          {(vehicle.showSms ?? true) && <a className="button-link" href={`sms:${vehicle.contactPhone}`}>Text owner</a>}
          {(vehicle.showWhatsApp ?? true) && <a className="button-link whatsapp-link" href={`https://wa.me/${vehicle.contactPhone.replace(/\\D/g, '')}`} target="_blank" rel="noreferrer">WhatsApp</a>}
        </div>}
        <div className="public-vehicle">
          <span className="plate">{vehicle.registration}</span>
          <h2>{vehicle.makeModel}</h2>
          <p>{vehicle.type}{vehicle.color ? ' · ' + vehicle.color : ''}</p>
        </div>
        {sent ? <div className="success-panel"><h2>Report sent</h2><p>Your parking message has been shared with the vehicle owner. Thank you.</p><button onClick={() => setSent(false)}>Send another report</button></div> : <form onSubmit={report} className="stack">
          <label>Reason<select value={category} onChange={e => setCategory(e.target.value)}><option>Please move your vehicle</option><option>Vehicle lights are on</option><option>Vehicle may be damaged</option><option>Other parking issue</option></select></label>
          <label>Message<textarea rows={4} maxLength={500} value={message} onChange={e => setMessage(e.target.value)} placeholder="Write a short message for the owner…" required /></label>
          {error && <p className="error">{error}</p>}
          <button disabled={sending}>{sending ? 'Sending…' : 'Send parking alert'}</button>
        </form>}
        <p className="privacy-foot">Privacy protected · Contact details appear only when the owner chooses to share them.</p>
      </>}
    </section>
  </main>
}