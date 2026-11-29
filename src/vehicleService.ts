import { addDoc, collection, deleteDoc, doc, getDoc, onSnapshot, setDoc, updateDoc } from 'firebase/firestore'
import { db } from './firebase'
import type { ParkingReport, Vehicle, VehicleInput } from './types'

const vehicleCollection = (uid: string) => collection(db, 'users', uid, 'vehicles')
const publicVehicleDoc = (token: string) => doc(db, 'publicVehicles', token)
const reportsCollection = (token: string) => collection(db, 'publicVehicles', token, 'reports')

function publicVehicleData(vehicle: Vehicle, vehicleId: string) {
  return {
    vehicleId,
    registration: vehicle.registration,
    type: vehicle.type,
    makeModel: vehicle.makeModel,
    color: vehicle.color,
    displayName: vehicle.displayName,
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
  await updateDoc(vehicleRef, { ...input, updatedAt: Date.now() })
  if (input.qrToken) {
    await setDoc(publicVehicleDoc(input.qrToken), publicVehicleData({ ...input, id }, id))
  }
}

export async function removeVehicle(uid: string, id: string, qrToken?: string) {
  await deleteDoc(doc(db, 'users', uid, 'vehicles', id))
  if (qrToken) await deleteDoc(publicVehicleDoc(qrToken))
}

export async function createVehicleQR(uid: string, vehicle: Vehicle) {
  const token = vehicle.qrToken || crypto.randomUUID().replace(/-/g, '')
  await updateDoc(doc(db, 'users', uid, 'vehicles', vehicle.id), { qrToken: token, updatedAt: Date.now() })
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

export function subscribeReports(uid: string, token: string, callback: (reports: ParkingReport[]) => void, onError: (error: Error) => void) {
  return onSnapshot(reportsCollection(token), snapshot => {
    callback(snapshot.docs.map(item => ({ id: item.id, ...item.data() }) as ParkingReport).sort((a, b) => b.createdAt - a.createdAt))
  }, onError)
}