import { useEffect, useMemo, useState, type FormEvent, type ChangeEvent } from 'react'
import type { Vehicle } from './types'
import { watchCareDocs, watchServiceEntries, type CareDoc, type ServiceEntry } from './vehicleCareService'
import { getFunctions, httpsCallable } from 'firebase/functions'
import { app } from './firebase'

type Props = { vehicle: Vehicle | null; uid: string }

function answerQuestion(question: string, vehicle: Vehicle, docs: CareDoc[], services: ServiceEntry[]) {
  const q = question.toLowerCase().normalize('NFKC')
  const today = new Date()
  const dateLabel = (value: string) => {
    const date = new Date(value + 'T00:00:00')
    return Number.isNaN(date.getTime()) ? value : date.toLocaleDateString()
  }
  const daysUntil = (value: string) => Math.ceil((new Date(value + 'T23:59:59').getTime() - today.getTime()) / 86400000)
  const isHindi = /kya|kab|meri|mera|gaadi|gadi|batao|dikhao|kitne|kaunsi|kaun|hai|hoga|hogi|insurance|puc|seva|service|expiry|expire/.test(q)
  const labels = (items: CareDoc[]) => items.map(d => {
    const days = daysUntil(d.expiryDate)
    const state = days < 0 ? `expired ${Math.abs(days)} day(s) ago` : days === 0 ? 'expires today' : `${days} day(s) remaining`
    return `${d.type}: ${dateLabel(d.expiryDate)} — ${state}.`
  }).join('\n')
  const docType = /insurance|bima/.test(q) ? 'Insurance' : /puc|pollution/.test(q) ? 'PUC' : /\brc\b|registration|आरसी/.test(q) ? 'RC' : null

  if (/help|what can|kya kar|madad|pooch|ask/.test(q) && !/expiry|expire|service/.test(q)) {
    return 'I can check your saved RC/Insurance/PUC expiry, show overdue or upcoming documents, summarise service history, estimate distance to a service target you entered, and show your vehicle profile. Try: “Which document expires next?”, “Show expired documents”, “Meri last service kab thi?”, or “How many km to my next service?”.'
  }

  if (/insurance|puc|rc|registration|expiry|expire|valid|document|paper|bima|pollution|कागज|बीमा/.test(q)) {
    const matching = docs.filter(d => !docType || d.type === docType)
    if (!matching.length) return `No saved ${docType ?? 'RC, Insurance or PUC'} record found for this vehicle. Add the document in Vehicle Care first; I cannot verify government or insurer databases.`
    const ordered = [...matching].sort((a,b) => a.expiryDate.localeCompare(b.expiryDate))
    if (/next|soon|pehle|पहले|nearest|upcoming|aage/.test(q)) return `Your next-expiring saved document is:\n${labels(ordered.slice(0,1))}`
    if (/expired|overdue|khatam|समाप्त/.test(q)) {
      const overdue = ordered.filter(d => daysUntil(d.expiryDate) < 0)
      return overdue.length ? `Expired saved documents:\n${labels(overdue)}` : 'Good news: none of the matching saved documents are expired as of today.'
    }
    if (/all|sab|saare|सभी|list|show|dikha/.test(q)) return `Saved document status:\n${labels(ordered)}`
    return labels(ordered)
  }

  if (/service|maintenance|oil|odometer|km|kilomet|last|next|repair|servicing|सेवा|सर्विस|किलोमीटर/.test(q)) {
    if (!services.length) return 'No service history is saved yet. Add service date, odometer reading, work details and (if known) your next-service target in Vehicle Care.'
    const ordered = [...services].sort((a,b) => b.date.localeCompare(a.date))
    const latest = ordered[0]
    const summary = `Latest saved service: ${dateLabel(latest.date)}, at ${latest.odometer.toLocaleString()} km. Work: ${latest.details || 'No details recorded'}.`
    if (/history|all|sab|saare|list|show|record|timeline/.test(q)) {
      return `Saved service history (${ordered.length} entries):\n${ordered.slice(0,5).map(s => `• ${dateLabel(s.date)} — ${s.odometer.toLocaleString()} km — ${s.details || 'Details not recorded'}`).join('\n')}${ordered.length > 5 ? `\n…and ${ordered.length - 5} older record(s).` : ''}`
    }
    if (/next|due|target|kitne|how many|remaining|baaki/.test(q)) {
      const target = latest.nextOdometer
      const date = latest.nextDate
      const parts = [summary]
      if (typeof target === 'number' && target > latest.odometer) parts.push(`Saved next-service target: ${target.toLocaleString()} km; ${Math.max(0,target-latest.odometer).toLocaleString()} km from the last recorded odometer reading.`)
      if (date) parts.push(`Saved next-service date: ${dateLabel(date)}.`)
      if (typeof target !== 'number' && !date) parts.push('No next-service target is saved yet. Add one in Vehicle Care to track it.')
      return parts.join(' ')
    }
    return `${summary}${latest.nextDate ? ` Next service date saved: ${dateLabel(latest.nextDate)}.` : ''}${latest.nextOdometer ? ` Next service target saved: ${latest.nextOdometer.toLocaleString()} km.` : ''} This is based only on your entries; follow the manufacturer's schedule for exact intervals.`
  }

  if (/vehicle|car|model|registration|number|gaadi|gadi|गाड़ी|मेरी कार/.test(q)) {
    return `Selected vehicle: ${vehicle.makeModel} (${vehicle.registration}), type ${vehicle.type}${vehicle.color ? `, colour ${vehicle.color}` : ''}. I can also check its saved document and service records.`
  }
  const nextDoc = [...docs].sort((a,b) => a.expiryDate.localeCompare(b.expiryDate))[0]
  const nextService = [...services].sort((a,b) => b.date.localeCompare(a.date))[0]
  const overview = [
    `Vehicle: ${vehicle.makeModel} · ${vehicle.registration}`,
    `Saved documents: ${docs.length}${nextDoc ? `; next expiry is ${nextDoc.type} on ${dateLabel(nextDoc.expiryDate)}` : ''}`,
    `Service entries: ${services.length}${nextService ? `; latest on ${dateLabel(nextService.date)} at ${nextService.odometer.toLocaleString()} km` : ''}`
  ].join('\n')
  return `${isHindi ? 'Aapki saved vehicle details:' : 'Here is your saved vehicle overview:'}\n${overview}\n\nI use only records stored in ParkMate. I do not access live vehicle diagnostics, insurer/RTO databases, or a generative AI service. Ask about “next document expiry”, “expired documents”, “service history”, or “next service target”.`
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
  const [aiConsent, setAiConsent] = useState(false)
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

  async function ask(e: FormEvent) {
    e.preventDefault()
    const text = question.trim()
    if (!text || !vehicle || loading) return
    if (!aiConsent) { setVoiceNote('Please consent before sending selected vehicle records to the AI provider.'); return }
    setLoading(true)
    setMessages(old => [...old, { role: 'user', text }])
    setQuestion('')
    try {
      const call = httpsCallable(getFunctions(app), 'parkMateVehicleCopilot')
      const result = await call({
        question: text,
        vehicle: { makeModel: vehicle.makeModel, registration: vehicle.registration, type: vehicle.type },
        records: {
          documents: docs.slice(0, 20).map(d => ({ type: d.type, expiryDate: d.expiryDate })),
          services: services.slice(0, 30).map(s => ({ date: s.date, odometer: s.odometer, details: s.details, nextDate: s.nextDate || null, nextOdometer: s.nextOdometer || null }))
        }
      })
      const reply = (result.data as { answer?: string }).answer || 'AI could not produce an answer.'
      setMessages(old => [...old, { role: 'assistant', text: reply }])
    } catch (error) {
      const message = error instanceof Error ? error.message : 'AI service is not available.'
      setMessages(old => [...old, { role: 'assistant', text: 'Generative AI is not ready: ' + message }])
    } finally { setLoading(false) }
  }

  async function analyzeDamagePhoto() {
    if (!damagePhoto || !aiConsent || damageBusy) {
      if (!aiConsent) setVoiceNote('Please consent before uploading this photo to the AI provider.')
      return
    }
    setDamageBusy(true); setDamageAnalysis('')
    try {
      const response = await fetch(damagePhoto)
      const blob = await response.blob()
      if (blob.size > 4 * 1024 * 1024) throw new Error('Photo must be under 4 MB. Choose a smaller image.')
      const mimeType = blob.type
      if (!['image/jpeg', 'image/png', 'image/webp'].includes(mimeType)) throw new Error('Please use a JPEG, PNG or WebP photo.')
      const dataUrl = await new Promise<string>((resolve, reject) => {
        const reader = new FileReader()
        reader.onload = () => typeof reader.result === 'string' ? resolve(reader.result) : reject(new Error('Could not read photo.'))
        reader.onerror = () => reject(new Error('Could not read photo.'))
        reader.readAsDataURL(blob)
      })
      const imageBase64 = dataUrl.split(',')[1] || ''
      const call = httpsCallable(getFunctions(app), 'parkMateDamageInspector', { timeout: 60000 })
      const result = await call({ mimeType, imageBase64 })
      setDamageAnalysis((result.data as { answer?: string }).answer || 'No analysis was returned.')
    } catch (error) {
      setDamageAnalysis(error instanceof Error ? error.message : 'Photo analysis is unavailable.')
    } finally { setDamageBusy(false) }
  }

  const modules = [
    { icon: '✦', title: 'Vehicle Copilot', detail: 'Generative answers grounded in selected saved vehicle records.', status: 'Generative AI (secure backend)' },
    { icon: '⌁', title: 'Predictive Maintenance', detail: 'Usage-rate estimate plus proactive alerts from saved document and service records.', status: 'Rule-based insights' },
    { icon: '◈', title: 'Damage Photo Review', detail: 'Consent-based AI visual observations for visible exterior damage; not a safety inspection.', status: 'AI visual analysis (consent required)' },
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
      <label className="ai-guardian-consent"><input type="checkbox" checked={aiConsent} onChange={e => setAiConsent(e.target.checked)} /> I agree to send my question and selected vehicle document/service details to Google AI for an answer. Optional; never shown on public QR.</label>
      <form className="ai-guardian-ask" onSubmit={ask}><input value={question} onChange={e => setQuestion(e.target.value)} placeholder="Ask about your vehicle records…" aria-label="Ask your vehicle copilot" /><button type="submit" disabled={!question.trim() || loading || !aiConsent}>{loading ? "Thinking…" : "Ask AI"}</button></form>
      <small className="ai-guardian-disclaimer">Generative AI uses a secure Firebase function. It can make mistakes and is not a live diagnostic tool; verify important guidance with your vehicle manufacturer or mechanic.</small>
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
      {damagePhoto && <><div className="ai-guardian-photo-review"><img src={damagePhoto} alt="Selected vehicle damage review" /><div><b>{damageName}</b><p>Check the image in good lighting and compare from multiple angles. This preview does not detect or diagnose damage.</p></div></div><button type="button" onClick={analyzeDamagePhoto} disabled={!aiConsent || damageBusy}>{damageBusy ? "Analysing…" : "Analyse visible damage with AI"}</button>{damageAnalysis && <div className="ai-guardian-disclaimer" role="status"><b>AI visual observations</b><p>{damageAnalysis}</p></div>}</>}
      <p className="ai-guardian-disclaimer">Your photo is sent to Google AI only after consent and when you press Analyse. It is not saved in ParkMate. AI may miss hidden damage; have safety-critical damage inspected by a qualified technician.</p>
    </div>}
    <div className="ai-guardian-grid">{modules.map((item, index) => <article className="ai-guardian-module" key={item.title}><span className="ai-guardian-module-icon">{item.icon}</span><div><small>0{index + 1} · {item.status.toUpperCase()}</small><h3>{item.title}</h3><p>{item.detail}</p></div></article>)}</div>
    <p className="ai-guardian-privacy">🔒 Private vehicle records stay inside the signed-in experience and are not shown on the public QR page.</p>
  </section>
}
