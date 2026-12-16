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

const ATTACHMENT_DB = 'parkmate-care-attachments'
const ATTACHMENT_STORE = 'files'
function attachmentDb(): Promise<IDBDatabase> {
 return new Promise((resolve,reject)=>{
  const request=indexedDB.open(ATTACHMENT_DB,1)
  request.onupgradeneeded=()=>{if(!request.result.objectStoreNames.contains(ATTACHMENT_STORE))request.result.createObjectStore(ATTACHMENT_STORE,{keyPath:'id'})}
  request.onsuccess=()=>resolve(request.result)
  request.onerror=()=>reject(request.error)
 })
}
export type CareAttachment = { id:string; name:string; type:string; blob:Blob; savedAt:number }
export async function saveCareAttachment(uid:string,vehicleId:string,documentId:string,file:File) {
 if(file.size>15*1024*1024) throw new Error('File must be 15 MB or smaller.')
 if(file.type!=='application/pdf'&&!file.type.startsWith('image/')) throw new Error('Choose a PDF or image file.')
 const db=await attachmentDb(), id=[uid,vehicleId,documentId].join(':')
 await new Promise<void>((resolve,reject)=>{const tx=db.transaction(ATTACHMENT_STORE,'readwrite');tx.objectStore(ATTACHMENT_STORE).put({id,name:file.name,type:file.type,blob:file,savedAt:Date.now()});tx.oncomplete=()=>resolve();tx.onerror=()=>reject(tx.error)})
 db.close()
}
export async function getCareAttachment(uid:string,vehicleId:string,documentId:string):Promise<CareAttachment|null>{
 const db=await attachmentDb(), id=[uid,vehicleId,documentId].join(':')
 const value=await new Promise<CareAttachment|null>((resolve,reject)=>{const tx=db.transaction(ATTACHMENT_STORE,'readonly');const req=tx.objectStore(ATTACHMENT_STORE).get(id);req.onsuccess=()=>resolve((req.result as CareAttachment|undefined)??null);req.onerror=()=>reject(req.error)})
 db.close();return value
}
export async function removeCareAttachment(uid:string,vehicleId:string,documentId:string){
 const db=await attachmentDb(), id=[uid,vehicleId,documentId].join(':')
 await new Promise<void>((resolve,reject)=>{const tx=db.transaction(ATTACHMENT_STORE,'readwrite');tx.objectStore(ATTACHMENT_STORE).delete(id);tx.oncomplete=()=>resolve();tx.onerror=()=>reject(tx.error)})
 db.close()
}
