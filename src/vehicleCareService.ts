import { addDoc, collection, deleteDoc, doc, onSnapshot, orderBy, query } from 'firebase/firestore'
import { db } from './firebase'
export type CareDoc = { id:string; type:'RC'|'Insurance'|'PUC'; reference:string; expiryDate:string; reminderDays:number; createdAt:number }
export type ServiceEntry = { id:string; date:string; odometer:number; details:string; nextDate?:string; nextOdometer?:number; createdAt:number }
const base = (uid:string, vehicleId:string) => 'users/'+uid+'/vehicles/'+vehicleId
export const watchCareDocs = (uid:string, vehicleId:string, cb:(v:CareDoc[])=>void, err:(e:Error)=>void) => onSnapshot(query(collection(db,base(uid,vehicleId)+'/careDocuments'),orderBy('expiryDate')),s=>cb(s.docs.map(d=>({id:d.id,...d.data()} as CareDoc))),err)
export const watchServiceEntries = (uid:string, vehicleId:string, cb:(v:ServiceEntry[])=>void, err:(e:Error)=>void) => onSnapshot(query(collection(db,base(uid,vehicleId)+'/serviceRecords'),orderBy('date','desc')),s=>cb(s.docs.map(d=>({id:d.id,...d.data()} as ServiceEntry))),err)
export const createCareDoc = (uid:string, vehicleId:string, value:Omit<CareDoc,'id'|'createdAt'>) => addDoc(collection(db,base(uid,vehicleId)+'/careDocuments'),{...value,createdAt:Date.now()})
export const createServiceEntry = (uid:string, vehicleId:string, value:Omit<ServiceEntry,'id'|'createdAt'>) => addDoc(collection(db,base(uid,vehicleId)+'/serviceRecords'),{...value,createdAt:Date.now()})
export const deleteCareItem = (uid:string, vehicleId:string, sub:string, id:string) => deleteDoc(doc(db,base(uid,vehicleId)+'/'+sub+'/'+id))
