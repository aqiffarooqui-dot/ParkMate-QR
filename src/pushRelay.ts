import { getMessaging, getToken, isSupported } from 'firebase/messaging'
import { doc, setDoc } from 'firebase/firestore'
import { app, auth, db } from './firebase'

export async function enableParkMateNotifications(uid: string) {
  if (!('Notification' in window) || !('serviceWorker' in navigator)) throw new Error('This browser does not support web push notifications.')
  const permission = Notification.permission === 'granted' ? 'granted' : await Notification.requestPermission()
  if (permission !== 'granted') throw new Error('Notification permission was not granted. Enable notifications in your browser settings.')
  if (!(await isSupported())) throw new Error('Firebase web messaging is not supported in this browser.')
  if (!import.meta.env.VITE_FIREBASE_VAPID_KEY) throw new Error('Web push is not configured for this build. Please refresh after the latest deployment.')
  const registration = await navigator.serviceWorker.ready
  const token = await getToken(getMessaging(app), { vapidKey: import.meta.env.VITE_FIREBASE_VAPID_KEY, serviceWorkerRegistration: registration })
  if (!token) throw new Error('Could not register this browser for ParkMate notifications.')
  await setDoc(doc(db, 'users', uid, 'devices', 'web_' + token.slice(0, 32)), { fcmToken: token, updatedAt: Date.now() }, { merge: true })
  return true
}

const relayUrl = import.meta.env.VITE_PARKMATE_EVENT_RELAY_URL

/**
 * Best-effort fast push path. Firestore remains the source of truth and the
 * scheduled GitHub worker remains the retry/fallback path.
 */
export async function notifyParkMateRelay(kind: 'CHAT_MESSAGE' | 'PARKING_REPORT' | 'HIGH_LEVEL_ALERT' | 'ADMIN_ALERT' | 'ADMIN_CONVERSATION_MESSAGE' | 'ADMIN_ACTIVITY' | 'ADMIN_DIRECT_MESSAGE' | 'ADMIN_BROADCAST', path: string): Promise<boolean> {
  if (!relayUrl) {
    console.error('ParkMate relay NOT SENT: VITE_PARKMATE_EVENT_RELAY_URL is empty in this website build.', { kind, path })
    return false
  }

  try {
    await auth.authStateReady()
    const user = auth.currentUser
    if (!user) {
      console.error('ParkMate relay NOT SENT: Firebase identity is missing after auth initialization.', { kind, path })
      return false
    }

    const idToken = await user.getIdToken()
    const body = JSON.stringify({ kind, path, idToken })
    console.info('ParkMate relay dispatch starting:', { kind, path, uid: user.uid })
    await fetch(relayUrl, {
      method: 'POST',
      mode: 'no-cors',
      redirect: 'follow',
      credentials: 'omit',
      cache: 'no-store',
      headers: { 'Content-Type': 'text/plain;charset=utf-8' },
      body,
      keepalive: true,
    })
    // no-cors intentionally hides the Apps Script response. This confirms only
    // that the browser queued the request, not that FCM delivered the message.
    console.info('ParkMate relay request handed to browser:', { kind, path })
    return true
  } catch (error) {
    // Retry the hand-off with sendBeacon if fetch is interrupted during navigation.
    try {
      const body = JSON.stringify({ kind, path, idToken: await auth.currentUser?.getIdToken() })
      const queued = typeof navigator !== 'undefined' && navigator.sendBeacon
        ? navigator.sendBeacon(relayUrl, new Blob([body], { type: 'text/plain;charset=utf-8' }))
        : false
      if (queued) {
        console.warn('ParkMate relay handed to sendBeacon after fetch error:', { kind, path })
        return true
      }
    } catch (beaconError) {
      console.error('ParkMate sendBeacon fallback failed:', beaconError)
    }
    console.error('ParkMate relay request failed before reaching Apps Script:', { kind, path, error })
    return false
  }
}
