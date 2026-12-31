import { useEffect, useRef, useState, type FormEvent } from 'react'
import { getPublicVehicle, submitParkingReport, submitAbuseReport, trackQrAnalytics } from './vehicleService'
import { enableVisitorChatNotifications, markChatMessageDelivered, registerVisitorChatNotifications, sendChatMessage, startVehicleChat, watchChatMessages, type ChatMessage } from './chatService'

function readChatThread(token: string): string | null {
  try { return window.localStorage.getItem(`parkmate-chat-${token}`) } catch { return null }
}

function saveChatThread(token: string, threadId: string) {
  try { window.localStorage.setItem(`parkmate-chat-${token}`, threadId) } catch { /* Chat still works for this page session. */ }
}

function clearChatThread(token: string) {
  try { window.localStorage.removeItem(`parkmate-chat-${token}`) } catch { /* Ignore unavailable storage. */ }
}

type PublicVehicleData = {
  registration: string
  type: string
  makeModel: string
  color?: string
  vehicleId?: string
  contactPhone?: string
  showPhone?: boolean
  showCall?: boolean
  showSms?: boolean
  showWhatsApp?: boolean
}

export default function PublicVehicle({ token }: { token: string }) {
  const [vehicle, setVehicle] = useState<PublicVehicleData | null>(null)
  const [loading, setLoading] = useState(true)
  const [loadError, setLoadError] = useState('')
  const [loadAttempt, setLoadAttempt] = useState(0)
  const [category, setCategory] = useState('Please move your vehicle')
  const [message, setMessage] = useState('')
  const [sending, setSending] = useState(false)
  const [sent, setSent] = useState(false)
  const [error, setError] = useState('')
  const [abuseReason, setAbuseReason] = useState('Inappropriate or misleading content')
  const [abuseDetails, setAbuseDetails] = useState('')
  const [abuseReporterName, setAbuseReporterName] = useState('')
  const [abuseSending, setAbuseSending] = useState(false)
  const [abuseSent, setAbuseSent] = useState(false)
  const [abuseError, setAbuseError] = useState('')
  const [highSending, setHighSending] = useState(false)
  const [highSent, setHighSent] = useState(false)
  const [highError, setHighError] = useState('')
  const [chatText, setChatText] = useState('')
  const [chatThread, setChatThread] = useState<string | null>(() => readChatThread(token))
  const [chatMessages, setChatMessages] = useState<ChatMessage[]>([])
  const [chatSending, setChatSending] = useState(false)
  const [chatError, setChatError] = useState('')
  const [chatPushBusy, setChatPushBusy] = useState(false)
  const [chatPushEnabled, setChatPushEnabled] = useState(false)
  const [chatPushMessage, setChatPushMessage] = useState('')
  const chatMessagesScrollRef = useRef<HTMLDivElement | null>(null)
  const chatPushSeen = useRef<{ threadId: string | null; initialized: boolean; ids: Set<string> }>({ threadId: null, initialized: false, ids: new Set() })

  useEffect(() => {
    let active = true
    let timedOut = false
    setLoading(true)
    setLoadError('')
    const timeout = window.setTimeout(() => {
      if (!active) return
      timedOut = true
      setLoading(false)
      setLoadError('The vehicle server is taking too long to respond. Check your internet connection and try again.')
    }, 12000)

    getPublicVehicle(token)
      .then(data => {
        if (!active || timedOut) return
        setVehicle(data)
        if (!data) setLoadError('This QR is invalid, disabled, or no longer available.')
      })
      .catch((reason: unknown) => {
        if (!active || timedOut) return
        const detail = reason instanceof Error ? reason.message : 'Please check your internet connection.'
        setLoadError(`Could not load this vehicle. ${detail}`)
      })
      .finally(() => {
        if (active && !timedOut) setLoading(false)
        window.clearTimeout(timeout)
      })

    return () => {
      active = false
      window.clearTimeout(timeout)
    }
  }, [token, loadAttempt])

  useEffect(() => { if (vehicle) void trackQrAnalytics(token, 'page_view') }, [vehicle, token])

  // Restore the visitor's push registration after reloads when browser permission
  // is already granted. Never prompt automatically; permission is opt-in only.
  useEffect(() => {
    if (!chatThread) {
      setChatPushEnabled(false)
      setChatPushMessage('Send your first message to start a chat, then enable owner-reply notifications.')
      return
    }
    if (typeof window === 'undefined' || !('Notification' in window) || !('serviceWorker' in navigator)) {
      setChatPushEnabled(false)
      setChatPushMessage('This browser does not support push notifications.')
      return
    }
    if (Notification.permission === 'denied') {
      setChatPushEnabled(false)
      setChatPushMessage('Notifications are blocked for this site. Allow them in your browser site settings.')
      return
    }
    if (Notification.permission !== 'granted') {
      setChatPushEnabled(false)
      setChatPushMessage('')
      return
    }

    let active = true
    setChatPushBusy(true)
    void registerVisitorChatNotifications(token, chatThread)
      .then(() => {
        if (!active) return
        setChatPushEnabled(true)
        setChatPushMessage('Notifications are enabled on this device. You’ll be notified when the owner replies.')
      })
      .catch((reason: unknown) => {
        if (!active) return
        setChatPushEnabled(false)
        setChatPushMessage(reason instanceof Error ? reason.message : 'Could not restore notifications. Tap the button to try again.')
      })
      .finally(() => {
        if (active) setChatPushBusy(false)
      })
    return () => { active = false }
  }, [token, chatThread])

  useEffect(() => {
    chatPushSeen.current = { threadId: chatThread, initialized: false, ids: new Set() }
  }, [chatThread])

  // Real-time foreground fallback: if the visitor keeps this QR page open in a background tab,
  // show an OS notification as soon as Firestore receives an owner reply. Closed tabs still
  // require a successfully registered FCM web-push token.
  useEffect(() => {
    if (!chatThread || !chatMessages.length) return
    const tracker = chatPushSeen.current
    if (tracker.threadId !== chatThread) return
    if (!tracker.initialized) {
      chatMessages.forEach(item => tracker.ids.add(item.id))
      tracker.initialized = true
      return
    }
    for (const item of chatMessages) {
      if (tracker.ids.has(item.id)) continue
      tracker.ids.add(item.id)
      if (item.senderRole !== 'owner' || !document.hidden || !('Notification' in window) || Notification.permission !== 'granted') continue
      try {
        const notice = new Notification('ParkMate: vehicle owner replied', {
          body: item.text || 'You have a new reply from the vehicle owner.',
          icon: '/favicon.ico',
          tag: `parkmate-chat-${chatThread}`,
        })
        notice.onclick = () => { window.focus(); notice.close() }
      } catch (reason) {
        console.warn('ParkMate foreground notification could not be displayed.', reason)
      }
    }
  }, [chatMessages, chatThread])

  useEffect(() => {
    if (!chatThread || !chatMessages.length) return
    const updateReceipts = () => {
      const visible = document.visibilityState === 'visible'
      chatMessages.filter(item => item.senderRole === 'owner').forEach(item => {
        void markChatMessageDelivered(token, chatThread, item, visible).catch(reason =>
          console.warn('Could not update QR chat delivery status.', reason)
        )
      })
    }
    updateReceipts()
    document.addEventListener('visibilitychange', updateReceipts)
    return () => document.removeEventListener('visibilitychange', updateReceipts)
  }, [token, chatThread, chatMessages])

  useEffect(() => {
    const element = chatMessagesScrollRef.current
    if (element) element.scrollTop = element.scrollHeight
  }, [chatMessages])

  useEffect(() => {
    if (!chatThread) { setChatMessages([]); return }
    return watchChatMessages(token, chatThread, setChatMessages, (reason: Error) => {
      const code = typeof reason === 'object' && reason && 'code' in reason ? String((reason as Error & { code?: unknown }).code) : ''
      if (code === 'permission-denied' || code === 'not-found') {
        // The owner may have deleted this conversation. Its visitor-side localStorage
        // pointer is now stale, so reset it and let the next message create a fresh thread.
        clearChatThread(token)
        setChatThread(null)
        setChatMessages([])
        setChatError('This conversation was cleared. Send a new message to start a fresh chat.')
      } else {
        setChatError('Could not load this conversation. Please check your connection and try again.')
      }
    })
  }, [token, chatThread])

  async function sendChat(e: FormEvent) {
    e.preventDefault()
    const text = chatText.trim()
    if (!text || !vehicle || chatSending) return
    setChatSending(true); setChatError('')
    try {
      if (chatThread) {
        try {
          await sendChatMessage(token, chatThread, text, 'visitor')
        } catch (reason: unknown) {
          const code = typeof reason === 'object' && reason && 'code' in reason ? String((reason as {code: unknown}).code) : ''
          if (code !== 'permission-denied' && code !== 'not-found') throw reason
          // A deleted owner-side conversation leaves old QR-page devices with a stale
          // thread ID. Start a new conversation instead of exposing a Firestore error.
          clearChatThread(token)
          const id = await startVehicleChat(token, { vehicleId: vehicle.vehicleId!, registration: vehicle.registration }, text)
          setChatThread(id)
          saveChatThread(token, id)
        }
      } else {
        const id = await startVehicleChat(token, { vehicleId: vehicle.vehicleId!, registration: vehicle.registration }, text)
        setChatThread(id)
        saveChatThread(token, id)
      }
      setChatError('')
      setChatText('')
    } catch (reason: unknown) {
      const code = typeof reason === 'object' && reason && 'code' in reason ? String((reason as {code: unknown}).code) : ''
      const detail = reason instanceof Error ? reason.message : String(reason)
      setChatError(code ? `Chat failed (${code}): ${detail}` : `Chat failed: ${detail}`)
    }
    finally { setChatSending(false) }
  }

  async function enableChatReplyNotifications() {
    if (!chatThread || chatPushBusy || chatPushEnabled) return
    setChatPushBusy(true)
    setChatPushMessage('')
    try {
      await enableVisitorChatNotifications(token, chatThread)
      setChatPushEnabled(true)
      setChatPushMessage('Notifications are enabled on this device. You’ll be notified when the owner replies.')
    } catch (reason: unknown) {
      setChatPushEnabled(false)
      setChatPushMessage(reason instanceof Error ? reason.message : 'Could not enable notifications. Please try again.')
    } finally {
      setChatPushBusy(false)
    }
  }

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

  async function sendHighLevelAlert() {
    if (highSending || highSent) return
    setHighSending(true)
    setHighError('')
    try {
      await submitParkingReport(token, 'HIGH_LEVEL_ALERT', 'A visitor has requested urgent attention. Please check your vehicle immediately.')
      setHighSent(true)
    } catch {
      setHighError('The urgent alert could not be sent. Please try again.')
    } finally {
      setHighSending(false)
    }
  }

  async function reportAbuse(e: FormEvent) {
    e.preventDefault()
    setAbuseSending(true)
    setAbuseError('')
    try {
      await submitAbuseReport(token, abuseReason, abuseDetails, abuseReporterName)
      setAbuseSent(true)
      setAbuseDetails('')
      setAbuseReporterName('')
    } catch {
      setAbuseError('Your report could not be submitted. Please try again.')
    } finally {
      setAbuseSending(false)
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
        <h1>{loadError ? 'Unable to open this QR' : 'QR not found'}</h1>
        <p>{loadError || 'This QR may be invalid or may no longer be active. Please contact the vehicle owner directly if needed.'}</p>
        <button type="button" className="visitor-submit-button" onClick={() => { setVehicle(null); setLoadAttempt(value => value + 1) }}>Try again</button>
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

        <section className="visitor-app-download-card" aria-label="Download ParkMate Android app">
          <div className="visitor-app-download-copy">
            <span className="visitor-app-download-kicker">GET THE FULL PARKMATE EXPERIENCE</span>
            <h2>Manage your vehicle with the ParkMate app</h2>
            <p>Install the Android app for Bluetooth parking monitoring, instant alerts and your complete vehicle dashboard.</p>
          </div>
          <a className="visitor-app-download-button" href="https://github.com/aqiffarooqui-dot/ParkMate-QR/releases/download/parkmate-v1.2.10-beta.7/ParkMate-Companion.apk" target="_blank" rel="noopener noreferrer">
            <span aria-hidden="true">↓</span> Download Android App
          </a>
          <small>Official ParkMate APK · Latest available release</small>
        </section>

        {vehicle.contactPhone && <section className="visitor-contact-section">
          <div className="visitor-section-heading">
            <div><p className="visitor-kicker">DIRECT CONTACT</p><h2>Reach the owner</h2></div>
            <span className="visitor-private-tag">Owner enabled</span>
          </div>
          <div className="visitor-contact-grid">
            {(vehicle.showPhone ?? false) && <div className="visitor-contact-card phone"><span className="visitor-action-icon">☎</span><span><b>Contact number</b><small>{vehicle.contactPhone}</small></span></div>}
            {(vehicle.showCall ?? false) && <a className="visitor-contact-card call" href={`tel:${vehicle.contactPhone}`} onClick={() => { void trackQrAnalytics(token, 'call_click') }}>
              <span className="visitor-action-icon">☎</span><span><b>Call owner</b><small>Speak directly</small></span><span className="visitor-action-arrow">↗</span>
            </a>}
            {(vehicle.showSms ?? false) && <a className="visitor-contact-card text" href={`sms:${vehicle.contactPhone}`} onClick={() => { void trackQrAnalytics(token, 'sms_click') }}>
              <span className="visitor-action-icon">✉</span><span><b>Send a text</b><small>Message by SMS</small></span><span className="visitor-action-arrow">↗</span>
            </a>}
            {(vehicle.showWhatsApp ?? false) && <a className="visitor-contact-card whatsapp" href={`https://wa.me/${vehicle.contactPhone.replace(/\D/g, '')}`} onClick={() => { void trackQrAnalytics(token, 'whatsapp_click') }} target="_blank" rel="noreferrer">
              <span className="visitor-action-icon">◉</span><span><b>WhatsApp</b><small>Chat with the owner</small></span><span className="visitor-action-arrow">↗</span>
            </a>}
          </div>
        </section>}

        <section className="visitor-report-card visitor-chat-card">
          <div className="visitor-report-heading"><div className="visitor-report-icon">✉</div><div><p className="visitor-kicker">PRIVATE IN-APP CHAT</p><h2>Chat with the owner</h2><p>Send a message without sharing your phone number. Replies appear here.</p></div></div>
          {chatThread && <div className="visitor-chat-messages" aria-live="polite" ref={chatMessagesScrollRef}>{chatMessages.map(item => <div key={item.id} className={item.senderRole === "visitor" ? "visitor-chat-bubble mine" : "visitor-chat-bubble"}><small>{item.senderRole === "visitor" ? "You" : "Vehicle owner"}</small><p>{item.text}</p><small className="visitor-chat-message-status" aria-live="polite">{item.senderRole === "visitor" ? (item.seenAt ? '✓✓ Seen' : item.deliveredAt ? '✓✓ Delivered' : '✓ Sent') : (item.seenAt ? '✓✓ Seen by you' : item.deliveredAt ? '✓ Delivered to you' : 'Receiving…')}</small></div>)}</div>}
          {!chatPushEnabled && <div className="visitor-chat-push-optin">
            <button type="button" className="visitor-secondary-button" onClick={enableChatReplyNotifications} disabled={!chatThread || chatPushBusy}>
              {chatPushBusy ? 'Setting up…' : !chatThread ? 'Start chat to enable notifications' : 'Enable reply notifications'}
            </button>
            <small role="status" aria-live="polite">{chatPushMessage || (chatThread ? 'Get notified when the vehicle owner replies, even when this page is in the background.' : 'Send your first message to create a private chat. You can then turn on reply notifications.')}</small>
          </div>}
          {chatPushEnabled && <p className="visitor-chat-push-enabled" role="status">✓ Reply notifications enabled on this browser</p>}
          <form className="visitor-form" onSubmit={sendChat}><label>Your message<textarea rows={3} maxLength={1000} value={chatText} onChange={e => setChatText(e.target.value)} placeholder="Hi, I’m contacting you about your vehicle…" required /></label>{chatError && <p className="error">{chatError}</p>}<button className="visitor-submit-button" disabled={chatSending || !chatText.trim()}>{chatSending ? "Sending…" : chatThread ? "Send message" : "Start chat"} <span>→</span></button></form>
          <small className="visitor-chat-privacy">Your chat is linked to this QR. Your phone number is not shared.</small>
        </section>
        <section className="visitor-report-card high-alert-card">
          <div className="visitor-report-heading">
            <div className="visitor-report-icon">!</div>
            <div><p className="visitor-kicker">URGENT ASSISTANCE</p><h2>Need the owner’s immediate attention?</h2><p>Save an urgent alert to the vehicle’s ParkMate inbox.</p></div>
          </div>
          {highSent ? <p className="success">Urgent alert saved. The owner can view it in the Alerts tab when ParkMate is open.</p> : <button type="button" className="visitor-submit-button" disabled={highSending} onClick={sendHighLevelAlert}>{highSending ? 'Saving urgent alert…' : 'Send High-Level Alert'} <span>!</span></button>}
          {highError && <p className="error">{highError}</p>}
          <small>Use only for urgent situations. Please do not send repeated alerts.</small>
        </section>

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

        <details className="visitor-abuse">
          <summary><span>⚑</span> Report abuse or suspicious content <span className="visitor-abuse-chevron">＋</span></summary>
          {abuseSent ? <div className="visitor-abuse-success"><b>Report submitted</b><p>Thank you. Your report has been recorded for review.</p></div> : <form className="visitor-abuse-form" onSubmit={reportAbuse}>
            <p>Use this form to report misuse of this QR page, suspicious content or a privacy concern.</p>
            <label>Reason
              <select value={abuseReason} onChange={e => setAbuseReason(e.target.value)}>
                <option>Inappropriate or misleading content</option>
                <option>Privacy or personal information concern</option>
                <option>Spam or suspicious activity</option>
                <option>QR code misuse</option>
                <option>Other concern</option>
              </select>
            </label>
            <label>Your name <span className="visitor-abuse-optional">optional</span>
              <input type="text" maxLength={60} value={abuseReporterName} onChange={e => setAbuseReporterName(e.target.value)} placeholder="Your name (optional)" />
            </label>
            <label>Additional details <span className="visitor-abuse-optional">optional</span>
              <textarea rows={3} maxLength={500} value={abuseDetails} onChange={e => setAbuseDetails(e.target.value)} placeholder="Tell us briefly what happened…" />
            </label>
            {abuseError && <p className="error">{abuseError}</p>}
            <button className="visitor-abuse-submit" disabled={abuseSending}>{abuseSending ? 'Submitting…' : 'Submit abuse report'}</button>
          </form>}
        </details>
      </>}

      <footer className="visitor-footer">
        <div className="visitor-footer-brand"><span className="visitor-footer-mark">P</span><span>ParkMate QR</span></div>
        <p><span>🔒</span> Your privacy matters. Contact details are shown only when the owner chooses to share them.</p>
        <a className="app-download-link visitor-download-link" href="https://github.com/aqiffarooqui-dot/ParkMate-QR/releases/download/parkmate-v1.2.10-beta.7/ParkMate-Companion.apk">↓ Get the ParkMate Android app</a>
        <small>SMARTER PARKING. BETTER TOGETHER.</small>
      </footer>
    </section>
  </main>
}
