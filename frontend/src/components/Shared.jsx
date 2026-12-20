import React, { useEffect, useState } from 'react'
import { Boxes, Download, Paperclip, Upload, X } from 'lucide-react'
import { api } from '../api'

export const formatNum = n => Number(n || 0).toLocaleString('en-IN')
export const pillClass = s => `pill ${String(s || 'neutral').toLowerCase().replaceAll('_', '-')}`

export function PageTitle({ kicker, title, desc, action }) {
  return (
    <div className="page-title">
      <div>
        <div className="eyebrow">{kicker}</div>
        <h1>{title}</h1>
        <p>{desc}</p>
      </div>
      {action}
    </div>
  )
}

export function Stat({ label, value, sub, icon: Icon, tone = 'blue' }) {
  return (
    <div className="stat-card">
      <div className={`stat-icon ${tone}`}><Icon size={19} /></div>
      <div className="stat-label">{label}</div>
      <div className="stat-value">{formatNum(value)}</div>
      <div className="stat-sub">{sub}</div>
    </div>
  )
}

export function Empty({ text }) {
  return (
    <div className="empty">
      <div className="empty-icon"><Boxes size={20} /></div>
      <span>{text}</span>
    </div>
  )
}

export function Field({ label, children }) {
  return (
    <label className="field">
      <span>{label}</span>
      {children}
    </label>
  )
}

export function PanelTitle({ title, sub, count, action }) {
  return (
    <div className="panel-head">
      <div>
        <h3>{title}</h3>
        {sub && <p>{sub}</p>}
      </div>
      <div className="panel-head-right">
        {typeof count === 'number' && <span className="pill neutral">{count} records</span>}
        {action}
      </div>
    </div>
  )
}

export function AttachmentModal({ target, onClose, notify }) {
  const [items, setItems] = useState([])
  const [uploading, setUploading] = useState(false)
  const [err, setErr] = useState('')

  const load = async () => {
    setErr('')
    try {
      const list = await api.listAttachments(target.entityType, target.entityId)
      setItems(list)
    } catch (e) { setErr(e.message) }
  }

  useEffect(() => { load() }, [target.entityType, target.entityId])

  const onFile = async e => {
    const file = e.target.files?.[0]
    if (!file) return
    setUploading(true); setErr('')
    try {
      await api.uploadAttachment(target.entityType, target.entityId, file)
      await load()
      notify?.('Attachment uploaded successfully')
    } catch (ex) {
      setErr(ex.message)
    } finally {
      setUploading(false)
      e.target.value = ''
    }
  }

  return (
    <div className="modal-backdrop" onClick={onClose}>
      <div className="modal-card" onClick={e => e.stopPropagation()}>
        <div className="panel-head">
          <div>
            <h3><Paperclip size={15} /> Evidence & Documents</h3>
            <p>{target.label}</p>
          </div>
          <button className="icon-button" onClick={onClose} aria-label="Close"><X size={16} /></button>
        </div>

        {err && <div className="alert">{err}</div>}

        <label className={`upload-drop ${uploading ? 'disabled' : ''}`}>
          <Upload size={17} />
          <span>{uploading ? 'Uploading...' : 'Select PDF, PNG, JPG, WEBP, TXT, or CSV (max 10MB)'}</span>
          <input type="file" accept=".pdf,.png,.jpg,.jpeg,.webp,.txt,.csv" disabled={uploading} onChange={onFile} hidden />
        </label>

        <div className="attachment-list">
          {items.length ? items.map(a => (
            <div className="attachment-row" key={a.id}>
              <div>
                <b>{a.fileName}</b>
                <small>{a.storageProvider} · {(a.sizeBytes / 1024).toFixed(1)} KB · {a.uploadedBy}</small>
              </div>
              <button
                className="btn small secondary"
                onClick={() => api.downloadLocalAttachment(a.downloadUrl, a.fileName).catch(ex => setErr(ex.message))}
              >
                <Download size={13} /> Open
              </button>
            </div>
          )) : <Empty text="No evidence files attached yet." />}
        </div>
      </div>
    </div>
  )
}
