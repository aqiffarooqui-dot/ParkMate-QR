import { addDoc, collection, collectionGroup, deleteDoc, doc, getDoc, getDocs, limit, onSnapshot, orderBy, query, setDoc, updateDoc, where } from 'firebase/firestore'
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
  createdAt: number
  status?: 'reviewed' | 'dismissed'
  reviewedAt?: number
  owner?: { uid: string; email: string; displayName: string; registration: string; makeModel: string }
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
      await setDoc(publicVehicleDoc(vehicle.qrToken), publicVehicleData(vehicle, id))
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
    await setDoc(publicVehicleDoc(vehicle.qrToken), publicVehicleData(vehicle, id))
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

export async function submitParkingReport(token: string, category: string, message: string) {
  await addDoc(reportsCollection(token), { category, message: message.trim(), createdAt: Date.now() })
}

export function subscribeReports(token: string, callback: (reports: ParkingReport[]) => void, onError: (error: Error) => void) {
  const recentReports = query(reportsCollection(token), orderBy('createdAt', 'desc'), limit(50))
  return onSnapshot(recentReports, snapshot => {
    callback(snapshot.docs.map(item => ({ id: item.id, ...item.data() }) as ParkingReport))
  }, onError)
}

export async function submitAbuseReport(token: string, reason: string, details: string) {
  await addDoc(collection(db, 'publicAbuseReports'), {
    token,
    reason,
    details: details.trim(),
    createdAt: Date.now(),
  })
}

export async function resolveAbuseReportOwners(reports: AbuseReport[]): Promise<AbuseReport[]> {
  return Promise.all(reports.map(async report => {
    try {
      const matches = await getDocs(query(collectionGroup(db, 'vehicles'), where('qrToken', '==', report.token), limit(1)))
      if (matches.empty) return report
      const vehicleDoc = matches.docs[0]
      const uid = vehicleDoc.ref.parent.parent?.id
      if (!uid) return report
      const vehicle = vehicleDoc.data()
      const profileSnapshot = await getDoc(doc(db, 'userProfiles', uid))
      const profile = profileSnapshot.exists() ? profileSnapshot.data() : {}
      return {
        ...report,
        owner: {
          uid,
          email: typeof profile.email === 'string' ? profile.email : 'Email unavailable',
          displayName: typeof profile.displayName === 'string' && profile.displayName.trim() ? profile.displayName : 'Name not provided',
          registration: typeof vehicle.registration === 'string' ? vehicle.registration : 'Unknown vehicle',
          makeModel: typeof vehicle.makeModel === 'string' ? vehicle.makeModel : '',
        },
      }
    } catch {
      return report
    }
  }))
}

export function subscribeAbuseReports(callback: (reports: AbuseReport[]) => void, onError: (error: Error) => void) {
  const reportsQuery = query(collection(db, 'publicAbuseReports'), orderBy('createdAt', 'desc'), limit(100))
  return onSnapshot(reportsQuery, snapshot => {
    callback(snapshot.docs.map(item => ({ id: item.id, ...item.data() }) as AbuseReport))
  }, onError)
}

export async function updateAbuseReportStatus(reportId: string, status: 'reviewed' | 'dismissed') {
  await updateDoc(doc(db, 'publicAbuseReports', reportId), { status, reviewedAt: Date.now() })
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
