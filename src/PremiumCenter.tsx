import { useEffect, useState } from 'react'
import { QRCodeCanvas } from 'qrcode.react'
import { PREMIUM_PLANS, subscribeMyPremium, subscribeMyRequests, subscribePaymentConfig, submitPremiumRequest, type PaymentConfig, type PremiumPlan, type PremiumRequest, type Subscription } from './premiumService'

export default function PremiumCenter({ uid, email }: { uid: string; email: string }) {
  const [subscription, setSubscription] = useState<Subscription | null>(null)
  const [payment, setPayment] = useState<PaymentConfig>({})
  const [requests, setRequests] = useState<PremiumRequest[]>([])
  const [plan, setPlan] = useState<PremiumPlan>('basic')
  const [utr, setUtr] = useState('')
  const [note, setNote] = useState('')
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')
  const [notice, setNotice] = useState('')
  useEffect(() => subscribeMyPremium(uid, setSubscription, e => setError(e.message)), [uid])
  useEffect(() => subscribePaymentConfig(setPayment, e => setError(e.message)), [])
  useEffect(() => subscribeMyRequests(uid, setRequests, e => setError(e.message)), [uid])
  const active = !!subscription?.active && (subscription.expiresAt ?? 0) > Date.now()
  const pending = requests.some(r => r.status === 'pending')
  const selected = PREMIUM_PLANS[plan]
  const expires = subscription?.expiresAt ? new Date(subscription.expiresAt).toLocaleDateString() : ''
  const upiLink = payment.upiId ? 'upi://pay?pa=' + encodeURIComponent(payment.upiId) + '&pn=' + encodeURIComponent(payment.payeeName || 'ParkMate QR') + '&am=' + selected.amount.toFixed(2) + '&cu=INR&tn=' + encodeURIComponent('ParkMate ' + selected.name + ' 30 days') : ''
  async function submit() {
    setError(''); setNotice('')
    if (!payment.upiId) { setError('Admin has not configured the UPI ID yet. Please try later.'); return }
    if (utr.trim().length < 6) { setError('Enter a valid UPI transaction reference / UTR.'); return }
    setBusy(true)
    try {
      await submitPremiumRequest({ uid, email, plan, amount: selected.amount, utr: utr.trim(), note: note.trim() })
      setUtr(''); setNote(''); setNotice('Payment details submitted. Premium will activate after admin verification.')
    } catch (e) { setError(e instanceof Error ? e.message : 'Could not submit payment request.') }
    finally { setBusy(false) }
  }
  return <section className="premium-center">
    <div className="premium-heading"><div><p className="eyebrow">PARKMATE MEMBERSHIP</p><h2>Unlock Premium</h2><p className="muted">Simple monthly plans. Verified manually by the ParkMate admin.</p></div><span className={active ? 'premium-status active' : 'premium-status'}>{active ? 'PREMIUM ACTIVE' : 'FREE PLAN'}</span></div>
    <div className="premium-current"><div><small>CURRENT MEMBERSHIP</small><strong>{active ? String(subscription?.plan || 'Premium').toUpperCase() : 'FREE'}</strong><span>{active ? 'Valid until ' + expires : 'Choose a plan to unlock premium tools'}</span></div><span className="premium-crown">✦</span></div>
    <div className="premium-plans">{(Object.entries(PREMIUM_PLANS) as [PremiumPlan, typeof PREMIUM_PLANS[PremiumPlan]][]).map(([key, item]) => <button type="button" key={key} className={plan === key ? 'premium-plan selected' : 'premium-plan'} onClick={() => setPlan(key)}><span className="premium-plan-name">{item.name}</span><strong>₹{item.amount}<small>/ 30 days</small></strong><ul>{item.features.map(feature => <li key={feature}>{feature}</li>)}</ul><span className="premium-select">{plan === key ? 'Selected' : 'Choose plan'}</span></button>)}</div>
    <div className="premium-payment"><div><p className="eyebrow">MANUAL UPI PAYMENT</p><h3>Pay ₹{selected.amount} for {selected.name}</h3><p className="muted">Pay using any UPI app, then submit your UTR/reference number below. Your plan starts after approval.</p></div>
      {payment.upiId ? <div className="upi-details"><div><small>PAY TO UPI ID</small><b>{payment.upiId}</b>{payment.payeeName && <span>{payment.payeeName}</span>}<div className="premium-upi-qr"><QRCodeCanvas value={upiLink} size={132} level="M" includeMargin /></div></div><button type="button" className="secondary compact" onClick={() => navigator.clipboard?.writeText(payment.upiId || '')}>Copy UPI ID</button><a className="premium-pay-link" href={upiLink}>Open UPI app · ₹{selected.amount}</a></div> : <p className="premium-waiting">UPI payment details will appear here once configured by admin.</p>}
      {payment.instructions && <p className="premium-instructions">{payment.instructions}</p>}
      <div className="premium-submit-grid"><label>UPI UTR / transaction reference<input value={utr} onChange={e => setUtr(e.target.value)} placeholder="Enter UPI transaction reference" maxLength={40}/></label><label>Payment note <span className="optional">optional</span><input value={note} onChange={e => setNote(e.target.value)} placeholder="Any payment detail"/></label></div>
      <button disabled={busy || pending || !payment.upiId} onClick={submit}>{busy ? 'Submitting…' : pending ? 'Payment verification pending' : 'Submit payment for verification'}</button>
      {error && <p className="error">{error}</p>}{notice && <p className="success">{notice}</p>}
    </div>
    {requests.length > 0 && <div className="premium-history"><h3>Payment requests</h3>{requests.map(item => <div className="premium-history-row" key={item.id}><span>{PREMIUM_PLANS[item.plan].name} · ₹{item.amount}</span><b className={'premium-request-status '+item.status}>{item.status}</b><small>{new Date(item.createdAt).toLocaleString()} · UTR {item.utr}</small></div>)}</div>}
  </section>
}
