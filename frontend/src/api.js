const TOKEN_KEY = 'reliefgrid_token'
const API_BASE = import.meta.env.VITE_API_BASE_URL || '/api'

let onUnauthorized = null
export const setUnauthorizedHandler = fn => { onUnauthorized = fn }

export const tokenStore = {
  get: () => {
    try { return localStorage.getItem(TOKEN_KEY) || '' } catch { return '' }
  },
  set: token => {
    try {
      if (token) localStorage.setItem(TOKEN_KEY, token)
      else localStorage.removeItem(TOKEN_KEY)
    } catch { /* ignore storage errors */ }
  }
}

const parseBody = async response => {
  const text = await response.text()
  if (!text) return null
  const contentType = response.headers.get('content-type') || ''
  if (contentType.includes('application/json')) {
    try { return JSON.parse(text) } catch { return { error: text } }
  }
  try { return JSON.parse(text) } catch { return { error: text } }
}

const request = async (path, options = {}) => {
  const token = tokenStore.get()
  const isFormData = options.body instanceof FormData
  const headers = {
    ...(isFormData ? {} : { 'Content-Type': 'application/json' }),
    ...(token ? { Authorization: `Bearer ${token}` } : {}),
    ...(options.headers || {})
  }

  const response = await fetch(`${API_BASE}${path}`, { ...options, headers })
  const data = await parseBody(response)

  if (response.status === 401 && !path.startsWith('/auth/login') && !path.startsWith('/auth/register')) {
    tokenStore.set('')
    if (onUnauthorized) onUnauthorized()
  }

  if (!response.ok) {
    const details = data?.details
      ? ' — ' + Object.entries(data.details).map(([k, v]) => `${k}: ${v}`).join(', ')
      : ''
    throw new Error((data?.error || `Request failed (${response.status})`) + details)
  }
  return data
}

export const api = {
  // Auth
  login: body => request('/auth/login', { method: 'POST', body: JSON.stringify(body) }),
  register: body => request('/auth/register', { method: 'POST', body: JSON.stringify(body) }),
  me: () => request('/auth/me'),

  // System & Summary
  health: () => request('/health'),
  systemStatus: () => request('/system/status'),
  summary: () => request('/dashboard/summary'),

  // Emergencies
  emergencies: () => request('/emergencies'),
  createEmergency: body => request('/emergencies', { method: 'POST', body: JSON.stringify(body) }),
  updateEmergencyStatus: (id, status) =>
    request(`/emergencies/${id}/status`, { method: 'PATCH', body: JSON.stringify({ status }) }),

  // Requests
  requests: () => request('/requests'),
  createRequest: body => request('/requests', { method: 'POST', body: JSON.stringify(body) }),
  updateRequestStatus: (id, status) =>
    request(`/requests/${id}/status`, { method: 'PATCH', body: JSON.stringify({ status }) }),

  // Warehouses & Inventory
  warehouses: () => request('/warehouses'),
  createWarehouse: body => request('/warehouses', { method: 'POST', body: JSON.stringify(body) }),
  inventory: () => request('/inventory'),
  addInventory: body => request('/inventory', { method: 'POST', body: JSON.stringify(body) }),
  adjustInventory: (id, body) =>
    request(`/inventory/${id}/adjust`, { method: 'PATCH', body: JSON.stringify(body) }),

  // Allocations & FCFS Comparison
  generate: () => request('/allocations/generate', { method: 'POST' }),
  allocations: () => request('/allocations'),
  allocationRuns: () => request('/allocations/runs'),
  approve: id => request(`/allocations/${id}/approve`, { method: 'POST' }),
  reject: id => request(`/allocations/${id}/reject`, { method: 'POST' }),
  cancel: id => request(`/allocations/${id}/cancel`, { method: 'POST' }),

  // Shipments
  shipments: () => request('/shipments'),
  createShipment: payload =>
    request('/shipments', { method: 'POST', body: JSON.stringify(payload) }),
  updateShipment: (id, status, deliveryNotes = '') =>
    request(`/shipments/${id}/status`, { method: 'PATCH', body: JSON.stringify({ status, deliveryNotes }) }),

  // Attachments (S3 / local fallback)
  listAttachments: (entityType, entityId) =>
    request(`/attachments?entityType=${encodeURIComponent(entityType)}&entityId=${encodeURIComponent(entityId)}`),
  uploadAttachment: (entityType, entityId, file) => {
    const fd = new FormData()
    fd.append('entityType', entityType)
    fd.append('entityId', String(entityId))
    fd.append('file', file)
    return request('/attachments', { method: 'POST', body: fd })
  },
  downloadLocalAttachment: async (url, fileName) => {
    if (url.startsWith('http://') || url.startsWith('https://')) {
      window.open(url, '_blank', 'noopener,noreferrer')
      return
    }
    const token = tokenStore.get()
    const path = url.startsWith('/api') ? url : `/api${url}`
    const res = await fetch(path, { headers: token ? { Authorization: `Bearer ${token}` } : {} })
    if (!res.ok) throw new Error('Download failed')
    const blob = await res.blob()
    const a = document.createElement('a')
    a.href = URL.createObjectURL(blob)
    a.download = fileName
    a.click()
    URL.revokeObjectURL(a.href)
  },

  // Audit & Events (Coordinator)
  auditLogs: () => request('/audit-logs'),
  events: () => request('/events')
}
