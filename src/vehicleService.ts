import { addDoc, collection, deleteDoc, doc, onSnapshot, updateDoc } from 'firebase/firestore'
import { db } from './firebase'
import type { Vehicle, VehicleInput } from './types'

const vehicleCollection = (uid: string) => collection(db, 'users', uid, 'vehicles')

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
  await updateDoc(doc(db, 'users', uid, 'vehicles', id), { ...input, updatedAt: Date.now() })
}

export async function removeVehicle(uid: string, id: string) {
  await deleteDoc(doc(db, 'users', uid, 'vehicles', id))
}