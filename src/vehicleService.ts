import { addDoc, collection, deleteDoc, doc, getDoc, getDocs, limit, onSnapshot, orderBy, query, setDoc, updateDoc, where } from 'firebase/firestore'
import { db } from './firebase'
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
  createdAt: number
  status?: 'reviewed' | 'resolved' | 'dismissed'
  reviewedAt?: number
  owner?: { uid: string; email: string; displayName: string; registration: string; makeModel: string; type: string; color: string }
  ownerLookupError?: string
}

function publicVehicleData(vehicle: Vehicle, vehicleId: string, ownerUid: string) {
  const showPhone = vehicle.showPhone ?? false
  const showCall = vehicle.showCall ?? vehicle.shareContact ?? false
  const showSms = vehicle.showSms ?? vehicle.shareContact ?? false
  const showWhatsApp = vehicle.showWhatsApp ?? vehicle.shareContact ?? false
  const hasContactAction = showPhone || showCall || showSms || showWhatsApp
  return {
    vehicleId,
    ownerUid,
    registration: vehicle.registration,
    type: vehicle.type,
    makeModel: vehicle.makeModel,
    color: vehicle.color,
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
  const safeInput = Object.fromEntries(Object.entries(input).filter(([, value]) => value !== undefined)) as VehicleInput
  await updateDoc(vehicleRef, { ...safeInput, updatedAt: Date.now() })
  const saved = await getDoc(vehicleRef)
  if (saved.exists()) {
    const vehicle = { id, ...saved.data() } as Vehicle
    if (vehicle.qrToken && !vehicle.qrDisabled) {
      await setDoc(publicVehicleDoc(vehicle.qrToken), publicVehicleData(vehicle, id, uid))
    }
  }
}

export async function updateVehicleContactSettings(uid: string, id: string, settings: Pick<Vehicle, 'contactPhone' | 'showPhone' | 'showCall' | 'showSms' | 'showWhatsApp'>) {
  const vehicleRef = doc(db, 'users', uid, 'vehicles', id)
  const safeSettings = Object.fromEntries(Object.entries(settings).filter(([, value]) => value !== undefined))
  await updateDoc(vehicleRef, { ...safeSettings, shareContact: !!(settings.showPhone || settings.showCall || settings.showSms || settings.showWhatsApp), updatedAt: Date.now() })
  const saved = await getDoc(vehicleRef)
  if (!saved.exists()) throw new Error('Vehicle was not found.')
  const vehicle = { id, ...saved.data() } as Vehicle
  if (vehicle.qrToken && !vehicle.qrDisabled) {
    await setDoc(publicVehicleDoc(vehicle.qrToken), publicVehicleData(vehicle, id, uid))
  }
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
  await setDoc(publicVehicleDoc(token), publicVehicleData({ ...vehicle, qrToken: token }, vehicle.id, uid))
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
  await setDoc(publicVehicleDoc(token), publicVehicleData({ ...vehicle, qrToken: token }, vehicle.id, uid))
  return token
}

export async function getPublicVehicle(token: string) {
  const snapshot = await getDoc(publicVehicleDoc(token))
  return snapshot.exists() ? snapshot.data() as Omit<Vehicle, 'id' | 'notes'> & { vehicleId: string } : null
}

export async function migratePublicQrOwnerUid(uid: string, vehicles: Vehicle[]) {
  await Promise.all(vehicles.filter(vehicle => vehicle.qrToken && !vehicle.qrDisabled).map(async vehicle => {
    const ref = publicVehicleDoc(vehicle.qrToken!)
    const snapshot = await getDoc(ref)
    if (!snapshot.exists() || snapshot.data().ownerUid === uid) return
    // Firestore rules require the authenticated owner UID on every public QR write.
    await setDoc(ref, publicVehicleData(vehicle, vehicle.id, uid))
  }))
}

export async function submitParkingReport(token: string, category: string, message: string) {
  await addDoc(reportsCollection(token), { category, message: message.trim(), createdAt: Date.now() })
}

export function subscribeReports(token: string, callback: (reports: ParkingReport[]) => void, onError: (error: Error) => void) {
  const recentReports = query(reportsCollection(token), orderBy('createdAt', 'desc'), limit(50))
  return onSnapshot(recentReports, snapshot => {
    callback(snapshot.docs.map(item => ({ id: item.id, ...item.data() }) as ParkingReport))
  }, onError)
}

export async function submitAbuseReport(token: string, reason: string, details: string, reporterName = '') {
  await addDoc(collection(db, 'publicAbuseReports'), {
    token,
    reason,
    details: details.trim(),
    ...(reporterName.trim() ? { reporterName: reporterName.trim().slice(0, 60) } : {}),
    createdAt: Date.now(),
  })
}

export async function resolveAbuseReportOwners(reports: AbuseReport[]): Promise<AbuseReport[]> {
  return Promise.all(reports.map(async report => {
    try {
      // Start from the exact QR token. Errors are surfaced to the admin instead of hidden.
      const publicSnapshot = await getDoc(publicVehicleDoc(report.token))
      if (!publicSnapshot.exists()) return { ...report, ownerLookupError: 'QR vehicle record not found. It may have been disabled or removed.' }
      const publicVehicle = publicSnapshot.data()
      const vehicleId = typeof publicVehicle.vehicleId === 'string' ? publicVehicle.vehicleId : ''
      if (!vehicleId) return { ...report, ownerLookupError: 'QR record is missing its vehicle reference.' }

      let resolved: { uid: string; email: string; displayName: string; vehicle: Record<string, unknown> } | null = null
      const knownUid = typeof publicVehicle.ownerUid === 'string' ? publicVehicle.ownerUid : ''
      if (knownUid) {
        const [vehicleSnapshot, profileSnapshot] = await Promise.all([
          getDoc(doc(db, 'users', knownUid, 'vehicles', vehicleId)),
          getDoc(doc(db, 'userProfiles', knownUid)),
        ])
        if (vehicleSnapshot.exists() && vehicleSnapshot.data().qrToken === report.token) {
          const profile = profileSnapshot.exists() ? profileSnapshot.data() : {}
          resolved = {
            uid: knownUid,
            email: typeof profile.email === 'string' ? profile.email : 'Email unavailable',
            displayName: typeof profile.displayName === 'string' && profile.displayName.trim() ? profile.displayName : 'Name not provided',
            vehicle: vehicleSnapshot.data(),
          }
        }
      } else {
        // Backward compatibility for QR codes created before ownerUid was stored.
        const profiles = await getDocs(query(collection(db, 'userProfiles'), limit(500)))
        for (const profileSnapshot of profiles.docs) {
          const profile = profileSnapshot.data()
          const uid = typeof profile.uid === 'string' ? profile.uid : profileSnapshot.id
          const vehicleSnapshot = await getDoc(doc(db, 'users', uid, 'vehicles', vehicleId))
          if (vehicleSnapshot.exists() && vehicleSnapshot.data().qrToken === report.token) {
            resolved = {
              uid,
              email: typeof profile.email === 'string' ? profile.email : 'Email unavailable',
              displayName: typeof profile.displayName === 'string' && profile.displayName.trim() ? profile.displayName : 'Name not provided',
              vehicle: vehicleSnapshot.data(),
            }
            break
          }
        }
      }
      if (!resolved) return { ...report, ownerLookupError: 'Owner account could not be matched to this QR. Confirm that the user profile and vehicle QR token are synced.' }
      return {
        ...report,
        owner: {
          uid: resolved.uid,
          email: resolved.email,
          displayName: resolved.displayName,
          registration: typeof resolved.vehicle.registration === 'string' ? resolved.vehicle.registration : (typeof publicVehicle.registration === 'string' ? publicVehicle.registration : 'Unknown vehicle'),
          makeModel: typeof resolved.vehicle.makeModel === 'string' ? resolved.vehicle.makeModel : (typeof publicVehicle.makeModel === 'string' ? publicVehicle.makeModel : ''),
          type: typeof resolved.vehicle.type === 'string' ? resolved.vehicle.type : (typeof publicVehicle.type === 'string' ? publicVehicle.type : 'Unknown'),
          color: typeof resolved.vehicle.color === 'string' ? resolved.vehicle.color : (typeof publicVehicle.color === 'string' ? publicVehicle.color : ''),
        },
        ownerLookupError: undefined,
      }
    } catch (error) {
      return { ...report, ownerLookupError: error instanceof Error ? error.message : 'Owner and vehicle lookup failed.' }
    }
  }))
}

export function subscribeAbuseReports(callback: (reports: AbuseReport[]) => void, onError: (error: Error) => void) {
  const reportsQuery = query(collection(db, 'publicAbuseReports'), orderBy('createdAt', 'desc'), limit(100))
  return onSnapshot(reportsQuery, snapshot => {
    callback(snapshot.docs.map(item => ({ id: item.id, ...item.data() }) as AbuseReport))
  }, onError)
}

export async function sendQROwnerAdminAlert(report: AbuseReport) {
  if (!report.owner?.uid) throw new Error('Owner details are not available. Resolve the QR owner before sending an alert.')
  await addDoc(collection(db, 'adminAlerts'), {
    uid: report.owner.uid,
    token: report.token,
    registration: report.owner.registration,
    title: 'ParkMate QR: Admin alert',
    body: `An administrator has reviewed a report for ${report.owner.registration}. Please open ParkMate to view the update.`,
    reportId: report.id,
    createdAt: Date.now(),
  })
}

export async function updateAbuseReportStatus(reportId: string, status: 'reviewed' | 'dismissed') {
  await updateDoc(doc(db, 'publicAbuseReports', reportId), { status, reviewedAt: Date.now() })
}

export async function deleteAbuseReport(reportId: string) {
  await deleteDoc(doc(db, 'publicAbuseReports', reportId))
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
  await addDoc(reportsCollection(token), {
    category: 'HIGH_LEVEL_ALERT',
    message: 'A visitor has requested urgent attention. Please check your vehicle immediately.',
    createdAt: Date.now(),
  })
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
