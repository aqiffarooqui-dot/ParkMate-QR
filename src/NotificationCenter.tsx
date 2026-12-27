import { useEffect, useState } from 'react'
import { collection, limit, onSnapshot, query, where } from 'firebase/firestore'
import { db } from './firebase'
import { deleteAdminAlert } from './vehicleService'

type Notice = { id: string; title: string; body: string; createdAt: number; kind: 'admin' | 'update'; registration?: string }

export default function NotificationCenter({ uid }: { uid: string }) {
  const [items, setItems] = useState<Notice[]>([])
  const [error, setError] = useState('')
  const [deletingId, setDeletingId] = useState('')

  useEffect(() => {
    const adminQuery = query(collection(db, 'adminAlerts'), where('uid', '==', uid), limit(50))
    const updateQuery = query(collection(db, 'appUpdates'), limit(50))
    const adminStop = onSnapshot(adminQuery, snapshot => {
      const adminItems = snapshot.docs.map(item => {
        const data = item.data()
        return { id: item.id, title: String(data.title || 'Administrator alert'), body: String(data.body || ''), createdAt: Number(data.createdAt || 0), kind: 'admin' as const, registration: String(data.registration || '') }
      })
      setItems(current => [...current.filter(item => item.kind !== 'admin'), ...adminItems].sort((a, b) => b.createdAt - a.createdAt))
      setError('')
    }, e => setError(e.message))
    const updateStop = onSnapshot(updateQuery, snapshot => {
      const updates = snapshot.docs.map(item => {
        const data = item.data()
        return { id: item.id, title: String(data.title || 'ParkMate app update'), body: String(data.body || ''), createdAt: Number(data.createdAt || 0), kind: 'update' as const }
      })
      setItems(current => [...current.filter(item => item.kind !== 'update'), ...updates].sort((a, b) => b.createdAt - a.createdAt))
      setError('')
    }, e => setError(e.message))
    return () => { adminStop(); updateStop() }
  }, [uid])

  async function removeAdminAlert(item: Notice) {
    if (item.kind !== 'admin' || deletingId) return
    if (!window.confirm('Delete this administrator alert from your inbox?')) return
    setDeletingId(item.id); setError('')
    try { await deleteAdminAlert(item.id); setItems(current => current.filter(entry => !(entry.kind === 'admin' && entry.id === item.id))) }
    catch (e) { setError(e instanceof Error ? e.message : 'Could not delete this alert.') }
    finally { setDeletingId('') }
  }

  return <section className="notification-center">
    <div className="notification-heading"><div><p className="eyebrow">YOUR INBOX</p><h2>Notifications</h2><p>Admin alerts and the latest ParkMate updates.</p></div><span>{items.length} items</span></div>
    {error && <p className="admin-error">Could not load all notifications: {error}</p>}
    {items.length === 0 ? <div className="notification-empty"><b>You're all caught up.</b><p>New admin alerts and app announcements will appear here.</p></div> : <div className="notification-list">{items.map(item => <article className="notification-item" key={item.kind + item.id}><div className={'notification-type ' + item.kind}>{item.kind === 'admin' ? 'ADMIN ALERT' : 'APP UPDATE'}</div><div className="notification-copy"><h3>{item.title}</h3>{item.registration && <small>Vehicle: {item.registration}</small>}<p>{item.body}</p><time>{item.createdAt ? new Date(item.createdAt).toLocaleString() : 'Recently'}</time>{item.kind === 'admin' && <button type="button" className="admin-dismiss" disabled={deletingId === item.id} onClick={() => void removeAdminAlert(item)}>{deletingId === item.id ? 'Deleting…' : 'Delete alert'}</button>}</div></article>)}</div>}
  </section>
}
