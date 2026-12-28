import { auth } from './firebase'

const relayUrl = import.meta.env.VITE_PARKMATE_EVENT_RELAY_URL

/**
 * Best-effort fast push path. Firestore remains the source of truth and the
 * scheduled GitHub worker remains the retry/fallback path.
 */
export async function notifyParkMateRelay(kind: 'CHAT_MESSAGE' | 'PARKING_REPORT' | 'HIGH_LEVEL_ALERT' | 'ADMIN_ALERT', path: string) {
  if (!relayUrl) return
  const user = auth.currentUser
  if (!user) return
  try {
    const idToken = await user.getIdToken()
    await fetch(relayUrl, {
      method: 'POST',
      mode: 'no-cors',
      headers: { 'Content-Type': 'text/plain;charset=utf-8' },
      body: JSON.stringify({ kind, path, idToken }),
      keepalive: true,
    })
  } catch (error) {
    // The periodic GitHub Actions worker is the fallback; never fail a chat/report
    // submission just because the best-effort push relay is unavailable.
    console.warn('ParkMate push relay unavailable; scheduled fallback will retry.', error)
  }
}
