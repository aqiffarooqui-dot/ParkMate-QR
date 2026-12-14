import { doc, onSnapshot, setDoc } from 'firebase/firestore'
import { db } from './firebase'
import type { FeatureFlags, PremiumFeatureKey, Subscription } from './premiumService'

export type UserFeatureOverrides = Partial<Record<PremiumFeatureKey, boolean>>

export function subscribeUserFeatureOverrides(uid: string, callback: (overrides: UserFeatureOverrides) => void, onError: (error: Error) => void) {
  return onSnapshot(doc(db, 'userFeatureAccess', uid), snapshot => {
    const data = snapshot.exists() ? snapshot.data().overrides as UserFeatureOverrides | undefined : undefined
    callback(data || {})
  }, onError)
}

export async function saveUserFeatureOverrides(uid: string, overrides: UserFeatureOverrides) {
  await setDoc(doc(db, 'userFeatureAccess', uid), { uid, overrides, updatedAt: Date.now() })
}

const PLAN_FEATURES: Record<NonNullable<Subscription['plan']>, PremiumFeatureKey[]> = {
  free: [],
  basic: ['smartParking', 'qrStudio'],
  plus: ['smartParking', 'emergencyAlerts', 'qrStudio', 'multipleVehicles'],
  pro: ['smartParking', 'emergencyAlerts', 'qrStudio', 'multipleVehicles', 'vehicleCare', 'vehicleSecurity', 'qrAnalytics', 'personalization'],
}

export function hasPremiumFeature(
  feature: PremiumFeatureKey,
  subscription: Subscription | null,
  globalFlags: FeatureFlags | null,
  overrides: UserFeatureOverrides = {},
): boolean {
  // Global rollout is the master switch; a per-user grant cannot bypass an admin kill switch.
  if (globalFlags && globalFlags[feature] === false) return false
  const active = !!subscription?.active && (subscription.expiresAt ?? 0) > Date.now()
  if (overrides[feature] === false) return false
  if (overrides[feature] === true) return true
  return active && PLAN_FEATURES[subscription?.plan || 'free'].includes(feature)
}

export function getPlanVehicleLimit(subscription: Subscription | null, globalFlags: FeatureFlags | null, overrides: UserFeatureOverrides = {}) {
  if (!hasPremiumFeature('multipleVehicles', subscription, globalFlags, overrides)) return 1
  return subscription?.plan === 'pro' ? 10 : 3
}
