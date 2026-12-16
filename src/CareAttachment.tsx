import { useEffect, useState } from 'react'
import { getCareAttachment, removeCareAttachment, saveCareAttachment, type CareAttachment as Attachment } from './vehicleCareService'

export default function CareAttachment({uid,vehicleId,documentId}:{uid:string;vehicleId:string;documentId:string}) {
 const [attachment,setAttachment]=useState<Attachment|null>(null)
 const [error,setError]=useState('')
 const [busy,setBusy]=useState(false)
 useEffect(()=>{let live=true;getCareAttachment(uid,vehicleId,documentId).then(value=>{if(live)setAttachment(value)}).catch(e=>{if(live)setError(e instanceof Error?e.message:'Could not load attachment')});return()=>{live=false}},[uid,vehicleId,documentId])
 async function choose(file?:File){if(!file)return;setBusy(true);setError('');try{await saveCareAttachment(uid,vehicleId,documentId,file);setAttachment(await getCareAttachment(uid,vehicleId,documentId))}catch(e){setError(e instanceof Error?e.message:'Could not save file')}finally{setBusy(false)}}
 async function remove(){setBusy(true);try{await removeCareAttachment(uid,vehicleId,documentId);setAttachment(null)}catch(e){setError(e instanceof Error?e.message:'Could not remove file')}finally{setBusy(false)}}
 function open(){if(!attachment)return;const url=URL.createObjectURL(attachment.blob);window.open(url,'_blank','noopener,noreferrer')}
 return <div className="care-attachment">
  {attachment?<><small>{attachment.name}</small><button type="button" onClick={open}>View file</button><button type="button" disabled={busy} onClick={remove}>Remove file</button></>:<small>No file attached</small>}
  <label className="care-attachment-pick">{busy?'Saving…':attachment?'Replace file':'Attach PDF / photo'}<input type="file" accept="application/pdf,image/*" disabled={busy} onChange={e=>{void choose(e.target.files?.[0]);e.currentTarget.value=''}}/></label>
  {error&&<small className="error">{error}</small>}
  <small>Private to this browser · max 15 MB · not cloud-synced</small>
 </div>
}
