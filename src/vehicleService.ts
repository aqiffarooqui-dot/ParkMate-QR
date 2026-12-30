import { addDoc, collection, collectionGroup, deleteDoc, doc, getDoc, getDocs, limit, onSnapshot, orderBy, query, setDoc, updateDoc, where, writeBatch } from 'firebase/firestore'
import { auth, db } from './firebase'
import { signInAnonymously } from 'firebase/auth'
import { notifyParkMateRelay } from './pushRelay'
import type { ParkingLocation, ParkingReport, Vehicle, VehicleInput } from './types'

const vehicleCollection = (uid: string) => collection(db, 'users', uid, 'vehicles')
const publicVehicleDoc = (token: string) => doc(db, 'publicVehicles', token)
const reportsCollection = (token: string) => collection(db, 'publicVehicles', token, 'reports')

export type AbuseReport = {
  id: string
  token: string
  reason: string
  details: string
  reporterName?: string
  reporterUid?: string
  reporterEmail?: string
  createdAt: number
  status?: 'reviewed' | 'resolved' | 'dismissed'
  reviewedAt?: number
  owner?: { uid: string; email: string; displayName: string; vehicleDisplayName?: string; registration: string; makeModel: string; type: string; color: string }
  ownerLookupError?: string
}

function publicVehicleData(vehicle: Vehicle, vehicleId: string) {
  const showPhone = vehicle.showPhone ?? false
  const showCall = vehicle.showCall ?? vehicle.shareContact ?? false
  const showSms = vehicle.showSms ?? vehicle.shareContact ?? false
  const showWhatsApp = vehicle.showWhatsApp ?? vehicle.shareContact ?? false
  const hasContactAction = showPhone || showCall || showSms || showWhatsApp
  return {
    vehicleId,
    registration: vehicle.registration,
    type: vehicle.type || 'Car',
    makeModel: vehicle.makeModel || 'Vehicle',
    color: vehicle.color || '',
    ...(hasContactAction && vehicle.contactPhone?.trim() ? { contactPhone: vehicle.contactPhone.trim() } : {}),
    showPhone,
    showCall,
    showSms,
    showWhatsApp,
    updatedAt: Date.now(),
  }
}

export function subscribeVehicles(uid: string, callback: (vehicles: Vehicle[]) => void, onError: (error: Error) => void) {
  return onSnapshot(vehicleCollection(uid), snapshot => {
    const vehicles = snapshot.docs.map(item => ({ id: item.id, ...item.data() }) as Vehicle)
    callback(vehicles.sort((a, b) => (b.createdAt ?? 0) - (a.createdAt ?? 0)))
  }, onError)
}

export async function addVehicle(uid: string, input: VehicleInput) {
  const now = Date.now()
  await addDoc(vehicleCollection(uid), { ...input, createdAt: now, updatedAt: now })
}

export async function editVehicle(uid: string, id: string, input: VehicleInput) {
  const vehicleRef = doc(db, 'users', uid, 'vehicles', id)
  const saved = await getDoc(vehicleRef)
  if (!saved.exists()) throw new Error('Vehicle was not found. Refresh your Garage and try again.')
  const safeInput = Object.fromEntries(Object.entries(input).filter(([, value]) => value !== undefined)) as VehicleInput
  const vehicle = { id, ...saved.data(), ...safeInput } as Vehicle
  const batch = writeBatch(db)
  batch.update(vehicleRef, { ...safeInput, updatedAt: Date.now() })
  if (vehicle.qrToken && !vehicle.qrDisabled) {
    batch.set(publicVehicleDoc(vehicle.qrToken), publicVehicleData(vehicle, id))
  }
  await batch.commit()
}

export async function updateVehicleContactSettings(uid: string, id: string, settings: Pick<Vehicle, 'contactPhone' | 'showPhone' | 'showCall' | 'showSms' | 'showWhatsApp'>) {
  const vehicleRef = doc(db, 'users', uid, 'vehicles', id)
  const saved = await getDoc(vehicleRef)
  if (!saved.exists()) throw new Error('Vehicle was not found. Refresh your Garage and try again.')
  const safeSettings = Object.fromEntries(Object.entries(settings).filter(([, value]) => value !== undefined))
  const patch = { ...safeSettings, shareContact: !!(settings.showPhone || settings.showCall || settings.showSms || settings.showWhatsApp), updatedAt: Date.now() }
  const vehicle = { id, ...saved.data(), ...patch } as Vehicle
  const batch = writeBatch(db)
  batch.update(vehicleRef, patch)
  if (vehicle.qrToken && !vehicle.qrDisabled) batch.set(publicVehicleDoc(vehicle.qrToken), publicVehicleData(vehicle, id))
  await batch.commit()
}

export async function removeVehicle(uid: string, id: string, qrToken?: string) {
  const vehicleRef = doc(db, 'users', uid, 'vehicles', id)
  const vehicleSnapshot = await getDoc(vehicleRef)
  if (qrToken && vehicleSnapshot.exists() && !vehicleSnapshot.data().qrDisabled) await deleteDoc(publicVehicleDoc(qrToken))
  await deleteDoc(vehicleRef)
}

export async function createVehicleQR(uid: string, vehicle: Vehicle) {
  const token = vehicle.qrToken || crypto.randomUUID().replace(/-/g, '')
  await updateDoc(doc(db, 'users', uid, 'vehicles', vehicle.id), { qrToken: token, qrDisabled: false, updatedAt: Date.now() })
  await setDoc(publicVehicleDoc(token), publicVehicleData({ ...vehicle, qrToken: token }, vehicle.id))
  return token
}

export async function disableVehicleQR(uid: string, vehicle: Vehicle) {
  if (!vehicle.qrToken || vehicle.qrDisabled) return
  await deleteDoc(publicVehicleDoc(vehicle.qrToken))
  await updateDoc(doc(db, 'users', uid, 'vehicles', vehicle.id), { qrDisabled: true, updatedAt: Date.now() })
}

export async function regenerateVehicleQR(uid: string, vehicle: Vehicle) {
  const token = crypto.randomUUID().replace(/-/g, '')
  if (vehicle.qrToken && !vehicle.qrDisabled) await deleteDoc(publicVehicleDoc(vehicle.qrToken))
  await updateDoc(doc(db, 'users', uid, 'vehicles', vehicle.id), { qrToken: token, qrDisabled: false, updatedAt: Date.now() })
  await setDoc(publicVehicleDoc(token), publicVehicleData({ ...vehicle, qrToken: token }, vehicle.id))
  return token
}

export async function getPublicVehicle(token: string) {
  const snapshot = await getDoc(publicVehicleDoc(token))
  return snapshot.exists() ? snapshot.data() as Omit<Vehicle, 'id' | 'notes'> & { vehicleId: string } : null
}

export async function migratePublicQrOwnerUid(vehicles: Vehicle[]) {
  await Promise.all(vehicles.filter(vehicle => vehicle.qrToken && !vehicle.qrDisabled).map(async vehicle => {
    const ref = publicVehicleDoc(vehicle.qrToken!)
    const snapshot = await getDoc(ref)
    if (snapshot.exists() && Object.prototype.hasOwnProperty.call(snapshot.data(), 'ownerUid')) {
      // Remove the legacy Firebase UID from publicly readable QR documents.
      await setDoc(ref, publicVehicleData(vehicle, vehicle.id))
    }
  }))
}

export async function submitParkingReport(token: string, category: string, message: string) {
  // The instant relay verifies the visitor's Firebase identity before routing
  // a report to the vehicle owner. Never silently create an unrouteable report.
  const user = auth.currentUser ?? (await signInAnonymously(auth)).user
  const report = await addDoc(reportsCollection(token), {
    category, message: message.trim(), reporterUid: user.uid, createdAt: Date.now(),
  })
  await notifyParkMateRelay(category === 'HIGH_LEVEL_ALERT' ? 'HIGH_LEVEL_ALERT' : 'PARKING_REPORT', report.path)
}

export function subscribeReports(token: string, callback: (reports: ParkingReport[]) => void, onError: (error: Error) => void) {
  const recentReports = query(reportsCollection(token), orderBy('createdAt', 'desc'), limit(50))
  return onSnapshot(recentReports, snapshot => {
    callback(snapshot.docs.map(item => ({ id: item.id, ...item.data() }) as ParkingReport))
  }, onError)
}

export async function submitAbuseReport(token: string, reason: string, details: string, reporterName = '') {
  // Public QR visitors may be signed out. Create an anonymous Firebase identity
  // so the relay can authenticate and route the report to the admin devices.
  const reporter = auth.currentUser ?? (await signInAnonymously(auth)).user
  const resolvedName = reporterName.trim() || reporter.displayName?.trim() || ''
  const report = await addDoc(collection(db, 'publicAbuseReports'), {
    token,
    reason,
    details: details.trim(),
    ...(resolvedName ? { reporterName: resolvedName.slice(0, 60) } : {}),
    reporterUid: reporter.uid,
    ...(reporter.email ? { reporterEmail: reporter.email } : {}),
    createdAt: Date.now(),
  })
  await notifyParkMateRelay('ADMIN_ACTIVITY', report.path)
}

type QROwner = NonNullable<AbuseReport['owner']>

export async function resolveAbuseReportOwners(reports: AbuseReport[]): Promise<AbuseReport[]> {
  if (!reports.length) return reports
  // Use the same private account registry shown in Admin → Users & plans.
  // The collection-group token query is the fast path; direct per-user vehicle
  // reads provide a fallback when collection-group rules or indexes block it.
  let profiles: Array<{ uid: string; email?: string; displayName?: string }> = []
  try {
    const profileSnapshot = await getDocs(query(collection(db, 'userProfiles'), orderBy('updatedAt', 'desc'), limit(500)))
    profiles = profileSnapshot.docs.map(item => item.data() as { uid: string; email?: string; displayName?: string }).filter(item => !!item.uid)
  } catch {
    // The QR token lookup below can still resolve an owner without profile data.
  }

  return Promise.all(reports.map(async report => {
    try {
      const publicSnapshot = await getDoc(publicVehicleDoc(report.token))
      const publicVehicle = publicSnapshot.exists() ? publicSnapshot.data() : {}
      const vehicleId = typeof publicVehicle.vehicleId === 'string' ? publicVehicle.vehicleId : ''
      let vehicleData: Record<string, unknown> | null = null
      let matchedVehicleId = ''
      let uid = ''

      try {
        const matches = await getDocs(query(collectionGroup(db, 'vehicles'), where('qrToken', '==', report.token), limit(2)))
        const exactMatches = matches.docs.filter(item => item.data().qrToken === report.token)
        if (exactMatches.length > 1) throw new Error('This QR ID is linked to multiple vehicles. Alert blocked for safety.')
        if (exactMatches.length === 1) {
          vehicleData = exactMatches[0].data() as Record<string, unknown>
          matchedVehicleId = exactMatches[0].id
          const parts = exactMatches[0].ref.path.split('/')
          uid = parts.length === 4 && parts[0] === 'users' && parts[2] === 'vehicles' ? parts[1] : ''
        }
      } catch (lookupError) {
        if (lookupError instanceof Error && lookupError.message.includes('multiple vehicles')) throw lookupError
      }

      // Fallback: use the admin user registry and directly inspect the vehicle
      // document referenced by the public QR record. No owner data is exposed publicly.
      if ((!vehicleData || !uid) && vehicleId && profiles.length) {
        const candidates = await Promise.all(profiles.map(async profile => {
          try {
            const snapshot = await getDoc(doc(db, 'users', profile.uid, 'vehicles', vehicleId))
            return snapshot.exists() && snapshot.data().qrToken === report.token
              ? { uid: profile.uid, data: snapshot.data() as Record<string, unknown>, profile }
              : null
          } catch { return null }
        }))
        const found = candidates.filter((item): item is NonNullable<typeof item> => item !== null)
        if (found.length > 1) throw new Error('This QR ID is linked to multiple accounts. Alert blocked for safety.')
        if (found.length === 1) {
          uid = found[0].uid
          vehicleData = found[0].data
          matchedVehicleId = vehicleId
        }
      }

      if (!vehicleData || !uid) {
        return { ...report, owner: undefined, ownerLookupError: publicSnapshot.exists()
          ? 'QR ID was not found in the Active/Inactive Users vehicle records. Confirm the owner has synced their Garage.'
          : 'The public QR record has been removed and no matching private vehicle was found.' }
      }
      if (vehicleId && matchedVehicleId !== vehicleId) {
        return { ...report, owner: undefined, ownerLookupError: 'Private vehicle ID does not match the QR record. Alert blocked for safety.' }
      }

      const profile = profiles.find(item => item.uid === uid)
      const vehicle = vehicleData
      return {
        ...report,
        owner: {
          uid,
          email: profile?.email || 'Email unavailable',
          displayName: profile?.displayName?.trim() || 'Name not provided',
          vehicleDisplayName: typeof vehicle.displayName === 'string' ? vehicle.displayName : '',
          registration: typeof vehicle.registration === 'string' ? vehicle.registration : (typeof publicVehicle.registration === 'string' ? publicVehicle.registration : 'Unknown vehicle'),
          makeModel: typeof vehicle.makeModel === 'string' ? vehicle.makeModel : (typeof publicVehicle.makeModel === 'string' ? publicVehicle.makeModel : ''),
          type: typeof vehicle.type === 'string' ? vehicle.type : (typeof publicVehicle.type === 'string' ? publicVehicle.type : 'Unknown'),
          color: typeof vehicle.color === 'string' ? vehicle.color : (typeof publicVehicle.color === 'string' ? publicVehicle.color : ''),
        },
        ownerLookupError: undefined,
      }
    } catch (error) {
      return { ...report, owner: undefined, ownerLookupError: error instanceof Error ? error.message : 'QR owner lookup failed.' }
    }
  }))
}

export function subscribeAbuseReports(callback: (reports: AbuseReport[]) => void, onError: (error: Error) => void) {
  const reportsQuery = query(collection(db, 'publicAbuseReports'), orderBy('createdAt', 'desc'), limit(100))
  return onSnapshot(reportsQuery, snapshot => {
    callback(snapshot.docs.map(item => ({ id: item.id, ...item.data() }) as AbuseReport))
  }, onError)
}

export async function sendQROwnerAdminAlert(report: AbuseReport): Promise<{ emailStatus: string; owner: QROwner; conversationId: string }> {
  if (!report.owner?.uid) throw new Error('QR owner was not resolved. Alert was not sent.')
  const now = Date.now()
  const conversationId = report.id
  const conversationRef = doc(db, 'adminConversations', conversationId)
  const firstMessage = `An administrator has sent you a message about ${report.owner.registration}. Please reply here if you need help.`
  const existingConversation = await getDoc(conversationRef)
  if (existingConversation.exists()) {
    if (existingConversation.data().status !== 'open') throw new Error('This support conversation is already resolved and closed.')
    await updateDoc(conversationRef, { lastMessage: firstMessage, lastSenderRole: 'admin', lastMessageAt: now, updatedAt: now })
  } else {
    await setDoc(conversationRef, {
      uid: report.owner.uid,
      token: report.token,
      registration: report.owner.registration,
      reportId: report.id,
      status: 'open',
      createdAt: now,
      updatedAt: now,
      lastMessage: firstMessage,
      lastSenderRole: 'admin',
      lastMessageAt: now,
      emailStatus: report.owner.email && report.owner.email !== 'Email unavailable' ? 'pending' : 'no_owner_email',
    })
  }
  await addDoc(collection(conversationRef, 'messages'), {
    text: firstMessage,
    senderUid: auth.currentUser?.uid || '',
    senderRole: 'admin',
    createdAt: now,
  })
  const emailStatus = report.owner.email && report.owner.email !== 'Email unavailable' ? 'pending' : 'no_owner_email'
  const alert = await addDoc(collection(db, 'adminAlerts'), {
    uid: report.owner.uid,
    token: report.token,
    registration: report.owner.registration,
    ownerEmail: emailStatus === 'pending' ? report.owner.email : '',
    emailStatus,
    title: 'ParkMate support message',
    body: firstMessage,
    reportId: report.id,
    conversationId,
    createdAt: now,
  })
  await notifyParkMateRelay('ADMIN_ALERT', alert.path)
  return { owner: report.owner, emailStatus, conversationId }
}

export async function updateAbuseReportStatus(reportId: string, status: 'reviewed' | 'resolved' | 'dismissed') {
  const now = Date.now()
  const batch = writeBatch(db)
  batch.update(doc(db, 'publicAbuseReports', reportId), { status, reviewedAt: now })
  if (status === 'reviewed' || status === 'resolved') {
    const conversationRef = doc(db, 'adminConversations', reportId)
    const conversation = await getDoc(conversationRef)
    if (conversation.exists() && conversation.data().status === 'open') {
      batch.update(conversationRef, { status: 'resolved', closedAt: now, updatedAt: now })
    }
  }
  await batch.commit()
}

export async function deleteAbuseReport(reportId: string) {
  await deleteDoc(doc(db, 'publicAbuseReports', reportId))
}

export async function deleteAdminAlert(alertId: string) {
  await deleteDoc(doc(db, 'adminAlerts', alertId))
}


const parkingHistoryCollection = (uid: string, vehicleId: string) =>
  collection(db, 'users', uid, 'vehicles', vehicleId, 'parkingHistory')

export async function saveParkingLocation(uid: string, vehicleId: string, location: Omit<ParkingLocation, 'id'>) {
  await addDoc(parkingHistoryCollection(uid, vehicleId), location)
}

export async function deleteParkingLocation(uid: string, vehicleId: string, locationId: string) {
  await deleteDoc(doc(db, 'users', uid, 'vehicles', vehicleId, 'parkingHistory', locationId))
}

export function subscribeParkingHistory(uid: string, vehicleId: string, callback: (items: ParkingLocation[]) => void, onError: (error: Error) => void) {
  const historyQuery = query(parkingHistoryCollection(uid, vehicleId), orderBy('createdAt', 'desc'), limit(10))
  return onSnapshot(historyQuery, snapshot => {
    callback(snapshot.docs.map(item => ({ id: item.id, ...item.data() }) as ParkingLocation))
  }, onError)
}

export async function submitHighLevelAlert(token: string) {
  // Public urgent alerts need a verified Firebase identity for the event relay.
  let user = auth.currentUser
  if (!user) user = (await signInAnonymously(auth)).user
  const report = await addDoc(reportsCollection(token), {
    category: 'HIGH_LEVEL_ALERT',
    message: 'A visitor has requested urgent attention. Please check your vehicle immediately.',
    reporterUid: user.uid,
    createdAt: Date.now(),
  })
  await notifyParkMateRelay('HIGH_LEVEL_ALERT', report.path)
}

export type QrAnalyticsEvent = { id: string; eventType: 'page_view' | 'call_click' | 'sms_click' | 'whatsapp_click'; createdAt: number }
const qrAnalyticsCollection = (token: string) => collection(db, 'publicVehicles', token, 'analytics')
export async function trackQrAnalytics(token: string, eventType: QrAnalyticsEvent['eventType']) {
  try { await addDoc(qrAnalyticsCollection(token), { eventType, createdAt: Date.now() }) } catch { /* Analytics must never block visitor actions. */ }
}
export function subscribeQrAnalytics(token: string, callback: (events: QrAnalyticsEvent[]) => void, onError: (error: Error) => void) {
  const since = Date.now() - 30 * 24 * 60 * 60 * 1000
  const recentEvents = query(qrAnalyticsCollection(token), where('createdAt', '>=', since), orderBy('createdAt', 'desc'), limit(500))
  return onSnapshot(recentEvents, snapshot => callback(snapshot.docs.map(item => ({ id: item.id, ...item.data() }) as QrAnalyticsEvent)), onError)
}
