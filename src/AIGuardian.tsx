import { useEffect, useMemo, useState, type FormEvent, type ChangeEvent } from 'react'
import type { Vehicle } from './types'
import { watchCareDocs, watchServiceEntries, type CareDoc, type ServiceEntry } from './vehicleCareService'

type Props = { vehicle: Vehicle | null; uid: string }

export default function AIGuardian({ vehicle, uid }: Props) {
  const [docs, setDocs] = useState<CareDoc[]>([])
  const [services, setServices] = useState<ServiceEntry[]>([])
  const [question, setQuestion] = useState('')
  const [messages, setMessages] = useState<{ role: 'user' | 'assistant'; text: string }[]>([])
  const [loading, setLoading] = useState(false)
  const [damagePhoto, setDamagePhoto] = useState<string>('')
  const [damageName, setDamageName] = useState('')
  const [voiceNote, setVoiceNote] = useState('')
  const [damageAnalysis, setDamageAnalysis] = useState('')
  const [damageBusy, setDamageBusy] = useState(false)

  useEffect(() => {
    setDocs([]); setServices([])
    if (!uid || !vehicle?.id) return
    const stopDocs = watchCareDocs(uid, vehicle.id, setDocs, () => setDocs([]))
    const stopServices = watchServiceEntries(uid, vehicle.id, setServices, () => setServices([]))
    return () => { stopDocs(); stopServices() }
  }, [uid, vehicle?.id])

  const maintenanceForecast = useMemo(() => {
    const ordered = [...services]
      .filter(s => Number.isFinite(s.odometer) && s.odometer >= 0 && /^\d{4}-\d{2}-\d{2}$/.test(s.date) && Number.isFinite(new Date(s.date + 'T00:00:00').getTime()))
      .sort((a,b) => a.date.localeCompare(b.date))
    if (ordered.length < 2) return null
    // Reject the whole trend if dated readings move backwards or repeat; a false trend is worse than no estimate.
    for (let i = 1; i < ordered.length; i++) {
      if (ordered[i].odometer <= ordered[i-1].odometer) return null
    }
    const first = ordered[0], last = ordered[ordered.length - 1]
    const firstTime = new Date(first.date + 'T00:00:00').getTime()
    const lastTime = new Date(last.date + 'T00:00:00').getTime()
    const baselineDays = (lastTime - firstTime) / 86400000
    const distance = last.odometer - first.odometer
    if (baselineDays < 14 || distance <= 0) return null
    const kmPerDay = distance / baselineDays
    const kmRemaining = typeof last.nextOdometer === 'number' && last.nextOdometer > last.odometer
      ? last.nextOdometer - last.odometer : null
    const estimatedDays = kmRemaining === null ? null : Math.ceil(kmRemaining / kmPerDay)
    const estimatedDate = estimatedDays === null ? null : new Date(Date.now() + estimatedDays * 86400000).toLocaleDateString()
    const ageDays = Math.max(0, Math.floor((Date.now() - lastTime) / 86400000))
    const quality = ordered.length >= 3 && baselineDays >= 60 && ageDays <= 120 ? 'Moderate' : 'Low'
    return { kmPerDay, kmRemaining, estimatedDays, estimatedDate, baselineDays: Math.round(baselineDays), ageDays, quality, nextDate: last.nextDate || null }
  }, [services])

  const guardianInsights = useMemo(() => {
    const today = new Date()
    const daysLeft = (value: string) => Math.ceil((new Date(value + 'T23:59:59').getTime() - today.getTime()) / 86400000)
    const insights: { level: 'urgent' | 'warning' | 'info'; title: string; detail: string }[] = []
    for (const doc of docs) {
      const days = daysLeft(doc.expiryDate)
      if (days < 0) insights.push({ level: 'urgent', title: doc.type + ' appears expired', detail: 'Saved expiry date was ' + doc.expiryDate + '. Renew or verify the document.' })
      else if (days <= 30) insights.push({ level: 'warning', title: doc.type + ' expires soon', detail: days === 0 ? 'Saved expiry date is today.' : 'About ' + days + ' day(s) remain.' })
    }
    const ordered = [...services].filter(s => Number.isFinite(s.odometer) && s.odometer >= 0).sort((a,b) => new Date(a.date).getTime() - new Date(b.date).getTime())
    for (let i = 1; i < ordered.length; i++) {
      if (ordered[i].odometer <= ordered[i-1].odometer) {
        insights.push({ level: 'warning', title: 'Check service odometer entries', detail: 'At least two dated service records do not show increasing odometer readings. Forecasts may be unreliable.' })
        break
      }
    }
    const latest = [...services].sort((a,b) => b.date.localeCompare(a.date))[0]
    if (latest?.nextDate) {
      const days = daysLeft(latest.nextDate)
      if (days < 0) insights.push({ level: 'warning', title: 'Saved service target date has passed', detail: 'Your recorded next-service date was ' + latest.nextDate + '. Confirm the service status.' })
      else if (days <= 14) insights.push({ level: 'info', title: 'Service date approaching', detail: 'Your saved next-service date is ' + latest.nextDate + '.' })
    }
    if (!docs.length) insights.push({ level: 'info', title: 'Add your vehicle documents', detail: 'Save RC, Insurance and PUC expiry dates to receive document reminders.' })
    if (!services.length) insights.push({ level: 'info', title: 'Build your service history', detail: 'Add service dates and odometer readings to enable usage-based estimates.' })
    return insights.slice(0, 8)
  }, [docs, services])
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

  function speakLatestReply() {
    const latestReply = [...messages].reverse().find(message => message.role === 'assistant')
    if (!latestReply) { setVoiceNote('Ask a question first, then ParkMate can read its answer aloud.'); return }
    const speechWindow = window as Window & { speechSynthesis?: SpeechSynthesis }
    if (!speechWindow.speechSynthesis || typeof SpeechSynthesisUtterance === 'undefined') {
      setVoiceNote('Spoken responses are not supported by this browser. You can read the on-screen answer.')
      return
    }
    speechWindow.speechSynthesis.cancel()
    const utterance = new SpeechSynthesisUtterance(latestReply.text)
    utterance.lang = /[\\u0900-\\u097F]/.test(latestReply.text) ? 'hi-IN' : 'en-IN'
    utterance.rate = 0.96
    utterance.onend = () => setVoiceNote('Spoken response finished.')
    utterance.onerror = () => setVoiceNote('Could not play the spoken response. Check device media volume.')
    speechWindow.speechSynthesis.speak(utterance)
    setVoiceNote('Reading the latest Copilot answer aloud.')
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

  function buildLocalCopilotAnswer(prompt: string) {
    const q = prompt.toLocaleLowerCase()
    const isHindi = /[\\u0900-\\u097f]/.test(prompt)
    const latestService = [...services].sort((a,b) => b.date.localeCompare(a.date))[0]
    const findDoc = (pattern: RegExp) => docs.find(d => pattern.test(d.type))
    if (/insurance|insuranc|policy|बीमा/.test(q)) {
      const d = findDoc(/insurance/i)
      return d ? (isHindi ? 'आपकी सेव की गई Insurance expiry date ' : 'Your saved insurance expiry date is ') + d.expiryDate + (isHindi ? ' है। कृपया insurer से validity verify करें।' : '. Verify the policy status with your insurer.') : (isHindi ? 'Insurance की expiry date अभी ParkMate में सेव नहीं है। Vehicle Care में जोड़ें।' : 'Insurance expiry is not saved yet. Add it in Vehicle Care.')
    }
    if (/puc|pollution|प्रदूषण/.test(q)) {
      const d = findDoc(/puc|pollution/i)
      return d ? (isHindi ? 'आपकी सेव की गई PUC expiry date ' : 'Your saved PUC expiry date is ') + d.expiryDate + (isHindi ? ' है। अधिकृत portal पर validity verify करें।' : '. Verify validity with the authorised portal.') : (isHindi ? 'PUC expiry date अभी सेव नहीं है। Vehicle Care में जोड़ें।' : 'PUC expiry is not saved yet. Add it in Vehicle Care.')
    }
    if (/\\brc\\b|registration|आरसी|रजिस्ट्रेशन/.test(q)) {
      const d = findDoc(/rc|registration/i)
      return d ? (isHindi ? 'आपकी सेव RC expiry date ' : 'Your saved RC record has expiry ') + d.expiryDate + (isHindi ? ' है। सरकारी रिकॉर्ड से verify करें।' : '. Verify official details with the transport authority.') : (isHindi ? 'आपका RC record ParkMate में नहीं मिला।' : 'I cannot find an RC record in your saved documents.')
    }
    if (/last service|recent service|service history|maintenance|oil|सर्विस|मेंटेनेंस|आखिरी सर्विस/.test(q)) {
      if (!latestService) return isHindi ? 'अभी कोई service history सेव नहीं है। Vehicle Care में service entry जोड़ें।' : 'No service history is saved yet. Add a service entry in Vehicle Care.'
      return (isHindi ? 'आखिरी सेव service: ' : 'Latest saved service: ') + latestService.date + ', ' + (latestService.details || 'Service entry') + ', ' + Number(latestService.odometer).toLocaleString() + ' km. ' + (isHindi ? 'अगला interval owner manual से verify करें।' : 'Confirm intervals in your owner manual.')
    }
    if (/document|expiry|expire|due|कागज़|दस्तावेज़|एक्सपायरी|कब तक/.test(q)) {
      if (!docs.length) return isHindi ? 'कोई document expiry सेव नहीं है। Vehicle Care में RC, Insurance और PUC dates जोड़ें।' : 'No document expiry is saved. Add RC, Insurance or PUC dates in Vehicle Care.'
      return docs.map(d => d.type + ': ' + (isHindi ? 'सेव expiry ' : 'saved expiry ') + d.expiryDate).join('\\n') + (isHindi ? '\\nकृपया जारी करने वाली authority से dates verify करें।' : '\\nVerify dates with the issuing authority.')
    }
    if (/vehicle|car|model|registration|गाड़ी|कार|मेरी गाड़ी/.test(q)) {
      return vehicle ? (isHindi ? 'चुनी गई गाड़ी: ' : 'Selected vehicle: ') + vehicle.makeModel + ', ' + vehicle.registration + (isHindi ? '। ParkMate में सेव जानकारी देख सकता हूँ, live sensors नहीं।' : '. I can read saved ParkMate records, but cannot access live car sensors.') : (isHindi ? 'पहले Garage में vehicle चुनें।' : 'Select a vehicle first.')
    }
    return isHindi ? 'मैं local mode में काम करता हूँ। मैं RC, Insurance, PUC expiry और service history में सेव जानकारी देख सकता हूँ। उदाहरण: “मेरी insurance कब expire होगी?” या “आखिरी service कब हुई?” मैं live diagnostics या manufacturer-specific सलाह नहीं देता।' : 'ParkMate is in local mode. I can look up saved RC/Insurance/PUC dates, recent service history and selected vehicle details. I do not send your data to a cloud AI service. Open-ended reasoning and live diagnostics are not available in this local assistant yet.'
  }
  async function ask(e: FormEvent) {
    e.preventDefault()
    const text = question.trim()
    if (!text || !vehicle || loading) return
    setLoading(true)
    setMessages(old => [...old, { role: 'user', text }])
    setQuestion('')
    try {
      const reply = buildLocalCopilotAnswer(text)
      setMessages(old => [...old, { role: 'assistant', text: reply }])
    } catch {
      setMessages(old => [...old, { role: 'assistant', text: 'Local assistant could not read the saved records. Please check the vehicle data and try again.' }])
    } finally { setLoading(false) }
  }

  function analyzeDamagePhoto() {
    if (!damagePhoto) return
    setDamageAnalysis('Local photo preview only: ParkMate does not currently include an offline vision model, so it cannot reliably identify scratches, dents or hidden damage. Review the photo in good lighting from multiple angles and have safety-critical areas checked by a qualified technician.')
  }

  const modules = [
    { icon: '✦', title: 'Vehicle Copilot', detail: 'Offline answers grounded in selected saved vehicle records.', status: 'On-device local logic' },
    { icon: '⌁', title: 'Predictive Maintenance', detail: 'Usage-rate estimate plus proactive alerts from saved document and service records.', status: 'Rule-based insights' },
    { icon: '◈', title: 'Damage Photo Review', detail: 'Private local photo preview and inspection checklist; no cloud upload or automatic diagnosis.', status: 'Local preview only' },
    { icon: '🎙', title: 'Voice Input', detail: 'Hindi and English speech-to-text where supported by the browser.', status: 'Browser dependent' },
    { icon: '▤', title: 'Vehicle Life Timeline', detail: 'Timeline of saved care documents and service records.', status: 'Record-based' },
    { icon: '⌖', title: 'Community Road Hazards', detail: 'Signed-in reports with category/status filters and map links.', status: 'Filtered reports' },
  ]

  return <section className="ai-guardian" aria-labelledby="ai-guardian-title">
    <div className="ai-guardian-hero">
      <div><p className="eyebrow">PARKMATE INTELLIGENCE</p><h2 id="ai-guardian-title">AI Vehicle Guardian</h2><p>Your private vehicle assistant for care, safety, proactive alerts and useful insights.</p></div>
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
      <form className="ai-guardian-ask" onSubmit={ask}><input value={question} onChange={e => setQuestion(e.target.value)} placeholder="Ask about your vehicle records in English or Hindi…" aria-label="Ask your vehicle copilot" /><button type="submit" disabled={!question.trim() || loading}>{loading ? "Checking locally…" : "Ask locally"}</button></form>
      <small className="ai-guardian-disclaimer">Local assistant reads only saved ParkMate records on this device. It is not a generative model or live diagnostic tool; verify important guidance with your vehicle manufacturer or mechanic.</small>
    </div>}
    {vehicle && <div className="ai-guardian-copilot">
      <div className="ai-guardian-section-heading"><div><p className="eyebrow">GUARDIAN ALERTS</p><h3>What needs attention</h3></div><span>{guardianInsights.length} INSIGHTS</span></div>
      <div className="ai-guardian-insights">{guardianInsights.map((item, index) => <article className={'ai-guardian-insight ' + item.level} key={item.title + index}><b>{item.title}</b><p>{item.detail}</p></article>)}</div>
      <p className="ai-guardian-disclaimer">These checks are generated from your saved ParkMate entries only. Confirm expiry and service requirements with the relevant authority or vehicle manufacturer.</p>
    </div>}
    {vehicle && <div className="ai-guardian-copilot">
      <div className="ai-guardian-section-heading"><div><p className="eyebrow">MAINTENANCE INSIGHTS</p><h3>Service outlook</h3></div><span>BASED ON SAVED DATA</span></div>
      {services.length ? <div className="ai-guardian-records">{services.slice(0,3).map(s => <span key={s.id}>{s.nextDate ? 'Next date: '+s.nextDate : 'No next date'}{s.nextOdometer ? ' · '+s.nextOdometer.toLocaleString()+' km' : ''}</span>)}</div> : <p className="ai-guardian-disclaimer">Add service entries and next-service targets in Vehicle Care to build a maintenance outlook. ParkMate will not invent manufacturer-specific service intervals.</p>}
      {maintenanceForecast && <div className="ai-guardian-records"><span>Observed usage: about {maintenanceForecast.kmPerDay.toFixed(1)} km/day</span><span>Trend confidence: {maintenanceForecast.quality} · {services.length} records over {maintenanceForecast.baselineDays} days</span><span>Latest reading: {maintenanceForecast.ageDays} day(s) ago</span>{maintenanceForecast.kmRemaining !== null && <span>Distance to your saved service target: {maintenanceForecast.kmRemaining.toLocaleString()} km · estimated date {maintenanceForecast.estimatedDate} (about {maintenanceForecast.estimatedDays} days)</span>}{maintenanceForecast.nextDate && <span>Your manually saved service date: {maintenanceForecast.nextDate}</span>}</div>}
      {services.length >= 2 && !maintenanceForecast && <p className="ai-guardian-disclaimer">A reliable usage trend is not available. ParkMate needs at least two dated, increasing odometer readings spanning 14 days; repeated, decreasing or invalid readings are excluded to avoid misleading estimates.</p>}
      <p className="ai-guardian-disclaimer">Forecasts use only your saved odometer readings and next-service target. Confidence is an indicative data-quality label, not a statistical guarantee. Estimates are not manufacturer recommendations; confirm intervals in your owner's manual. A saved service date is shown separately and is never replaced by the estimate.</p>
      <div className="ai-guardian-section-heading"><div><p className="eyebrow">VEHICLE LIFE TIMELINE</p><h3>Your saved milestones</h3></div><span>{docs.length+services.length+(vehicle.createdAt?1:0)} EVENTS</span></div>
      <div className="ai-guardian-timeline">{[...(vehicle.createdAt ? [{key:'vehicle-created',date:vehicle.createdAt,title:'Vehicle added to ParkMate',detail:vehicle.makeModel+' · '+vehicle.registration}] : []),...docs.map(d=>({key:'doc-'+d.id,date:d.createdAt||new Date(d.expiryDate+'T12:00:00').getTime(),title:d.type+' document added',detail:'Expiry '+d.expiryDate})),...services.map(s=>({key:'service-'+s.id,date:new Date(s.date+'T12:00:00').getTime(),title:'Service recorded',detail:s.odometer.toLocaleString()+' km · '+s.details}))].sort((a,b)=>b.date-a.date).map(item=><article key={item.key}><b>{item.title}</b><small>{new Date(item.date).toLocaleDateString()} · {item.detail}</small></article>)}</div>
    </div>}
    {vehicle && <div className="ai-guardian-copilot">
      <div className="ai-guardian-section-heading"><div><p className="eyebrow">VOICE ASSISTANT</p><h3>Speak to your copilot</h3></div><div className="ai-guardian-voice-actions"><button type="button" onClick={() => startVoice('hi-IN')}>🎙 Speak Hindi</button><button type="button" onClick={() => startVoice('en-IN')}>🎙 Speak English</button><button type="button" onClick={speakLatestReply} disabled={!messages.some(message => message.role === 'assistant')}>🔊 Read answer aloud</button></div></div>
      <p className="ai-guardian-disclaimer">Uses your browser's speech recognition where supported. Audio is not stored by ParkMate; browser/provider behavior may vary.</p>
      {voiceNote && <small>{voiceNote}</small>}
    </div>}
    {vehicle && <div className="ai-guardian-copilot">
      <div className="ai-guardian-section-heading"><div><p className="eyebrow">DAMAGE PHOTO REVIEW</p><h3>Inspect a vehicle photo</h3></div><span>VISUAL AID ONLY</span></div>
      <label className="ai-guardian-upload">Choose a photo<input type="file" accept="image/*" onChange={chooseDamagePhoto}/></label>
      {damagePhoto && <><div className="ai-guardian-photo-review"><img src={damagePhoto} alt="Selected vehicle damage review" /><div><b>{damageName}</b><p>Check the image in good lighting and compare from multiple angles. This preview does not detect or diagnose damage.</p></div></div><button type="button" onClick={analyzeDamagePhoto} disabled={damageBusy}>{damageBusy ? "Analysing…" : "Show local inspection checklist"}</button>{damageAnalysis && <div className="ai-guardian-disclaimer" role="status"><b>Local inspection guidance</b><p>{damageAnalysis}</p></div>}</>}
      <p className="ai-guardian-disclaimer">The photo stays in the local preview and is not uploaded. Automatic on-device damage recognition is not installed yet; have safety-critical damage inspected by a qualified technician.</p>
    </div>}
    <div className="ai-guardian-grid">{modules.map((item, index) => <article className="ai-guardian-module" key={item.title}><span className="ai-guardian-module-icon">{item.icon}</span><div><small>0{index + 1} · {item.status.toUpperCase()}</small><h3>{item.title}</h3><p>{item.detail}</p></div></article>)}</div>
    <p className="ai-guardian-privacy">🔒 Private vehicle records stay inside the signed-in experience and are not shown on the public QR page.</p>
  </section>
}
