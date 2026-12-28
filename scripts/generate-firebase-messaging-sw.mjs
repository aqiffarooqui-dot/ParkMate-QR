import { mkdir, writeFile } from 'node:fs/promises'
import { resolve } from 'node:path'

const keys = ['VITE_FIREBASE_API_KEY', 'VITE_FIREBASE_AUTH_DOMAIN', 'VITE_FIREBASE_PROJECT_ID', 'VITE_FIREBASE_MESSAGING_SENDER_ID', 'VITE_FIREBASE_APP_ID']
const missing = keys.filter(key => !process.env[key])
if (missing.length) {
  console.warn('ParkMate web push service worker not generated; missing Firebase build values: ' + missing.join(', '))
  process.exit(0)
}
const config = Object.fromEntries(keys.map(key => [key.replace('VITE_FIREBASE_', '').replace('MESSAGING_SENDER_ID', 'messagingSenderId').replace('API_KEY', 'apiKey').replace('AUTH_DOMAIN', 'authDomain').replace('PROJECT_ID', 'projectId').replace('APP_ID', 'appId'), process.env[key]]))
config.storageBucket = process.env.VITE_FIREBASE_STORAGE_BUCKET || ''
const source = `importScripts('https://www.gstatic.com/firebasejs/12.0.0/firebase-app-compat.js')
importScripts('https://www.gstatic.com/firebasejs/12.0.0/firebase-messaging-compat.js')

firebase.initializeApp(${JSON.stringify(config)})
const messaging = firebase.messaging()

messaging.onBackgroundMessage(payload => {
  // FCM automatically displays notification payloads in the background.
  // This fallback covers data-only messages without creating duplicate notices.
  if (payload.notification) return
  const data = payload.data || {}
  const title = data.title || 'ParkMate notification'
  self.registration.showNotification(title, {
    body: data.body || 'You have a new ParkMate update.',
    icon: '/favicon.ico',
    data,
    tag: data.threadId ? 'parkmate-chat-' + data.threadId : 'parkmate-update',
  })
})

self.addEventListener('notificationclick', event => {
  event.notification.close()
  const data = event.notification.data || {}
  const target = data.token ? new URL('/v/' + encodeURIComponent(data.token), self.location.origin).href : self.location.origin
  event.waitUntil((async () => {
    const windows = await clients.matchAll({ type: 'window', includeUncontrolled: true })
    for (const client of windows) {
      if ('focus' in client) {
        if ('navigate' in client) await client.navigate(target)
        return client.focus()
      }
    }
    return clients.openWindow(target)
  })())
})
`
await mkdir(resolve('dist'), { recursive: true })
await writeFile(resolve('dist/firebase-messaging-sw.js'), source, 'utf8')
console.log('Generated root-scoped Firebase Messaging service worker.')
