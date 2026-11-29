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
    setSending(true)
    setError('')
    try {
      await submitParkingReport(token, category, message)
      setSent(true)
      setMessage('')
    } catch {
      setError('Your report could not be sent. Please try again.')
    } finally {
      setSending(false)
    }
  }

  return <main className="public-shell">
    <section className="visitor-layout">
      <header className="visitor-header">
        <a className="visitor-brand" href="/" aria-label="ParkMate QR home">
          <span className="visitor-brand-mark">P</span>
          <span>ParkMate<span className="visitor-brand-accent"> QR</span></span>
        </a>
        <span className="visitor-secure"><span className="secure-dot" /> SECURE VEHICLE PAGE</span>
      </header>

      {loading ? <section className="visitor-state-card">
        <div className="visitor-loader" />
        <h1>Loading vehicle details</h1>
        <p>Just a moment while we securely retrieve the information.</p>
      </section> : !vehicle ? <section className="visitor-state-card">
        <div className="visitor-state-icon">!</div>
        <p className="visitor-kicker">PARKMATE QR</p>
        <h1>QR not found</h1>
        <p>This QR may be invalid or may no longer be active. Please contact the vehicle owner directly if needed.</p>
      </section> : <>
        <section className="visitor-intro">
          <div>
            <p className="visitor-kicker">A QUICK WAY TO CONNECT</p>
            <h1>Let’s keep<br /><span>things moving.</span></h1>
            <p className="visitor-intro-copy">Need to reach the owner? Choose a contact option or send a private parking alert.</p>
          </div>
          <div className="visitor-hero-art" aria-hidden="true"><span>✳</span><div>🚘</div></div>
        </section>

        <section className="visitor-vehicle-card">
          <div className="visitor-vehicle-top">
            <span className="visitor-section-label">VEHICLE IDENTIFICATION</span>
            <span className="visitor-verified"><span>✓</span> QR verified</span>
          </div>
          <div className="visitor-vehicle-main">
            <div className="visitor-car-icon">🚘</div>
            <div className="visitor-vehicle-copy">
              <span className="visitor-plate">{vehicle.registration}</span>
              <h2>{vehicle.makeModel}</h2>
              <p>{vehicle.type}{vehicle.color ? <><span className="visitor-meta-dot">·</span>{vehicle.color}</> : null}</p>
            </div>
          </div>
        </section>

        {vehicle.contactPhone && <section className="visitor-contact-section">
          <div className="visitor-section-heading">
            <div><p className="visitor-kicker">DIRECT CONTACT</p><h2>Reach the owner</h2></div>
            <span className="visitor-private-tag">Owner enabled</span>
          </div>
          <div className="visitor-contact-grid">
            {(vehicle.showCall ?? true) && <a className="visitor-contact-card call" href={`tel:${vehicle.contactPhone}`}>
              <span className="visitor-action-icon">☎</span><span><b>Call owner</b><small>Speak directly</small></span><span className="visitor-action-arrow">↗</span>
            </a>}
            {(vehicle.showSms ?? true) && <a className="visitor-contact-card text" href={`sms:${vehicle.contactPhone}`}>
              <span className="visitor-action-icon">✉</span><span><b>Send a text</b><small>Message by SMS</small></span><span className="visitor-action-arrow">↗</span>
            </a>}
            {(vehicle.showWhatsApp ?? true) && <a className="visitor-contact-card whatsapp" href={`https://wa.me/${vehicle.contactPhone.replace(/\\D/g, '')}`} target="_blank" rel="noreferrer">
              <span className="visitor-action-icon">◉</span><span><b>WhatsApp</b><small>Chat with the owner</small></span><span className="visitor-action-arrow">↗</span>
            </a>}
          </div>
        </section>}

        <section className="visitor-report-card">
          {sent ? <div className="visitor-success-state">
            <div className="visitor-success-icon">✓</div>
            <p className="visitor-kicker">MESSAGE DELIVERED</p>
            <h2>Thanks for letting them know.</h2>
            <p>Your parking alert has been securely shared with the vehicle owner.</p>
            <button className="visitor-secondary-button" onClick={() => setSent(false)}>Send another alert</button>
          </div> : <>
            <div className="visitor-report-heading">
              <div className="visitor-report-icon">↗</div>
              <div><p className="visitor-kicker">PARKING ASSIST</p><h2>Send a parking alert</h2><p>Share a quick note with the owner. No account needed.</p></div>
            </div>
            <form onSubmit={report} className="visitor-form">
              <label>What’s happening?
                <select value={category} onChange={e => setCategory(e.target.value)}>
                  <option>Please move your vehicle</option>
                  <option>Vehicle lights are on</option>
                  <option>Vehicle may be damaged</option>
                  <option>Other parking issue</option>
                </select>
              </label>
              <label>Your message
                <textarea rows={4} maxLength={500} value={message} onChange={e => setMessage(e.target.value)} placeholder="Write a short message for the vehicle owner…" required />
                <span className="visitor-char-count">{message.length}/500</span>
              </label>
              {error && <p className="error">{error}</p>}
              <button className="visitor-submit-button" disabled={sending}>{sending ? 'Sending securely…' : 'Send parking alert'} <span>→</span></button>
            </form>
          </>}
        </section>
      </>}

      <footer className="visitor-footer">
        <div className="visitor-footer-brand"><span className="visitor-footer-mark">P</span><span>ParkMate QR</span></div>
        <p><span>🔒</span> Your privacy matters. Contact details are shown only when the owner chooses to share them.</p>
        <small>SMARTER PARKING. BETTER TOGETHER.</small>
      </footer>
    </section>
  </main>
}
