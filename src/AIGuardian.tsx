import { useEffect, useMemo, useState, type FormEvent } from 'react'
import type { Vehicle } from './types'
import { watchCareDocs, watchServiceEntries, type CareDoc, type ServiceEntry } from './vehicleCareService'

type Props = { vehicle: Vehicle | null; uid: string }

function answerQuestion(question: string, vehicle: Vehicle, docs: CareDoc[], services: ServiceEntry[]) {
  const q = question.toLowerCase()
  const today = new Date()
  const dateLabel = (value: string) => new Date(value + 'T00:00:00').toLocaleDateString()
  if (/insurance|puc|rc|registration|expiry|expire|valid/.test(q)) {
    const matching = docs.filter(d => !q.includes('insurance') || d.type === 'Insurance')
      .filter(d => !q.includes('puc') || d.type === 'PUC')
      .filter(d => !/\brc\b/.test(q) || d.type === 'RC')
    if (!matching.length) return 'I could not find matching RC, Insurance or PUC records for this vehicle yet. Add them in Vehicle Care to get expiry guidance.'
    return matching.map(d => {
      const days = Math.ceil((new Date(d.expiryDate + 'T23:59:59').getTime() - today.getTime()) / 86400000)
      return `${d.type}: ${dateLabel(d.expiryDate)} — ${days < 0 ? `expired ${Math.abs(days)} day(s) ago` : days === 0 ? 'expires today' : `${days} day(s) remaining`}.`
    }).join('\n')
  }
  if (/service|maintenance|oil|odometer|km|kilomet|last/.test(q)) {
    if (!services.length) return 'No service history is saved yet. Add your last service date, odometer reading and work details in Vehicle Care; I can then summarise the history.'
    const latest = services[0]
    return `Latest saved service: ${dateLabel(latest.date)}, odometer ${latest.odometer.toLocaleString()} km. Work noted: ${latest.details || 'No details recorded.'}${latest.nextDate ? ` Next service date: ${dateLabel(latest.nextDate)}.` : ''}${latest.nextOdometer ? ` Next service target: ${latest.nextOdometer.toLocaleString()} km.` : ''} This is based only on your saved records; follow the manufacturer's schedule for exact intervals.`
  }
  if (/vehicle|car|model|registration|number|gaadi/.test(q)) return `Your selected vehicle is ${vehicle.makeModel} (${vehicle.registration}), type ${vehicle.type}.`
  return `I can currently help with your saved vehicle profile, RC/Insurance/PUC expiry dates and service history. Try asking “When does my insurance expire?” or “Show my last service”. I use saved ParkMate records only; I do not yet connect to live vehicle diagnostics or a generative AI service.`
}

export default function AIGuardian({ vehicle, uid }: Props) {
  const [docs, setDocs] = useState<CareDoc[]>([])
  const [services, setServices] = useState<ServiceEntry[]>([])
  const [question, setQuestion] = useState('')
  const [messages, setMessages] = useState<{ role: 'user' | 'assistant'; text: string }[]>([])
  const [loading, setLoading] = useState(false)

  useEffect(() => {
    setDocs([]); setServices([])
    if (!uid || !vehicle?.id) return
    const stopDocs = watchCareDocs(uid, vehicle.id, setDocs, () => setDocs([]))
    const stopServices = watchServiceEntries(uid, vehicle.id, setServices, () => setServices([]))
    return () => { stopDocs(); stopServices() }
  }, [uid, vehicle?.id])

  const expirySummary = useMemo(() => docs.map(doc => {
    const days = Math.ceil((new Date(doc.expiryDate + 'T23:59:59').getTime() - Date.now()) / 86400000)
    return { type: doc.type, days }
  }), [docs])

  function ask(e: FormEvent) {
    e.preventDefault()
    const text = question.trim()
    if (!text || !vehicle) return
    setLoading(true)
    const reply = answerQuestion(text, vehicle, docs, services)
    setMessages(old => [...old, { role: 'user', text }, { role: 'assistant', text: reply }])
    setQuestion('')
    setLoading(false)
  }

  const modules = [
    { icon: '✦', title: 'AI Copilot', detail: 'Ask about your saved vehicle and care records.', status: 'Available' },
    { icon: '⌁', title: 'Predictive Maintenance', detail: 'Maintenance estimates from mileage and service history.', status: 'Next phase' },
    { icon: '◈', title: 'AI Damage Inspector', detail: 'Review photos for visible damage indicators.', status: 'Planned' },
    { icon: '🎙', title: 'Voice Assistant', detail: 'Hindi and English voice interaction.', status: 'Planned' },
    { icon: '▤', title: 'Vehicle Life Timeline', detail: 'Ownership, service and repair events together.', status: 'Planned' },
    { icon: '⌖', title: 'Community Road Hazards', detail: 'View and report potholes and road hazards.', status: 'Planned' },
  ]

  return <section className="ai-guardian" aria-labelledby="ai-guardian-title">
    <div className="ai-guardian-hero">
      <div><p className="eyebrow">PARKMATE INTELLIGENCE</p><h2 id="ai-guardian-title">AI Vehicle Guardian</h2><p>Your private vehicle assistant for care, safety and useful insights.</p></div>
      <span className="ai-guardian-mark" aria-hidden="true">✦</span>
    </div>
    <div className="ai-guardian-context"><span>ACTIVE VEHICLE</span><strong>{vehicle ? vehicle.makeModel : 'No vehicle selected'}</strong><small>{vehicle ? vehicle.registration : 'Add a vehicle to unlock vehicle-specific insights.'}</small></div>
    {vehicle && <div className="ai-guardian-copilot">
      <div className="ai-guardian-section-heading"><div><p className="eyebrow">RECORD-AWARE ASSISTANT</p><h3>Ask your vehicle copilot</h3></div><span>{docs.length + services.length} saved records</span></div>
      <div className="ai-guardian-records">{expirySummary.length ? expirySummary.map((item, i) => <span key={item.type + i}>{item.type}: {item.days < 0 ? 'Expired' : item.days <= 30 ? 'Due soon' : 'Valid'}</span>) : <span>No document expiry records added</span>}<span>{services.length} service record(s)</span></div>
      <div className="ai-guardian-chat" aria-live="polite">
        {!messages.length && <p>Try: “When does my insurance expire?” or “Show my last service”.</p>}
        {messages.map((message, i) => <div className={'ai-guardian-message ' + message.role} key={i}><small>{message.role === 'user' ? 'YOU' : 'COPILOT'}</small><p>{message.text}</p></div>)}
      </div>
      <form className="ai-guardian-ask" onSubmit={ask}><input value={question} onChange={e => setQuestion(e.target.value)} placeholder="Ask about your vehicle records…" aria-label="Ask your vehicle copilot" /><button type="submit" disabled={!question.trim() || loading}>Ask</button></form>
      <small className="ai-guardian-disclaimer">Uses your saved ParkMate records with local guided logic. Not a live diagnostic tool or generative AI; always follow your vehicle manufacturer's maintenance schedule.</small>
    </div>}
    <div className="ai-guardian-grid">{modules.map((item, index) => <article className="ai-guardian-module" key={item.title}><span className="ai-guardian-module-icon">{item.icon}</span><div><small>0{index + 1} · {item.status.toUpperCase()}</small><h3>{item.title}</h3><p>{item.detail}</p></div></article>)}</div>
    <p className="ai-guardian-privacy">🔒 Private vehicle records stay inside the signed-in experience and are not shown on the public QR page.</p>
  </section>
}
