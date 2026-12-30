import { addDoc, collection, doc, getDoc, limit, onSnapshot, orderBy, query, setDoc, updateDoc, where } from 'firebase/firestore'
import { db } from './firebase'
import { notifyParkMateRelay } from './pushRelay'

export type PremiumPlan = 'basic' | 'plus' | 'pro'
export type PremiumRequest = { id: string; uid: string; email: string; plan: PremiumPlan; amount: number; utr: string; note?: string; status: 'pending' | 'approved' | 'rejected'; createdAt: number; reviewedAt?: number }
export type Subscription = { uid: string; plan: PremiumPlan | 'free'; active: boolean; startedAt?: number; expiresAt?: number; updatedAt?: number; manual?: boolean }
export type PaymentConfig = { upiId?: string; payeeName?: string; instructions?: string }

export const PREMIUM_PLANS = {
  basic: { name: 'Basic', amount: 10, features: ['Extended parking history (10 saved locations)', 'Enhanced parking alerts', 'Basic QR customisation'] },
  plus: { name: 'Plus', amount: 20, features: ['Everything in Basic', 'Up to 3 vehicles', 'Priority alerts', 'Advanced parking history'] },
  pro: { name: 'Pro', amount: 30, features: ['Everything in Plus', 'Up to 10 vehicles', 'Vehicle Care & Expense Tracker', 'Five premium launcher icons', 'Premium app themes', 'Advanced activity reports'] },
} as const

export function subscribeMyPremium(uid: string, callback: (value: Subscription | null) => void, onError: (error: Error) => void) {
  return onSnapshot(doc(db, 'subscriptions', uid), snap => callback(snap.exists() ? snap.data() as Subscription : null), onError)
}
export function subscribePaymentConfig(callback: (value: PaymentConfig) => void, onError: (error: Error) => void) {
  return onSnapshot(doc(db, 'appConfig', 'payment'), snap => callback(snap.exists() ? snap.data() as PaymentConfig : {}), onError)
}
export function subscribeMyRequests(uid: string, callback: (items: PremiumRequest[]) => void, onError: (error: Error) => void) {
  const q = query(collection(db, 'premiumRequests'), where('uid', '==', uid), limit(10))
  return onSnapshot(q, snap => callback(snap.docs.map(d => ({ id: d.id, ...d.data() }) as PremiumRequest).sort((a, b) => b.createdAt - a.createdAt)), onError)
}
export async function submitPremiumRequest(input: Omit<PremiumRequest, 'id' | 'status' | 'createdAt'>) {
  const request = await addDoc(collection(db, 'premiumRequests'), { ...input, status: 'pending', createdAt: Date.now() })
  void notifyParkMateRelay('ADMIN_ACTIVITY', request.path)
  return request
}
export function subscribeAllPremiumRequests(callback: (items: PremiumRequest[]) => void, onError: (error: Error) => void) {
  const q = query(collection(db, 'premiumRequests'), orderBy('createdAt', 'desc'), limit(200))
  return onSnapshot(q, snap => callback(snap.docs.map(d => ({ id: d.id, ...d.data() }) as PremiumRequest)), onError)
}
export async function savePaymentConfig(config: PaymentConfig) {
  await setDoc(doc(db, 'appConfig', 'payment'), { ...config, updatedAt: Date.now() }, { merge: true })
}
export async function reviewPremiumRequest(request: PremiumRequest, approve: boolean, plan: PremiumPlan = request.plan) {
  const now = Date.now()
  if (approve) {
    const existing = await getDoc(doc(db, 'subscriptions', request.uid))
    const old = existing.exists() ? existing.data() as Subscription : null
    const start = old?.active && (old.expiresAt ?? 0) > now ? old.expiresAt! : now
    await setDoc(doc(db, 'subscriptions', request.uid), { uid: request.uid, plan, active: true, startedAt: now, expiresAt: start + 30 * 86400000, updatedAt: now, manual: true })
  }
  await updateDoc(doc(db, 'premiumRequests', request.id), { status: approve ? 'approved' : 'rejected', reviewedAt: now, ...(approve ? { approvedPlan: plan } : {}) })
}
export async function setUserPremium(uid: string, plan: PremiumPlan | 'free', active: boolean) {
  const now = Date.now()
  if (!active || plan === 'free') {
    await setDoc(doc(db, 'subscriptions', uid), { uid, plan: 'free', active: false, updatedAt: now, manual: true }, { merge: true })
    return
  }
  const current = await getDoc(doc(db, 'subscriptions', uid))
  const old = current.exists() ? current.data() as Subscription : null
  const start = old?.active && (old.expiresAt ?? 0) > now ? old.expiresAt! : now
  await setDoc(doc(db, 'subscriptions', uid), { uid, plan, active: true, startedAt: now, expiresAt: start + 30 * 86400000, updatedAt: now, manual: true })
}

export type UserProfile = { uid: string; email: string; displayName?: string; updatedAt?: number; createdAt?: number }
export function subscribeAllUserProfiles(callback: (items: UserProfile[]) => void, onError: (error: Error) => void) {
  // Include legacy profile records that do not have updatedAt yet.
  const q = query(collection(db, 'userProfiles'), limit(500))
  return onSnapshot(q, snap => callback(snap.docs.map(d => d.data() as UserProfile).sort((a, b) => (b.updatedAt ?? b.createdAt ?? 0) - (a.updatedAt ?? a.createdAt ?? 0))), onError)
}
export async function syncUserProfile(uid: string, email: string, displayName?: string) {
  const ref = doc(db, 'userProfiles', uid)
  const snap = await getDoc(ref)
  const now = Date.now()
  if (snap.exists()) await updateDoc(ref, { email, displayName: displayName || '', updatedAt: now })
  else await setDoc(ref, { uid, email, displayName: displayName || '', createdAt: now, updatedAt: now })
}


export type PremiumFeatureKey =
  | 'smartParking' | 'emergencyAlerts' | 'qrStudio' | 'multipleVehicles'
  | 'vehicleCare' | 'vehicleSecurity' | 'qrAnalytics' | 'personalization' | 'appIcons'
export type FeatureFlags = Record<PremiumFeatureKey, boolean>
export const DEFAULT_FEATURE_FLAGS: FeatureFlags = {
  smartParking: true, emergencyAlerts: true, qrStudio: true, multipleVehicles: true,
  vehicleCare: true, vehicleSecurity: true, qrAnalytics: true, personalization: true, appIcons: true,
}
export const PREMIUM_FEATURES: Array<{ key: PremiumFeatureKey; name: string; description: string; phase: string }> = [
  { key: 'smartParking', name: 'Smart Parking Intelligence', description: 'Bluetooth parking capture, saved locations and parking insights.', phase: 'Smart Parking' },
  { key: 'emergencyAlerts', name: 'Advanced Emergency Alerts', description: 'High-priority visitor alerts, urgent notifications and alert escalation.', phase: 'Safety' },
  { key: 'qrStudio', name: 'Premium QR Studio', description: 'Custom QR layouts, printable stickers and enhanced QR presentation.', phase: 'QR Experience' },
  { key: 'multipleVehicles', name: 'Multiple Vehicle Management', description: 'Plan-based vehicle limits and expanded garage management.', phase: 'Garage' },
  { key: 'vehicleCare', name: 'Vehicle Care & Reminders', description: 'Insurance, PUC, service and document expiry reminders.', phase: 'Vehicle Care' },
  { key: 'vehicleSecurity', name: 'Vehicle Security Tools', description: 'Trusted contacts, incident timeline and suspicious activity tools.', phase: 'Safety' },
  { key: 'qrAnalytics', name: 'QR Scan Analytics', description: 'Scan trends and visitor action statistics with privacy safeguards.', phase: 'Insights' },
  { key: 'personalization', name: 'Premium Personalization', description: 'Premium themes, notification preferences and app appearance options.', phase: 'Personalization' },
  { key: 'appIcons', name: 'Premium App Icons', description: 'Five exclusive launcher icon designs for ParkMate Pro members.', phase: 'Personalization' },
]
export function subscribeFeatureFlags(callback: (flags: FeatureFlags) => void, onError: (error: Error) => void) {
  return onSnapshot(doc(db, 'appConfig', 'featureFlags'), snapshot => {
    const saved = snapshot.exists() ? snapshot.data().flags as Partial<FeatureFlags> | undefined : undefined
    callback({ ...DEFAULT_FEATURE_FLAGS, ...(saved || {}) })
  }, onError)
}
export async function saveFeatureFlags(flags: FeatureFlags) {
  await setDoc(doc(db, 'appConfig', 'featureFlags'), { flags, updatedAt: Date.now() }, { merge: true })
}


export type UserAccountAccess = { uid: string; enabled: boolean; updatedAt: number; updatedBy: string }
export async function setUserAccountAccess(uid: string, enabled: boolean, adminUid: string) {
  await setDoc(doc(db, 'accountAccess', uid), { uid, enabled, updatedAt: Date.now(), updatedBy: adminUid }, { merge: true })
}
