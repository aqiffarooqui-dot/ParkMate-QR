import { useEffect, useMemo, useState, type FormEvent, type ChangeEvent } from 'react'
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
  const [damagePhoto, setDamagePhoto] = useState<string>('')
  const [damageName, setDamageName] = useState('')
  const [voiceNote, setVoiceNote] = useState('')

  useEffect(() => {
    setDocs([]); setServices([])
    if (!uid || !vehicle?.id) return
    const stopDocs = watchCareDocs(uid, vehicle.id, setDocs, () => setDocs([]))
    const stopServices = watchServiceEntries(uid, vehicle.id, setServices, () => setServices([]))
    return () => { stopDocs(); stopServices() }
  }, [uid, vehicle?.id])

  const maintenanceForecast = useMemo(() => {
    const ordered = [...services].filter(s => Number.isFinite(s.odometer) && s.odometer >= 0 && Number.isFinite(new Date(s.date).getTime())).sort((a,b) => new Date(a.date).getTime() - new Date(b.date).getTime())
    if (ordered.length < 2) return null
    const first = ordered[0], last = ordered[ordered.length - 1]
    const elapsedDays = (new Date(last.date + 'T00:00:00').getTime() - new Date(first.date + 'T00:00:00').getTime()) / 86400000
    const distance = last.odometer - first.odometer
    if (elapsedDays <= 0 || distance <= 0) return null
    const kmPerDay = distance / elapsedDays
    const target = last.nextOdometer
    const kmRemaining = typeof target === 'number' && target > last.odometer ? target - last.odometer : null
    const estimatedDays = kmRemaining === null ? null : Math.ceil(kmRemaining / kmPerDay)
    const dueDate = estimatedDays === null ? null : new Date(Date.now() + estimatedDays * 86400000).toLocaleDateString()
    return { kmPerDay, kmRemaining, estimatedDays, dueDate, baselineCount: ordered.length }
  }, [services])

  const expirySummary = useMemo(() => docs.map(doc => {
    const days = Math.ceil((new Date(doc.expiryDate + 'T23:59:59').getTime() - Date.now()) / 86400000)
    return { type: doc.type, days }
  }), [docs])

  useEffect(() => () => { if (damagePhoto) URL.revokeObjectURL(damagePhoto) }, [damagePhoto])

  function chooseDamagePhoto(e: ChangeEvent<HTMLInputElement>) {
    const file = e.target.files?.[0]
    if (!file) return
    if (!file.type.startsWith('image/')) return
    if (file.size > 10 * 1024 * 1024) { setVoiceNote('Please choose an image smaller than 10 MB.'); return }
    setDamagePhoto(old => { if (old) URL.revokeObjectURL(old); return URL.createObjectURL(file) })
    setDamageName(file.name)
    setVoiceNote('Photo loaded for your visual review. No AI damage diagnosis is performed.')
  }

  function startVoice(language: 'hi-IN' | 'en-IN' = 'hi-IN') {
    type SpeechResult = { 0: { transcript: string } }
    type SpeechEvent = { results: ArrayLike<SpeechResult> }
    type SpeechRecognizer = { lang: string; onresult: ((event: SpeechEvent) => void) | null; onerror: (() => void) | null; onend: (() => void) | null; start: () => void }
    type SpeechWindow = Window & { SpeechRecognition?: new () => SpeechRecognizer; webkitSpeechRecognition?: new () => SpeechRecognizer }
    const Speech = (window as SpeechWindow).SpeechRecognition || (window as SpeechWindow).webkitSpeechRecognition
    if (!Speech) { setVoiceNote('Voice input is not supported by this browser. You can type your question instead.'); return }
    const recognition = new Speech()
    recognition.lang = language
    recognition.onresult = event => { const spoken = event.results[0]?.[0]?.transcript || ''; setQuestion(spoken); setVoiceNote('Voice input captured. Press Ask to submit it.') }
    recognition.onerror = () => setVoiceNote('Voice input could not start. Please type your question.')
    recognition.onend = () => {}
    try { recognition.start(); setVoiceNote(language === 'hi-IN' ? 'Listening… Hindi voice input enabled.' : 'Listening… English (India) voice input enabled.') } catch { setVoiceNote('Microphone could not start. Check browser permission.') }
  }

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
    { icon: '✦', title: 'Vehicle Copilot', detail: 'Local guided answers from your saved vehicle and care records.', status: 'Rules-based' },
    { icon: '⌁', title: 'Predictive Maintenance', detail: 'Usage-rate estimate from saved odometer history and your next-service target.', status: 'Estimate available' },
    { icon: '◈', title: 'Damage Photo Review', detail: 'Private photo preview for manual inspection; no automated damage detection.', status: 'Visual aid only' },
    { icon: '🎙', title: 'Voice Input', detail: 'Hindi speech-to-text where supported by the browser.', status: 'Browser dependent' },
    { icon: '▤', title: 'Vehicle Life Timeline', detail: 'Timeline of saved care documents and service records.', status: 'Record-based' },
    { icon: '⌖', title: 'Community Road Hazards', detail: 'Signed-in community hazard reports and map links.', status: 'Reporting available' },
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
    {vehicle && <div className="ai-guardian-copilot">
      <div className="ai-guardian-section-heading"><div><p className="eyebrow">MAINTENANCE INSIGHTS</p><h3>Service outlook</h3></div><span>BASED ON SAVED DATA</span></div>
      {services.length ? <div className="ai-guardian-records">{services.slice(0,3).map(s => <span key={s.id}>{s.nextDate ? 'Next date: '+s.nextDate : 'No next date'}{s.nextOdometer ? ' · '+s.nextOdometer.toLocaleString()+' km' : ''}</span>)}</div> : <p className="ai-guardian-disclaimer">Add service entries and next-service targets in Vehicle Care to build a maintenance outlook. ParkMate will not invent manufacturer-specific service intervals.</p>}
      {maintenanceForecast && maintenanceForecast.kmRemaining !== null && <div className="ai-guardian-records"><span>Observed usage: about {maintenanceForecast.kmPerDay.toFixed(1)} km/day</span><span>Estimated distance to saved target: {maintenanceForecast.kmRemaining.toLocaleString()} km</span><span>Estimated target date: {maintenanceForecast.dueDate} (about {maintenanceForecast.estimatedDays} days)</span></div>}
      {services.length >= 2 && !maintenanceForecast && <p className="ai-guardian-disclaimer">Not enough increasing odometer/date history to estimate usage reliably. Keep odometer readings accurate and increasing.</p>}
      <p className="ai-guardian-disclaimer">Forecasts use only the odometer readings and next-service target you entered. They are estimates, not manufacturer recommendations; confirm intervals in your owner's manual.</p>
      <div className="ai-guardian-section-heading"><div><p className="eyebrow">VEHICLE LIFE TIMELINE</p><h3>Your saved milestones</h3></div><span>{docs.length+services.length+(vehicle.createdAt?1:0)} EVENTS</span></div>
      <div className="ai-guardian-timeline">{[...(vehicle.createdAt ? [{key:'vehicle-created',date:vehicle.createdAt,title:'Vehicle added to ParkMate',detail:vehicle.makeModel+' · '+vehicle.registration}] : []),...docs.map(d=>({key:'doc-'+d.id,date:d.createdAt||new Date(d.expiryDate+'T12:00:00').getTime(),title:d.type+' document added',detail:'Expiry '+d.expiryDate})),...services.map(s=>({key:'service-'+s.id,date:new Date(s.date+'T12:00:00').getTime(),title:'Service recorded',detail:s.odometer.toLocaleString()+' km · '+s.details}))].sort((a,b)=>b.date-a.date).map(item=><article key={item.key}><b>{item.title}</b><small>{new Date(item.date).toLocaleDateString()} · {item.detail}</small></article>)}</div>
    </div>}
    {vehicle && <div className="ai-guardian-copilot">
      <div className="ai-guardian-section-heading"><div><p className="eyebrow">VOICE ASSISTANT</p><h3>Speak to your copilot</h3></div><div className="ai-guardian-voice-actions"><button type="button" onClick={() => startVoice('hi-IN')}>🎙 Speak Hindi</button><button type="button" onClick={() => startVoice('en-IN')}>🎙 Speak English</button></div></div>
      <p className="ai-guardian-disclaimer">Uses your browser's speech recognition where supported. Audio is not stored by ParkMate; browser/provider behavior may vary.</p>
      {voiceNote && <small>{voiceNote}</small>}
    </div>}
    {vehicle && <div className="ai-guardian-copilot">
      <div className="ai-guardian-section-heading"><div><p className="eyebrow">DAMAGE PHOTO REVIEW</p><h3>Inspect a vehicle photo</h3></div><span>VISUAL AID ONLY</span></div>
      <label className="ai-guardian-upload">Choose a photo<input type="file" accept="image/*" onChange={chooseDamagePhoto}/></label>
      {damagePhoto && <div className="ai-guardian-photo-review"><img src={damagePhoto} alt="Selected vehicle damage review" /><div><b>{damageName}</b><p>Check the image in good lighting and compare from multiple angles. This preview does not detect or diagnose damage.</p></div></div>}
      <p className="ai-guardian-disclaimer">For safety-critical damage, have the vehicle inspected by a qualified technician. No image is uploaded to a third-party AI service.</p>
    </div>}
    <div className="ai-guardian-grid">{modules.map((item, index) => <article className="ai-guardian-module" key={item.title}><span className="ai-guardian-module-icon">{item.icon}</span><div><small>0{index + 1} · {item.status.toUpperCase()}</small><h3>{item.title}</h3><p>{item.detail}</p></div></article>)}</div>
    <p className="ai-guardian-privacy">🔒 Private vehicle records stay inside the signed-in experience and are not shown on the public QR page.</p>
  </section>
}
