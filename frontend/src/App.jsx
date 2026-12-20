import React, { useEffect, useMemo, useState } from 'react'
import {
  Activity, AlertTriangle, ArrowRight, Boxes, Building2, CheckCircle2, Cloud,
  History, LayoutDashboard, LogOut, Menu, Paperclip, Plus, RefreshCw, Search,
  ShieldAlert, Sparkles, Truck, Wrench, X, XCircle, Zap
} from 'lucide-react'
import { api } from './api'
import { useAuth } from './context/AuthContext'
import { AuthScreen } from './components/AuthScreen'
import { ComparisonChart } from './components/ComparisonChart'
import {
  AttachmentModal, Empty, Field, formatNum, PageTitle, PanelTitle, pillClass, Stat
} from './components/Shared'

const RESOURCE_TYPES = ['Blankets', 'Food packets', 'Drinking water', 'First-aid kits', 'Medicines', 'Shelter kits']
const EMERGENCY_TYPES = ['Flood', 'Cyclone', 'Earthquake', 'Fire', 'Landslide', 'Other']
const SEVERITIES = ['CRITICAL', 'HIGH', 'MEDIUM', 'LOW']

function haversineKm(lat1, lon1, lat2, lon2) {
  if (lat1 == null || lon1 == null || lat2 == null || lon2 == null) return null
  const toRad = d => (d * Math.PI) / 180
  const dLat = toRad(lat2 - lat1)
  const dLon = toRad(lon2 - lon1)
  const a = Math.sin(dLat / 2) ** 2 + Math.cos(toRad(lat1)) * Math.cos(toRad(lat2)) * Math.sin(dLon / 2) ** 2
  return 6371 * 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a))
}

export default function App() {
  const { user, checking, logout, isCoordinator, isWarehouse, isNgo } = useAuth()
  const [tab, setTab] = useState('Overview')
  const [preselectedEmergencyId, setPreselectedEmergencyId] = useState('')
  const [summary, setSummary] = useState({})
  const [systemStatus, setSystemStatus] = useState(null)
  const [apiOnline, setApiOnline] = useState(true)
  const [emergencies, setEmergencies] = useState([])
  const [requests, setRequests] = useState([])
  const [warehouses, setWarehouses] = useState([])
  const [inventory, setInventory] = useState([])
  const [allocations, setAllocations] = useState([])
  const [runs, setRuns] = useState([])
  const [shipments, setShipments] = useState([])
  const [auditLogs, setAuditLogs] = useState([])
  const [events, setEvents] = useState([])
  const [latestRunResult, setLatestRunResult] = useState(null)
  const [error, setError] = useState('')
  const [toast, setToast] = useState('')
  const [busy, setBusy] = useState(false)
  const [mobileOpen, setMobileOpen] = useState(false)
  const [attachmentTarget, setAttachmentTarget] = useState(null)

  const notify = msg => {
    setToast(msg)
    setTimeout(() => setToast(t => (t === msg ? '' : t)), 5000)
  }

  const refresh = async () => {
    if (!user) return
    setError('')
    try {
      const baseCalls = [
        api.summary(), api.systemStatus(), api.emergencies(), api.requests(),
        api.warehouses(), api.inventory(), api.allocations(), api.allocationRuns(),
        api.shipments()
      ]
      const [s, sys, e, r, w, i, a, ar, sh] = await Promise.all(baseCalls)
      setSummary(s); setSystemStatus(sys); setEmergencies(e); setRequests(r)
      setWarehouses(w); setInventory(i); setAllocations(a); setRuns(ar); setShipments(sh)
      setApiOnline(true)
      if (isCoordinator) {
        const [logs, ev] = await Promise.all([api.auditLogs(), api.events()])
        setAuditLogs(logs); setEvents(ev)
      }
    } catch (err) {
      setApiOnline(false)
      setError(err.message)
    }
  }

  useEffect(() => {
    if (user) refresh()
  }, [user?.id])

  const act = async (fn, successMsg = '') => {
    setBusy(true); setError('')
    try {
      const result = await fn()
      if (result?.recommendations) setLatestRunResult(result)
      await refresh()
      const msg = typeof successMsg === 'function' ? successMsg(result) : successMsg
      if (msg) notify(msg)
      return { ok: true, data: result }
    } catch (err) {
      setError(err.message)
      return { ok: false, error: err }
    } finally {
      setBusy(false)
    }
  }

  const jumpToRequestForEmergency = emergencyId => {
    setPreselectedEmergencyId(String(emergencyId))
    setTab('Requests')
  }

  if (checking) {
    return <div className="loading-screen"><div className="brand-mark">R</div><span>Loading ReliefGrid...</span></div>
  }
  if (!user) {
    return <AuthScreen />
  }

  const nav = [
    ['Overview', LayoutDashboard],
    ['Emergencies', AlertTriangle],
    ['Requests', Activity],
    ['Warehouses', Building2],
    ['Inventory', Boxes],
    ['Allocations', Zap],
    ['Shipments', Truck],
    ...(isCoordinator ? [['Audit & Events', ShieldAlert]] : [])
  ]

  const initials = (user.fullName || 'RG').split(/\s+/).map(s => s[0]).join('').slice(0, 2).toUpperCase()
  const activeRun = latestRunResult || runs[0] || summary.latestRun || null
  const approvedAwaitingShipment = allocations.filter(
    a => a.status === 'APPROVED' && !shipments.some(s => s.allocation?.id === a.id)
  )

  return (
    <div className="app-shell">
      <aside className={`sidebar ${mobileOpen ? 'open' : ''}`}>
        <div className="brand">
          <div className="brand-mark">R</div>
          <div><b>ReliefGrid</b><small>RESPONSE INTELLIGENCE</small></div>
          <button className="mobile-close" onClick={() => setMobileOpen(false)} aria-label="Close menu"><X size={18} /></button>
        </div>

        <div className="workspace" title={systemStatus?.databasePersistent ? 'Persistent database connected' : 'In-memory H2 demo database — data resets when backend restarts'}>
          <span className="dot" />
          {systemStatus?.databaseEngine
            ? `DB: ${systemStatus.databaseEngine.toUpperCase()}`
            : 'CONNECTING...'}
        </div>

        <nav>
          {nav.map(([name, Icon]) => (
            <button
              key={name}
              className={tab === name ? 'nav-item active' : 'nav-item'}
              onClick={() => { setTab(name); setMobileOpen(false) }}
            >
              <Icon size={17} />{name}
            </button>
          ))}
        </nav>

        <div className="sidebar-bottom">
          <div className="avatar">{initials}</div>
          <div className="user-meta">
            <b>{user.fullName}</b>
            <small>{user.role.replaceAll('_', ' ')}</small>
          </div>
          <button className="icon-button" onClick={logout} title="Sign out" aria-label="Sign out">
            <LogOut size={15} />
          </button>
        </div>
      </aside>

      {mobileOpen && <div className="scrim" onClick={() => setMobileOpen(false)} />}

      <main className="main">
        <header className="topbar">
          <button className="mobile-menu" onClick={() => setMobileOpen(true)} aria-label="Open menu"><Menu size={18} /></button>
          <div>
            <span className="eyebrow">EMERGENCY OPERATIONS / </span>
            <b>{tab}</b>
          </div>
          <div className="top-actions">
            <span
              className={`cloud-badge ${systemStatus?.awsEnabled ? 'aws-live' : 'local-mode'}`}
              title={systemStatus?.awsEnabled
                ? `Connected to AWS (${systemStatus.region}) for S3, SQS, SNS, and CloudWatch`
                : `AWS disabled — file uploads use ${systemStatus?.fileStorageMode || 'Server Disk'} & events use ${systemStatus?.eventMode || 'DB Outbox'}. Database: ${systemStatus?.databaseEngine || 'Unknown'}.`}
            >
              <Cloud size={13} />
              {systemStatus?.awsEnabled
                ? `Cloud: AWS (${systemStatus.region})`
                : `Files/Events: ${systemStatus?.fileStorageMode || 'Server Disk'}`}
            </span>
            <span
              className={`live ${apiOnline ? 'online' : 'offline'}`}
              title={apiOnline ? 'Backend REST API responded successfully' : 'Cannot reach backend REST API'}
            >
              <i /> {apiOnline ? 'Backend API: Connected' : 'Backend API: Offline'}
            </span>
            <button className="icon-button" onClick={refresh} disabled={busy} title="Refresh data" aria-label="Refresh">
              <RefreshCw size={16} className={busy ? 'spin' : ''} />
            </button>
          </div>
        </header>

        <div className="content">
          {error && (
            <div className="alert">
              <AlertTriangle size={16} />
              <span>{error}</span>
              <button className="alert-close" onClick={() => setError('')}><X size={14} /></button>
            </div>
          )}
          {toast && (
            <div className="toast">
              <CheckCircle2 size={16} />
              <span>{toast}</span>
            </div>
          )}

          {tab === 'Overview' && (
            <Overview
              summary={summary}
              systemStatus={systemStatus}
              emergencies={emergencies}
              requests={requests}
              inventory={inventory}
              allocations={allocations}
              runs={runs}
              shipments={shipments}
              activeRun={activeRun}
              setTab={setTab}
            />
          )}
          {tab === 'Emergencies' && (
            <Emergencies
              data={emergencies}
              canCreate={isNgo}
              isCoordinator={isCoordinator}
              busy={busy}
              act={act}
              onRequestSupplies={jumpToRequestForEmergency}
              onAttach={e => setAttachmentTarget({ entityType: 'EMERGENCY', entityId: e.id, label: `Emergency #${e.id}: ${e.name}` })}
            />
          )}
          {tab === 'Requests' && (
            <RequestsView
              data={requests}
              emergencies={emergencies}
              preselectedEmergencyId={preselectedEmergencyId}
              clearPreselected={() => setPreselectedEmergencyId('')}
              canCreate={isNgo}
              isCoordinator={isCoordinator}
              busy={busy}
              act={act}
            />
          )}
          {tab === 'Warehouses' && (
            <Warehouses data={warehouses} canCreate={isWarehouse} busy={busy} act={act} />
          )}
          {tab === 'Inventory' && (
            <InventoryView data={inventory} warehouses={warehouses} canManage={isWarehouse} busy={busy} act={act} />
          )}
          {tab === 'Allocations' && (
            <AllocationsView
              data={allocations}
              emergencies={emergencies}
              requests={requests}
              warehouses={warehouses}
              inventory={inventory}
              runs={runs}
              shipments={shipments}
              activeRun={activeRun}
              isCoordinator={isCoordinator}
              canShip={isWarehouse}
              busy={busy}
              act={act}
            />
          )}
          {tab === 'Shipments' && (
            <ShipmentsView
              data={shipments}
              awaitingCount={approvedAwaitingShipment.length}
              goToAllocations={() => setTab('Allocations')}
              canManage={isWarehouse}
              busy={busy}
              act={act}
              onAttach={s => setAttachmentTarget({ entityType: 'SHIPMENT', entityId: s.id, label: `Shipment ${s.trackingCode}` })}
            />
          )}
          {tab === 'Audit & Events' && isCoordinator && (
            <AuditEventsView auditLogs={auditLogs} events={events} systemStatus={systemStatus} />
          )}

          <footer>
            RELIEFGRID · INTELLIGENT EMERGENCY RESOURCE ALLOCATION
            <span>Human-in-the-loop decision support · Role: {user.role.replaceAll('_', ' ')}</span>
          </footer>
        </div>
      </main>

      {attachmentTarget && (
        <AttachmentModal target={attachmentTarget} onClose={() => setAttachmentTarget(null)} notify={notify} />
      )}
    </div>
  )
}

function WorkflowTracker({ emergencies, requests, inventory, runs, allocations, shipments, setTab }) {
  const step1Done = emergencies.length > 0
  const step2Done = step1Done && requests.length > 0
  const step3Done = inventory.length > 0
  // Satisfied if an engine run was executed OR pre-seeded/existing allocations are present (never contradict Approve!)
  const hasAllocations = allocations.length > 0
  const step4Done = runs.length > 0 || hasAllocations
  const approvedCount = allocations.filter(a => a.status === 'APPROVED').length
  const step5Done = step4Done && approvedCount > 0
  const step6Done = step5Done && shipments.length > 0
  const deliveredCount = shipments.filter(s => s.status === 'DELIVERED').length
  const step7Done = step6Done && deliveredCount > 0

  const step4Sub = runs.length > 0
    ? `${runs.length} run${runs.length > 1 ? 's' : ''}`
    : (hasAllocations ? `${allocations.length} seeded` : 'pending')

  const steps = [
    { label: 'Register Emergency', done: step1Done, count: `${emergencies.length}`, tab: 'Emergencies' },
    { label: 'Submit Requests', done: step2Done, count: `${requests.length}`, tab: 'Requests' },
    { label: 'Check Inventory', done: step3Done, count: `${inventory.length} rows`, tab: 'Inventory' },
    { label: 'Generate Allocation', done: step4Done, count: step4Sub, tab: 'Allocations' },
    { label: 'Approve & Reserve', done: step5Done, count: `${approvedCount} appr.`, tab: 'Allocations' },
    { label: 'Create Shipment', done: step6Done, count: `${shipments.length}`, tab: 'Shipments' },
    { label: 'Track Delivery', done: step7Done, count: `${deliveredCount} del.`, tab: 'Shipments' }
  ]

  return (
    <section className="panel workflow-panel">
      <div className="panel-head">
        <div>
          <h3>End-to-End Operational Workflow</h3>
          <p>Click any stage to jump directly into it during demonstration or operations.</p>
        </div>
        <span className="pill approved">
          {steps.filter(s => s.done).length} / {steps.length} complete
        </span>
      </div>
      <div className="workflow-strip">
        {steps.map((s, idx) => (
          <button key={s.label} className={`workflow-step ${s.done ? 'done' : ''}`} onClick={() => setTab(s.tab)}>
            <span className="step-num">{s.done ? <CheckCircle2 size={14} /> : idx + 1}</span>
            <span className="step-copy">
              <b>{s.label}</b>
              <small>{s.count}</small>
            </span>
          </button>
        ))}
      </div>
    </section>
  )
}

function Overview({ summary: s, systemStatus, emergencies, requests, inventory, allocations, runs, shipments, activeRun, setTab }) {
  const openShortages = requests.filter(r => r.shortage > 0 && r.status !== 'REJECTED')
  return (
    <>
      <PageTitle
        kicker="LIVE SITUATION"
        title="Operations overview"
        desc="Consolidated visibility across emergencies, shortages, inventory, allocations, and active deliveries."
        action={<button className="btn primary" onClick={() => setTab('Allocations')}><Zap size={16} /> Allocation center</button>}
      />

      <WorkflowTracker
        emergencies={emergencies}
        requests={requests}
        inventory={inventory}
        runs={runs}
        allocations={allocations}
        shipments={shipments}
        setTab={setTab}
      />

      <div className="stat-grid">
        <Stat label="Active emergencies" value={s.activeEmergencies} sub="Open incidents" icon={AlertTriangle} tone="orange" />
        <Stat label="Available units" value={s.availableUnits} sub="Ready across depots" icon={Boxes} tone="blue" />
        <Stat label="Critical shortages" value={s.criticalShortages} sub={`${formatNum(s.pendingRequests)} pending requests`} icon={Activity} tone="purple" />
        <Stat label="Active shipments" value={s.activeShipments} sub={`${formatNum(s.deliveredShipments)} delivered`} icon={Truck} tone="green" />
      </div>

      {activeRun && (
        <section className="panel">
          <PanelTitle
            title="Priority-Aware vs FCFS Baseline"
            sub={activeRun.summaryNotes || 'Latest persisted allocation simulation comparison'}
            action={<button className="text-button" onClick={() => setTab('Allocations')}>Open details →</button>}
          />
          <ComparisonChart run={activeRun} />
        </section>
      )}

      <div className="section-grid">
        <section className="panel">
          <PanelTitle
            title="Active emergencies"
            sub="Latest registered incidents"
            action={<button className="text-button" onClick={() => setTab('Emergencies')}>View all →</button>}
          />
          {emergencies.length ? (
            <div className="table-wrap">
              <table>
                <thead><tr><th>Emergency</th><th>Location</th><th>Severity</th><th>Population</th></tr></thead>
                <tbody>
                  {emergencies.slice(0, 5).map(e => (
                    <tr key={e.id}>
                      <td><b>{e.name}</b></td>
                      <td>{e.location}</td>
                      <td><span className={pillClass(e.severity)}>{e.severity}</span></td>
                      <td>{formatNum(e.affectedPopulation)}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          ) : <Empty text="No emergencies registered yet." />}
        </section>

        <section className="panel">
          <PanelTitle
            title="Critical demand queue"
            sub="Unmet requests awaiting allocation"
            action={<button className="text-button" onClick={() => setTab('Requests')}>View all →</button>}
          />
          {openShortages.length ? openShortages.slice(0, 5).map(r => (
            <div className="queue-row" key={r.id}>
              <div className="queue-bullet" />
              <div className="queue-main">
                <b>{r.resourceType} · {r.emergency?.location}</b>
                <small>{formatNum(r.shortage)} units unmet · deadline {r.hoursToDeadline}h</small>
              </div>
              <span className={pillClass(r.urgency)}>{r.urgency}</span>
            </div>
          )) : <Empty text="No outstanding shortages." />}
        </section>
      </div>

      <section className="panel">
        <PanelTitle
          title="Recent allocations"
          sub="Human approval is required before inventory is reserved."
          action={<button className="text-button" onClick={() => setTab('Allocations')}>Manage →</button>}
        />
        {allocations.length ? (
          <div className="table-wrap">
            <table>
              <thead><tr><th>Request</th><th>Warehouse</th><th>Resource</th><th>Quantity</th><th>Score</th><th>Status</th></tr></thead>
              <tbody>
                {allocations.slice(0, 6).map(a => (
                  <tr key={a.id}>
                    <td>#{a.resourceRequest?.id} · {a.resourceRequest?.emergency?.location}</td>
                    <td>{a.warehouse?.name}</td>
                    <td>{a.resourceRequest?.resourceType}</td>
                    <td><b>{formatNum(a.quantity)}</b></td>
                    <td>{Number(a.priorityScore).toFixed(1)}</td>
                    <td><span className={pillClass(a.status)}>{a.status}</span></td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        ) : <Empty text="Run the allocation engine to generate recommendations." />}
      </section>

      {systemStatus && (
        <section className="panel aws-strip">
          <b><Cloud size={15} /> Backend, Database & Cloud Configuration</b>
          <div className="aws-pills">
            <span className={systemStatus.databasePersistent ? 'pill approved' : 'pill medium'}>
              DB: {systemStatus.databaseEngine || 'Unknown'}{systemStatus.databasePersistent ? '' : ' (Demo)'}
            </span>
            <span className={systemStatus.s3Active ? 'pill approved' : 'pill neutral'}>S3 Storage: {systemStatus.s3Active ? 'AWS LIVE' : 'SERVER DISK'}</span>
            <span className={systemStatus.sqsActive ? 'pill approved' : 'pill neutral'}>SQS Queue: {systemStatus.sqsActive ? 'AWS LIVE' : 'DB OUTBOX'}</span>
            <span className={systemStatus.snsActive ? 'pill approved' : 'pill neutral'}>SNS Alerts: {systemStatus.snsActive ? 'AWS LIVE' : 'SERVER LOG'}</span>
            <span className={systemStatus.cloudWatchActive ? 'pill approved' : 'pill neutral'}>CloudWatch: {systemStatus.cloudWatchActive ? 'AWS LIVE' : 'DISABLED'}</span>
          </div>
        </section>
      )}
    </>
  )
}

function Emergencies({ data, canCreate, isCoordinator, busy, act, onRequestSupplies, onAttach }) {
  const initial = { name: '', location: '', emergencyType: 'Flood', affectedPopulation: 1000, severity: 'HIGH', latitude: '', longitude: '', description: '' }
  const [f, setF] = useState(initial)
  const [formError, setFormError] = useState('')
  const [q, setQ] = useState('')

  const filtered = useMemo(() => {
    const s = q.trim().toLowerCase()
    return s ? data.filter(e => `${e.name} ${e.location} ${e.emergencyType} ${e.severity}`.toLowerCase().includes(s)) : data
  }, [data, q])

  const fillSample = () => {
    setFormError('')
    setF({
      name: 'Godavari River Flood Response',
      location: 'Rajahmundry, Andhra Pradesh',
      emergencyType: 'Flood',
      affectedPopulation: 8500,
      severity: 'CRITICAL',
      latitude: '17.0005',
      longitude: '81.8040',
      description: 'Severe embankment breach flooding residential wards; urgent medicines, drinking water, food packets, and shelter kits required.'
    })
  }

  const submit = async e => {
    e.preventDefault()
    if (!f.name.trim() || !f.location.trim()) {
      setFormError('Please enter both the emergency name and the affected location before saving.')
      return
    }
    setFormError('')
    const payload = {
      name: f.name.trim(),
      location: f.location.trim(),
      emergencyType: f.emergencyType,
      affectedPopulation: Number(f.affectedPopulation),
      severity: f.severity,
      latitude: f.latitude === '' ? null : Number(f.latitude),
      longitude: f.longitude === '' ? null : Number(f.longitude),
      description: f.description.trim() || null
    }
    const res = await act(() => api.createEmergency(payload), d => `Emergency "${d.name}" registered (#${d.id}). Next: submit resource requests.`)
    if (res.ok) setF(initial)
  }

  return (
    <>
      <PageTitle kicker="INCIDENT MANAGEMENT" title="Emergencies" desc="Register incidents with location and coordinates for distance and deadline feasibility." />

      {canCreate && (
        <div className="panel form-panel">
          <div className="panel-head">
            <h3><Plus size={16} /> Register emergency</h3>
            <button type="button" className="btn small secondary" onClick={fillSample}>
              <Sparkles size={13} /> Fill sample incident
            </button>
          </div>
          {formError && <div className="alert"><AlertTriangle size={15} /><span>{formError}</span></div>}
          <form className="form-grid" onSubmit={submit} noValidate>
            <Field label="Emergency name *"><input required value={f.name} onChange={e => { setF({ ...f, name: e.target.value }); setFormError('') }} placeholder="Riverbank Flood Response" /></Field>
            <Field label="Location *"><input required value={f.location} onChange={e => { setF({ ...f, location: e.target.value }); setFormError('') }} placeholder="City / district / area" /></Field>
            <Field label="Type"><select value={f.emergencyType} onChange={e => setF({ ...f, emergencyType: e.target.value })}>{EMERGENCY_TYPES.map(x => <option key={x} value={x}>{x}</option>)}</select></Field>
            <Field label="Affected population *"><input required type="number" min="1" value={f.affectedPopulation} onChange={e => setF({ ...f, affectedPopulation: e.target.value })} /></Field>
            <Field label="Severity"><select value={f.severity} onChange={e => setF({ ...f, severity: e.target.value })}>{SEVERITIES.map(x => <option key={x} value={x}>{x}</option>)}</select></Field>
            <Field label="Latitude (optional)"><input type="number" step="any" min="-90" max="90" value={f.latitude} onChange={e => setF({ ...f, latitude: e.target.value })} placeholder="17.3616" /></Field>
            <Field label="Longitude (optional)"><input type="number" step="any" min="-180" max="180" value={f.longitude} onChange={e => setF({ ...f, longitude: e.target.value })} placeholder="78.4747" /></Field>
            <Field label="Description"><input value={f.description} onChange={e => setF({ ...f, description: e.target.value })} placeholder="Brief situation summary" /></Field>
            <div className="form-end"><button className="btn primary" disabled={busy}>Save emergency</button></div>
          </form>
        </div>
      )}

      <section className="panel">
        <PanelTitle
          title="Registered emergencies"
          count={filtered.length}
          action={<div className="search-box"><Search size={14} /><input placeholder="Filter..." value={q} onChange={e => setQ(e.target.value)} /></div>}
        />
        {filtered.length ? (
          <div className="table-wrap">
            <table>
              <thead><tr><th>ID</th><th>Name</th><th>Location</th><th>Type</th><th>Severity</th><th>Population</th><th>Status</th><th>Actions</th></tr></thead>
              <tbody>
                {filtered.map(e => (
                  <tr key={e.id}>
                    <td>#{e.id}</td>
                    <td>
                      <b>{e.name}</b>
                      {e.description && <small className="cell-sub wrap-sub">{e.description}</small>}
                      {e.latitude != null && <small className="cell-sub">{e.latitude.toFixed(3)}, {e.longitude.toFixed(3)}</small>}
                    </td>
                    <td>{e.location}</td>
                    <td>{e.emergencyType}</td>
                    <td><span className={pillClass(e.severity)}>{e.severity}</span></td>
                    <td>{formatNum(e.affectedPopulation)}</td>
                    <td>
                      {isCoordinator ? (
                        <select
                          className="inline-select"
                          value={e.status}
                          disabled={busy}
                          onChange={ev => act(() => api.updateEmergencyStatus(e.id, ev.target.value), 'Emergency status updated')}
                        >
                          {['ACTIVE', 'CONTAINED', 'RESOLVED', 'CLOSED'].map(st => <option key={st} value={st}>{st}</option>)}
                        </select>
                      ) : <span className={pillClass(e.status)}>{e.status}</span>}
                    </td>
                    <td>
                      <div className="btn-row">
                        {canCreate && (
                          <button className="btn small secondary" onClick={() => onRequestSupplies(e.id)}>
                            <ArrowRight size={12} /> Request
                          </button>
                        )}
                        <button className="btn small secondary" onClick={() => onAttach(e)}><Paperclip size={13} /> Files</button>
                      </div>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        ) : <Empty text="No matching emergencies found." />}
      </section>
    </>
  )
}

function RequestsView({ data, emergencies, preselectedEmergencyId, clearPreselected, canCreate, isCoordinator, busy, act }) {
  const [f, setF] = useState({ emergencyId: '', resourceType: 'Medicines', requiredQuantity: 500, locallyAvailable: 100, urgency: 'CRITICAL', hoursToDeadline: 12, notes: '' })

  useEffect(() => {
    if (preselectedEmergencyId) {
      setF(x => ({ ...x, emergencyId: preselectedEmergencyId }))
      clearPreselected()
    } else if (emergencies.length && !f.emergencyId) {
      setF(x => ({ ...x, emergencyId: String(emergencies[0].id) }))
    }
  }, [emergencies, preselectedEmergencyId])

  const submit = async e => {
    e.preventDefault()
    const res = await act(() => api.createRequest({
      emergencyId: Number(f.emergencyId),
      resourceType: f.resourceType,
      requiredQuantity: Number(f.requiredQuantity),
      locallyAvailable: Number(f.locallyAvailable),
      urgency: f.urgency,
      hoursToDeadline: Number(f.hoursToDeadline),
      notes: f.notes || null
    }), d => `Request #${d.id} submitted (${formatNum(d.shortage)} ${d.resourceType} shortage)`)
    if (res.ok) setF(x => ({ ...x, notes: '' }))
  }

  return (
    <>
      <PageTitle kicker="NEEDS ASSESSMENT" title="Resource requests" desc="Track required units, local stock, already-allocated fulfillment, and remaining shortage." />

      {canCreate && (
        <div className="panel form-panel">
          <h3><Plus size={16} /> Submit resource request</h3>
          {!emergencies.length ? <Empty text="Register an emergency before creating a request." /> : (
            <form className="form-grid" onSubmit={submit}>
              <Field label="Emergency">
                <select value={f.emergencyId} onChange={e => setF({ ...f, emergencyId: e.target.value })}>
                  {emergencies.map(x => <option key={x.id} value={x.id}>#{x.id} · {x.name} — {x.location}</option>)}
                </select>
              </Field>
              <Field label="Resource type">
                <select value={f.resourceType} onChange={e => setF({ ...f, resourceType: e.target.value })}>
                  {RESOURCE_TYPES.map(x => <option key={x} value={x}>{x}</option>)}
                </select>
              </Field>
              <Field label="Required quantity"><input type="number" min="1" value={f.requiredQuantity} onChange={e => setF({ ...f, requiredQuantity: e.target.value })} /></Field>
              <Field label="Locally available"><input type="number" min="0" value={f.locallyAvailable} onChange={e => setF({ ...f, locallyAvailable: e.target.value })} /></Field>
              <Field label="Urgency"><select value={f.urgency} onChange={e => setF({ ...f, urgency: e.target.value })}>{SEVERITIES.map(x => <option key={x} value={x}>{x}</option>)}</select></Field>
              <Field label="Deadline (hours)"><input type="number" min="1" max="720" value={f.hoursToDeadline} onChange={e => setF({ ...f, hoursToDeadline: e.target.value })} /></Field>
              <Field label="Notes"><input value={f.notes} onChange={e => setF({ ...f, notes: e.target.value })} placeholder="Optional context" /></Field>
              <div className="form-end"><button className="btn primary" disabled={busy}>Submit request</button></div>
            </form>
          )}
        </div>
      )}

      <section className="panel">
        <PanelTitle title="All requests" count={data.length} />
        {data.length ? (
          <div className="table-wrap">
            <table>
              <thead><tr><th>ID</th><th>Emergency</th><th>Resource</th><th>Required</th><th>Local</th><th>Fulfilled</th><th>Shortage</th><th>Deadline</th><th>Urgency</th><th>Status</th>{isCoordinator && <th>Action</th>}</tr></thead>
              <tbody>
                {data.map(r => (
                  <tr key={r.id}>
                    <td>#{r.id}</td>
                    <td>{r.emergency?.name}</td>
                    <td><b>{r.resourceType}</b></td>
                    <td>{formatNum(r.requiredQuantity)}</td>
                    <td>{formatNum(r.locallyAvailable)}</td>
                    <td className="success-text">{formatNum(r.fulfilledQuantity)}</td>
                    <td><b className={r.shortage > 0 ? 'danger-text' : 'success-text'}>{formatNum(r.shortage)}</b></td>
                    <td>{r.hoursToDeadline}h</td>
                    <td><span className={pillClass(r.urgency)}>{r.urgency}</span></td>
                    <td><span className={pillClass(r.status)}>{r.status}</span></td>
                    {isCoordinator && (
                      <td>
                        {r.status === 'PENDING' && r.fulfilledQuantity === 0 ? (
                          <button className="btn small danger" disabled={busy} onClick={() => act(() => api.updateRequestStatus(r.id, 'REJECTED'), 'Request rejected')}>Reject</button>
                        ) : <span className="muted">—</span>}
                      </td>
                    )}
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        ) : <Empty text="No resource requests yet." />}
      </section>
    </>
  )
}

function Warehouses({ data, canCreate, busy, act }) {
  const initial = { name: '', location: '', dispatchCapacityPerRun: 5000, transportCapacityPerRun: 3500, maxDeliveryDistanceKm: 400, avgSpeedKmh: 45, latitude: '', longitude: '' }
  const [f, setF] = useState(initial)

  const submit = async e => {
    e.preventDefault()
    const payload = {
      name: f.name,
      location: f.location,
      dispatchCapacityPerRun: Number(f.dispatchCapacityPerRun),
      transportCapacityPerRun: Number(f.transportCapacityPerRun),
      maxDeliveryDistanceKm: Number(f.maxDeliveryDistanceKm),
      avgSpeedKmh: Number(f.avgSpeedKmh),
      latitude: f.latitude === '' ? null : Number(f.latitude),
      longitude: f.longitude === '' ? null : Number(f.longitude)
    }
    const res = await act(() => api.createWarehouse(payload), 'Warehouse created')
    if (res.ok) setF(initial)
  }

  return (
    <>
      <PageTitle kicker="SUPPLY NETWORK" title="Warehouses" desc="Configure dispatch limits, transport capacity, delivery radius, and transit speed." />

      {canCreate && (
        <div className="panel form-panel">
          <h3><Plus size={16} /> Add warehouse</h3>
          <form className="form-grid" onSubmit={submit}>
            <Field label="Warehouse name *"><input required value={f.name} onChange={e => setF({ ...f, name: e.target.value })} placeholder="Central Relief Depot" /></Field>
            <Field label="Location *"><input required value={f.location} onChange={e => setF({ ...f, location: e.target.value })} placeholder="City / district" /></Field>
            <Field label="Dispatch cap / run"><input required type="number" min="1" value={f.dispatchCapacityPerRun} onChange={e => setF({ ...f, dispatchCapacityPerRun: e.target.value })} /></Field>
            <Field label="Transport cap / run"><input required type="number" min="1" value={f.transportCapacityPerRun} onChange={e => setF({ ...f, transportCapacityPerRun: e.target.value })} /></Field>
            <Field label="Max range (km)"><input required type="number" min="1" value={f.maxDeliveryDistanceKm} onChange={e => setF({ ...f, maxDeliveryDistanceKm: e.target.value })} /></Field>
            <Field label="Avg speed (km/h)"><input required type="number" min="5" value={f.avgSpeedKmh} onChange={e => setF({ ...f, avgSpeedKmh: e.target.value })} /></Field>
            <Field label="Latitude (optional)"><input type="number" step="any" min="-90" max="90" value={f.latitude} onChange={e => setF({ ...f, latitude: e.target.value })} placeholder="17.4435" /></Field>
            <Field label="Longitude (optional)"><input type="number" step="any" min="-180" max="180" value={f.longitude} onChange={e => setF({ ...f, longitude: e.target.value })} placeholder="78.4691" /></Field>
            <div className="form-end"><button className="btn primary" disabled={busy}>Add warehouse</button></div>
          </form>
        </div>
      )}

      <div className="card-grid">
        {data.map(w => (
          <div className="panel warehouse-card" key={w.id}>
            <div className="warehouse-symbol"><Building2 size={18} /></div>
            <h3>{w.name}</h3>
            <p>{w.location}</p>
            <div className="warehouse-stats">
              <div><span>Dispatch cap</span><b>{formatNum(w.dispatchCapacityPerRun)}</b></div>
              <div><span>Transport cap</span><b>{formatNum(w.transportCapacityPerRun)}</b></div>
              <div><span>Max radius</span><b>{w.maxDeliveryDistanceKm} km</b></div>
              <div><span>Avg speed</span><b>{w.avgSpeedKmh} km/h</b></div>
            </div>
          </div>
        ))}
      </div>
      {!data.length && <div className="panel"><Empty text="No warehouses registered yet." /></div>}
    </>
  )
}

function InventoryView({ data, warehouses, canManage, busy, act }) {
  const [f, setF] = useState({ warehouseId: '', resourceType: 'Blankets', totalQuantity: 500 })
  const [adjusting, setAdjusting] = useState(null)
  const [adj, setAdj] = useState({ restockDelta: 0, damagedDelta: 0 })

  useEffect(() => {
    if (warehouses.length && !f.warehouseId) setF(x => ({ ...x, warehouseId: String(warehouses[0].id) }))
  }, [warehouses])

  const submitAdd = async e => {
    e.preventDefault()
    await act(() => api.addInventory({
      warehouseId: Number(f.warehouseId),
      resourceType: f.resourceType,
      totalQuantity: Number(f.totalQuantity)
    }), 'Inventory updated')
  }

  const submitAdjust = async e => {
    e.preventDefault()
    const res = await act(() => api.adjustInventory(adjusting.id, {
      restockDelta: Number(adj.restockDelta || 0),
      damagedDelta: Number(adj.damagedDelta || 0)
    }), 'Stock adjustment recorded')
    if (res.ok) { setAdjusting(null); setAdj({ restockDelta: 0, damagedDelta: 0 }) }
  }

  return (
    <>
      <PageTitle kicker="STOCK CONTROL" title="Inventory" desc="Stock moves atomically from Available → Reserved (on Approval) → Dispatched (on Dispatch)." />

      {canManage && (
        <div className="panel form-panel">
          <h3><Plus size={16} /> Add stock</h3>
          {!warehouses.length ? <Empty text="Create a warehouse first." /> : (
            <form className="form-grid" onSubmit={submitAdd}>
              <Field label="Warehouse">
                <select value={f.warehouseId} onChange={e => setF({ ...f, warehouseId: e.target.value })}>
                  {warehouses.map(w => <option key={w.id} value={w.id}>{w.name}</option>)}
                </select>
              </Field>
              <Field label="Resource">
                <select value={f.resourceType} onChange={e => setF({ ...f, resourceType: e.target.value })}>
                  {RESOURCE_TYPES.map(x => <option key={x} value={x}>{x}</option>)}
                </select>
              </Field>
              <Field label="Quantity to add"><input type="number" min="0" value={f.totalQuantity} onChange={e => setF({ ...f, totalQuantity: e.target.value })} /></Field>
              <div className="form-end"><button className="btn primary" disabled={busy}>Add inventory</button></div>
            </form>
          )}
        </div>
      )}

      <section className="panel">
        <PanelTitle title="Stock position" count={data.length} />
        {data.length ? (
          <div className="table-wrap">
            <table>
              <thead><tr><th>Warehouse</th><th>Resource</th><th>Total</th><th>Reserved</th><th>Dispatched</th><th>Damaged</th><th>Available</th>{canManage && <th>Adjust</th>}</tr></thead>
              <tbody>
                {data.map(i => (
                  <tr key={i.id}>
                    <td>{i.warehouse?.name}</td>
                    <td><b>{i.resourceType}</b></td>
                    <td>{formatNum(i.totalQuantity)}</td>
                    <td><b className={i.reservedQuantity > 0 ? 'warn-text' : 'muted'}>{formatNum(i.reservedQuantity)}</b></td>
                    <td><b className={i.dispatchedQuantity > 0 ? 'info-text' : 'muted'}>{formatNum(i.dispatchedQuantity)}</b></td>
                    <td>{formatNum(i.damagedQuantity)}</td>
                    <td><b className="success-text">{formatNum(i.availableQuantity)}</b></td>
                    {canManage && (
                      <td>
                        <button className="btn small secondary" onClick={() => { setAdjusting(i); setAdj({ restockDelta: 0, damagedDelta: 0 }) }}>
                          <Wrench size={12} /> Adjust
                        </button>
                      </td>
                    )}
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        ) : <Empty text="No inventory recorded yet." />}
      </section>

      {adjusting && (
        <div className="modal-backdrop" onClick={() => setAdjusting(null)}>
          <div className="modal-card small" onClick={e => e.stopPropagation()}>
            <div className="panel-head">
              <div><h3>Adjust Stock</h3><p>{adjusting.warehouse?.name} · {adjusting.resourceType}</p></div>
              <button className="icon-button" onClick={() => setAdjusting(null)}><X size={16} /></button>
            </div>
            <form className="auth-form" onSubmit={submitAdjust}>
              <Field label="Restock units (+)"><input type="number" min="0" value={adj.restockDelta} onChange={e => setAdj({ ...adj, restockDelta: e.target.value })} /></Field>
              <Field label="Damaged units (+)"><input type="number" min="0" max={adjusting.availableQuantity + Number(adj.restockDelta || 0)} value={adj.damagedDelta} onChange={e => setAdj({ ...adj, damagedDelta: e.target.value })} /></Field>
              <button className="btn primary full" disabled={busy}>Apply adjustment</button>
            </form>
          </div>
        </div>
      )}
    </>
  )
}

function WarehouseMatchInspector({ emergencies, requests, warehouses, inventory }) {
  const openRequests = useMemo(
    () => requests.filter(r => r.status !== 'REJECTED' && r.shortage > 0),
    [requests]
  )
  const [selectedEmId, setSelectedEmId] = useState('')
  const [selectedReqId, setSelectedReqId] = useState('')

  useEffect(() => {
    if (!selectedEmId && openRequests.length) {
      setSelectedEmId(String(openRequests[0].emergency?.id || ''))
    }
  }, [openRequests, selectedEmId])

  const filteredReqs = useMemo(
    () => (selectedEmId ? openRequests.filter(r => String(r.emergency?.id) === selectedEmId) : openRequests),
    [openRequests, selectedEmId]
  )

  useEffect(() => {
    if (filteredReqs.length && !filteredReqs.some(r => String(r.id) === selectedReqId)) {
      setSelectedReqId(String(filteredReqs[0].id))
    } else if (!filteredReqs.length) {
      setSelectedReqId('')
    }
  }, [filteredReqs, selectedReqId])

  const req = filteredReqs.find(r => String(r.id) === selectedReqId) || null

  const matches = useMemo(() => {
    if (!req) return []
    const key = String(req.resourceType || '').trim().toLowerCase()
    return warehouses.map(w => {
      const inv = inventory.find(
        i => i.warehouse?.id === w.id && String(i.resourceType || '').trim().toLowerCase() === key
      )
      const avail = inv ? inv.availableQuantity : 0
      const dist = haversineKm(w.latitude, w.longitude, req.emergency?.latitude, req.emergency?.longitude)
      const eta = dist != null ? dist / Math.max(5, w.avgSpeedKmh || 45) : null
      let status = 'FEASIBLE'
      if (avail <= 0) status = 'NO_STOCK'
      else if (dist != null && dist > w.maxDeliveryDistanceKm) status = 'OUT_OF_RANGE'
      else if (eta != null && eta > req.hoursToDeadline) status = 'MISSES_DEADLINE'
      const maxFromWh = status === 'FEASIBLE'
        ? Math.min(req.shortage, avail, w.dispatchCapacityPerRun, w.transportCapacityPerRun)
        : 0
      return { w, avail, dist, eta, status, maxFromWh }
    }).sort((a, b) => {
      if ((a.status === 'FEASIBLE') !== (b.status === 'FEASIBLE')) return a.status === 'FEASIBLE' ? -1 : 1
      return (a.dist ?? 99999) - (b.dist ?? 99999)
    })
  }, [req, warehouses, inventory])

  if (!openRequests.length) return null

  return (
    <section className="panel">
      <PanelTitle
        title="Suitable Warehouse Inspector"
        sub="Select an emergency and request to inspect matching stock, distance, ETA, and feasibility before generating allocations."
      />
      <div className="matcher-controls">
        <Field label="1. Select Emergency">
          <select value={selectedEmId} onChange={e => setSelectedEmId(e.target.value)}>
            <option value="">All emergencies with open shortages</option>
            {emergencies.map(em => (
              <option key={em.id} value={em.id}>#{em.id} · {em.name} ({em.severity})</option>
            ))}
          </select>
        </Field>
        <Field label="2. Select Resource Request">
          <select value={selectedReqId} onChange={e => setSelectedReqId(e.target.value)}>
            {filteredReqs.map(r => (
              <option key={r.id} value={r.id}>
                #{r.id} · {r.resourceType} — shortage {formatNum(r.shortage)} ({r.urgency}, {r.hoursToDeadline}h deadline)
              </option>
            ))}
          </select>
        </Field>
      </div>

      {req ? (
        <div className="table-wrap">
          <table>
            <thead><tr><th>Warehouse</th><th>Available Stock</th><th>Dispatch Cap</th><th>Transport Cap</th><th>Distance</th><th>ETA vs {req.hoursToDeadline}h</th><th>Can Supply</th><th>Feasibility</th></tr></thead>
            <tbody>
              {matches.map(m => (
                <tr key={m.w.id}>
                  <td><b>{m.w.name}</b><small className="cell-sub">{m.w.location}</small></td>
                  <td><b className={m.avail > 0 ? 'success-text' : 'muted'}>{formatNum(m.avail)}</b></td>
                  <td>{formatNum(m.w.dispatchCapacityPerRun)}</td>
                  <td>{formatNum(m.w.transportCapacityPerRun)}</td>
                  <td>{m.dist != null ? `${m.dist.toFixed(1)} km` : 'N/A'}</td>
                  <td>{m.eta != null ? `${m.eta.toFixed(1)} h` : 'Assumed OK'}</td>
                  <td><b>{formatNum(m.maxFromWh)}</b></td>
                  <td>
                    <span className={pillClass(m.status === 'FEASIBLE' ? 'APPROVED' : m.status === 'NO_STOCK' ? 'NEUTRAL' : 'CRITICAL')}>
                      {m.status.replaceAll('_', ' ')}
                    </span>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      ) : <Empty text="No open shortage requests for the selected emergency." />}
    </section>
  )
}

function AllocationsView({ data, emergencies, requests, warehouses, inventory, runs, shipments, activeRun, isCoordinator, canShip, busy, act }) {
  const [shipModal, setShipModal] = useState(null)
  const [shipForm, setShipForm] = useState({ vehicleRef: '', driverName: '', deliveryNotes: '' })

  const shipmentByAlloc = useMemo(() => {
    const m = {}
    shipments.forEach(s => { if (s.allocation?.id) m[s.allocation.id] = s })
    return m
  }, [shipments])

  const submitShipment = async e => {
    e.preventDefault()
    const res = await act(() => api.createShipment({
      allocationId: shipModal.id,
      vehicleRef: shipForm.vehicleRef || null,
      driverName: shipForm.driverName || null,
      deliveryNotes: shipForm.deliveryNotes || null
    }), s => `Shipment ${s.trackingCode} created — open Shipments tab to dispatch.`)
    if (res.ok) { setShipModal(null); setShipForm({ vehicleRef: '', driverName: '', deliveryNotes: '' }) }
  }

  return (
    <>
      <PageTitle
        kicker="DECISION SUPPORT"
        title="Allocation center"
        desc="Inspect suitable warehouses, generate constraint-aware recommendations, compare against FCFS, and approve reservations."
        action={isCoordinator && (
          <button className="btn primary" disabled={busy} onClick={() => act(() => api.generate(), r => `Allocation Run #${r.runId}: ${r.summaryNotes}`)}>
            <Zap size={15} /> {busy ? 'Running...' : 'Generate allocation'}
          </button>
        )}
      />

      <WarehouseMatchInspector
        emergencies={emergencies}
        requests={requests}
        warehouses={warehouses}
        inventory={inventory}
      />

      {activeRun && (
        <section className="panel">
          <PanelTitle
            title="Priority-Aware vs First-Come-First-Served"
            sub={activeRun.summaryNotes || 'Evaluated on identical inventory, dispatch, transport, and feasibility constraints.'}
          />
          <ComparisonChart run={activeRun} />
        </section>
      )}

      <section className="panel">
        <PanelTitle title="Recommendations & approved reservations" count={data.length} />
        {data.length ? (
          <div className="table-wrap">
            <table>
              <thead><tr><th>ID</th><th>Request</th><th>Warehouse</th><th>Resource</th><th>Qty</th><th>Score</th><th>Distance / ETA</th><th>Status</th><th>Actions</th></tr></thead>
              <tbody>
                {data.map(a => {
                  const existingShip = shipmentByAlloc[a.id]
                  const invMatch = inventory.find(i => i.id === a.inventory?.id)
                  return (
                    <tr key={a.id}>
                      <td>#{a.id}</td>
                      <td>#{a.resourceRequest?.id} · {a.resourceRequest?.emergency?.location}</td>
                      <td>{a.warehouse?.name}</td>
                      <td><b>{a.resourceRequest?.resourceType}</b></td>
                      <td>
                        <b>{formatNum(a.quantity)}</b>
                        {a.status === 'RECOMMENDED' && invMatch && (
                          <small className="cell-sub">{formatNum(invMatch.availableQuantity)} avail now</small>
                        )}
                      </td>
                      <td>{Number(a.priorityScore).toFixed(1)}</td>
                      <td>{a.distanceKm != null ? `${a.distanceKm} km · ${a.estimatedTransitHours}h` : 'N/A'}</td>
                      <td><span className={pillClass(a.status)}>{a.status}</span></td>
                      <td>
                        <div className="btn-row">
                          {a.status === 'RECOMMENDED' && isCoordinator && (
                            <>
                              <button
                                className="btn small primary"
                                disabled={busy}
                                onClick={() => act(
                                  () => api.approve(a.id),
                                  `Approved #${a.id}: reserved ${formatNum(a.quantity)} ${a.resourceRequest?.resourceType} at ${a.warehouse?.name}.`
                                )}
                              >
                                Approve
                              </button>
                              <button className="btn small danger" disabled={busy} onClick={() => act(() => api.reject(a.id), `Allocation #${a.id} rejected`)}>Reject</button>
                            </>
                          )}
                          {a.status === 'APPROVED' && !existingShip && canShip && (
                            <button className="btn small secondary" disabled={busy} onClick={() => setShipModal(a)}>
                              <Truck size={12} /> Create Shipment
                            </button>
                          )}
                          {a.status === 'APPROVED' && isCoordinator && (!existingShip || existingShip.status === 'READY_FOR_DISPATCH') && (
                            <button className="btn small danger" disabled={busy} onClick={() => act(() => api.cancel(a.id), `Allocation #${a.id} cancelled and stock released`)}>
                              <XCircle size={12} /> Cancel
                            </button>
                          )}
                          {existingShip && (
                            <span className="pill neutral">{existingShip.trackingCode}</span>
                          )}
                        </div>
                      </td>
                    </tr>
                  )
                })}
              </tbody>
            </table>
          </div>
        ) : <Empty text="No allocations yet. Coordinators can trigger a run above." />}
      </section>

      {data.some(a => a.explanation) && (
        <section className="panel">
          <PanelTitle title="Decision explanations" sub="Deterministic constraint breakdown per line" />
          {data.slice(0, 8).map(a => (
            <div className="explain-row" key={a.id}>
              <CheckCircle2 size={15} />
              <span><b>#{a.id} ({a.warehouse?.name} → {a.resourceRequest?.emergency?.location}):</b> {a.explanation}</span>
            </div>
          ))}
        </section>
      )}

      {runs.length > 0 && (
        <section className="panel">
          <PanelTitle title={<><History size={15} /> Allocation run history</>} count={runs.length} />
          <div className="table-wrap">
            <table>
              <thead><tr><th>Run</th><th>Total Shortage</th><th>Priority Alloc</th><th>FCFS Alloc</th><th>Priority Critical</th><th>FCFS Critical</th><th>Skipped</th><th>Weighted Δ</th></tr></thead>
              <tbody>
                {runs.map(r => (
                  <tr key={r.id}>
                    <td>#{r.id}</td>
                    <td>{formatNum(r.totalShortage)}</td>
                    <td><b>{formatNum(r.priorityAllocated)}</b></td>
                    <td>{formatNum(r.fcfsAllocated)}</td>
                    <td className="success-text"><b>{formatNum(r.priorityCriticalFulfilled)}</b></td>
                    <td>{formatNum(r.fcfsCriticalFulfilled)}</td>
                    <td>{formatNum(r.infeasibleCount)}</td>
                    <td className={r.priorityWeightedScore >= r.fcfsWeightedScore ? 'success-text' : 'danger-text'}>
                      {(r.priorityWeightedScore - r.fcfsWeightedScore >= 0 ? '+' : '') + (r.priorityWeightedScore - r.fcfsWeightedScore).toFixed(1)}
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </section>
      )}

      {shipModal && (
        <div className="modal-backdrop" onClick={() => setShipModal(null)}>
          <div className="modal-card small" onClick={e => e.stopPropagation()}>
            <div className="panel-head">
              <div><h3>Create Shipment</h3><p>Allocation #{shipModal.id} · {formatNum(shipModal.quantity)} {shipModal.resourceRequest?.resourceType}</p></div>
              <button className="icon-button" onClick={() => setShipModal(null)}><X size={16} /></button>
            </div>
            <form className="auth-form" onSubmit={submitShipment}>
              <Field label="Vehicle reference"><input value={shipForm.vehicleRef} onChange={e => setShipForm({ ...shipForm, vehicleRef: e.target.value })} placeholder="TS-09-UB-4421" /></Field>
              <Field label="Driver name"><input value={shipForm.driverName} onChange={e => setShipForm({ ...shipForm, driverName: e.target.value })} placeholder="Ramesh Kumar" /></Field>
              <Field label="Dispatch notes"><input value={shipForm.deliveryNotes} onChange={e => setShipForm({ ...shipForm, deliveryNotes: e.target.value })} placeholder="Optional route notes" /></Field>
              <button className="btn primary full" disabled={busy}>Create shipment</button>
            </form>
          </div>
        </div>
      )}
    </>
  )
}

function ShipmentsView({ data, awaitingCount, goToAllocations, canManage, busy, act, onAttach }) {
  const nextMap = {
    READY_FOR_DISPATCH: 'DISPATCHED',
    DISPATCHED: 'IN_TRANSIT',
    IN_TRANSIT: 'DELIVERED'
  }
  const counts = {
    READY_FOR_DISPATCH: data.filter(s => s.status === 'READY_FOR_DISPATCH').length,
    DISPATCHED: data.filter(s => s.status === 'DISPATCHED').length,
    IN_TRANSIT: data.filter(s => s.status === 'IN_TRANSIT').length,
    DELIVERED: data.filter(s => s.status === 'DELIVERED').length
  }

  return (
    <>
      <PageTitle
        kicker="RELIEF MOVEMENT"
        title="Shipment tracking"
        desc="Strict sequential state machine: Ready → Dispatched → In Transit → Delivered."
        action={awaitingCount > 0 && (
          <button className="btn secondary" onClick={goToAllocations}>
            <Zap size={15} /> {awaitingCount} approved awaiting shipment →
          </button>
        )}
      />

      <div className="pipeline-grid">
        {Object.entries(counts).map(([stage, count]) => (
          <div className="pipeline-card" key={stage}>
            <small>{stage.replaceAll('_', ' ')}</small>
            <b>{count}</b>
          </div>
        ))}
      </div>

      <section className="panel">
        <PanelTitle title="Active & completed shipments" count={data.length} />
        {data.length ? (
          <div className="table-wrap">
            <table>
              <thead><tr><th>Tracking</th><th>Destination</th><th>Warehouse</th><th>Resource</th><th>Qty</th><th>Vehicle</th><th>Status</th><th>Proof</th><th>Update</th></tr></thead>
              <tbody>
                {data.map(s => {
                  const nxt = nextMap[s.status]
                  return (
                    <tr key={s.id}>
                      <td><b>{s.trackingCode}</b>{s.driverName && <small className="cell-sub">{s.driverName}</small>}</td>
                      <td>{s.allocation?.resourceRequest?.emergency?.location}</td>
                      <td>{s.allocation?.warehouse?.name}</td>
                      <td>{s.allocation?.resourceRequest?.resourceType}</td>
                      <td><b>{formatNum(s.allocation?.quantity)}</b></td>
                      <td>{s.vehicleRef || <span className="muted">—</span>}</td>
                      <td><span className={pillClass(s.status)}>{s.status.replaceAll('_', ' ')}</span></td>
                      <td><button className="btn small secondary" onClick={() => onAttach(s)}><Paperclip size={13} /> Proof</button></td>
                      <td>
                        {nxt && canManage ? (
                          <button
                            className="btn small primary"
                            disabled={busy}
                            onClick={() => act(() => api.updateShipment(s.id, nxt), `${s.trackingCode} marked ${nxt.replaceAll('_', ' ')}`)}
                          >
                            Mark {nxt.replaceAll('_', ' ')}
                          </button>
                        ) : s.status === 'DELIVERED' ? (
                          <span className="success-text">Complete</span>
                        ) : <span className="muted">Read-only</span>}
                      </td>
                    </tr>
                  )
                })}
              </tbody>
            </table>
          </div>
        ) : <Empty text="No shipments yet. Approve an allocation and click Create Shipment in Allocation Center." />}
      </section>
    </>
  )
}

function AuditEventsView({ auditLogs, events, systemStatus }) {
  return (
    <>
      <PageTitle kicker="GOVERNANCE & CLOUD" title="Audit trail & AWS events" desc="Immutable activity log and SQS/SNS outbox dispatch records." />
      <section className="panel aws-strip">
        <b><Cloud size={15} /> Active Backend & Cloud Integrations</b>
        <div className="aws-pills">
          <span className={systemStatus?.databasePersistent ? 'pill approved' : 'pill medium'}>
            DB: {systemStatus?.databaseEngine || 'Unknown'}
          </span>
          <span className={systemStatus?.s3Active ? 'pill approved' : 'pill neutral'}>S3: {systemStatus?.s3Active ? 'AWS LIVE' : 'SERVER DISK'}</span>
          <span className={systemStatus?.sqsActive ? 'pill approved' : 'pill neutral'}>SQS: {systemStatus?.sqsActive ? 'AWS LIVE' : 'DB OUTBOX'}</span>
          <span className={systemStatus?.snsActive ? 'pill approved' : 'pill neutral'}>SNS: {systemStatus?.snsActive ? 'AWS LIVE' : 'SERVER LOG'}</span>
          <span className={systemStatus?.cloudWatchActive ? 'pill approved' : 'pill neutral'}>CloudWatch: {systemStatus?.cloudWatchActive ? 'AWS LIVE' : 'DISABLED'}</span>
        </div>
      </section>
      <div className="section-grid">
        <section className="panel">
          <PanelTitle title="Audit log" count={auditLogs.length} />
          {auditLogs.length ? (
            <div className="table-wrap">
              <table>
                <thead><tr><th>Action</th><th>Actor</th><th>Entity</th><th>Details</th></tr></thead>
                <tbody>
                  {auditLogs.slice(0, 25).map(l => (
                    <tr key={l.id}>
                      <td><span className="pill neutral">{l.action}</span></td>
                      <td>{l.actorEmail}</td>
                      <td>{l.entityType} #{l.entityId}</td>
                      <td className="wrap-cell">{l.details}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          ) : <Empty text="No audit entries yet." />}
        </section>
        <section className="panel">
          <PanelTitle title="SQS / SNS event outbox" count={events.length} />
          {events.length ? (
            <div className="table-wrap">
              <table>
                <thead><tr><th>Event</th><th>Channel</th><th>Status</th><th>Target</th></tr></thead>
                <tbody>
                  {events.slice(0, 25).map(ev => (
                    <tr key={ev.id}>
                      <td><b>{ev.eventType}</b></td>
                      <td><span className="pill neutral">{ev.channel}</span></td>
                      <td><span className={pillClass(ev.status === 'PUBLISHED' ? 'APPROVED' : 'CRITICAL')}>{ev.status}</span></td>
                      <td>{ev.aggregateType} #{ev.aggregateId}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          ) : <Empty text="No events emitted yet." />}
        </section>
      </div>
    </>
  )
}
