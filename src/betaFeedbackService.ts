import { addDoc, collection, doc, limit, onSnapshot, orderBy, query, updateDoc } from 'firebase/firestore'
import { db } from './firebase'
import { notifyParkMateRelay } from './pushRelay'

export type BetaFeedbackStatus = 'pending' | 'in_progress' | 'resolved'
export type BetaFeedbackReport = {
  id: string
  reporterUid: string
  reporterEmail: string
  reporterName: string
  category: 'Bug' | 'App crash' | 'Login / account' | 'AI feature' | 'Notifications' | 'QR / parking' | 'Performance' | 'Suggestion' | 'Other'
  title: string
  details: string
  appVersion: string
  platform: string
  deviceInfo: string
  createdAt: number
  status: BetaFeedbackStatus
  adminNotes?: string
  reviewedAt?: number
  emailStatus?: 'queued' | 'sent' | 'error'
}

const feedbackCollection = collection(db, 'betaFeedbackReports')

export async function submitBetaFeedback(input: {
  uid: string
  email: string
  name: string
  category: BetaFeedbackReport['category']
  title: string
  details: string
}) {
  const title = input.title.trim()
  const details = input.details.trim()
  if (!title || title.length > 100) throw new Error('Add a short title (maximum 100 characters).')
  if (details.length < 10 || details.length > 2000) throw new Error('Please describe the issue in 10–2000 characters.')
  const userAgent = typeof navigator === 'undefined' ? 'Unavailable' : navigator.userAgent.slice(0, 400)
  const platform = typeof navigator === 'undefined' ? 'Unknown' : (navigator.platform || 'Unknown').slice(0, 80)
  const report = await addDoc(feedbackCollection, {
    reporterUid: input.uid,
    reporterEmail: input.email.slice(0, 254),
    reporterName: input.name.slice(0, 80),
    category: input.category,
    title,
    details,
    appVersion: import.meta.env.VITE_APP_VERSION || 'Beta build',
    platform,
    deviceInfo: userAgent,
    createdAt: Date.now(),
    status: 'pending',
  })
  void notifyParkMateRelay('ADMIN_ACTIVITY', report.path)
}

export function subscribeBetaFeedback(callback: (items: BetaFeedbackReport[]) => void, onError: (error: Error) => void) {
  return onSnapshot(query(feedbackCollection, orderBy('createdAt', 'desc'), limit(200)), snapshot => {
    callback(snapshot.docs.map(item => ({ id: item.id, ...item.data() }) as BetaFeedbackReport))
  }, onError)
}

export async function updateBetaFeedback(reportId: string, status: BetaFeedbackStatus, adminNotes = '') {
  await updateDoc(doc(db, 'betaFeedbackReports', reportId), {
    status,
    adminNotes: adminNotes.trim().slice(0, 1000),
    reviewedAt: Date.now(),
  })
}
