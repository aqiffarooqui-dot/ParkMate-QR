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
export async function notifyParkMateRelay(kind: 'CHAT_MESSAGE' | 'PARKING_REPORT' | 'HIGH_LEVEL_ALERT' | 'ADMIN_ALERT' | 'ADMIN_CONVERSATION_MESSAGE' | 'ADMIN_ACTIVITY', path: string) {
  if (!relayUrl) {
    console.warn('ParkMate push relay is not configured in this website build (VITE_PARKMATE_EVENT_RELAY_URL is empty).')
    return
  }

  try {
    await auth.authStateReady()
    const user = auth.currentUser
    if (!user) {
      console.warn('ParkMate push relay skipped: no signed-in Firebase identity is available for', kind)
      return
    }

    const idToken = await user.getIdToken()
    await fetch(relayUrl, {
      method: 'POST',
      mode: 'no-cors',
      headers: { 'Content-Type': 'text/plain;charset=utf-8' },
      body: JSON.stringify({ kind, path, idToken }),
      keepalive: true,
    })
    // no-cors intentionally hides the response; this confirms only that the
    // browser accepted the request, not that Apps Script or FCM delivered it.
    console.info('ParkMate push relay request queued:', kind)
  } catch (error) {
    // The periodic GitHub Actions worker is the fallback; never fail a chat/report
    // submission just because the best-effort push relay is unavailable.
    console.warn('ParkMate push relay unavailable; scheduled fallback will retry.', error)
  }
}
