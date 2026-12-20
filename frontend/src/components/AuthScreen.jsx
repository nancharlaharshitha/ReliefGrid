import React, { useState } from 'react'
import { AlertTriangle, ShieldCheck, Truck, Users } from 'lucide-react'
import { useAuth } from '../context/AuthContext'

const DEMO_ACCOUNTS = [
  { label: 'Coordinator', email: 'coordinator@reliefgrid.demo', role: 'COORDINATOR', desc: 'Approve runs, compare FCFS, view audit' },
  { label: 'Warehouse Mgr', email: 'warehouse@reliefgrid.demo', role: 'WAREHOUSE_MANAGER', desc: 'Manage stock, dispatch shipments' },
  { label: 'NGO Officer', email: 'ngo@reliefgrid.demo', role: 'NGO', desc: 'Create emergencies & resource requests' }
]

export function AuthScreen() {
  const { login, register } = useAuth()
  const [mode, setMode] = useState('login')
  const [form, setForm] = useState({
    fullName: '',
    email: '',
    password: '',
    role: 'NGO',
    organization: ''
  })
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')

  const submit = async e => {
    e.preventDefault()
    setBusy(true); setError('')
    try {
      if (mode === 'login') {
        await login(form.email, form.password)
      } else {
        await register({
          fullName: form.fullName,
          email: form.email,
          password: form.password,
          role: form.role,
          organization: form.organization || 'ReliefGrid Partner'
        })
      }
    } catch (err) {
      setError(err.message)
    } finally {
      setBusy(false)
    }
  }

  const quickFill = email => {
    setMode('login')
    setForm(f => ({ ...f, email, password: 'DemoPass#123' }))
    setError('')
  }

  return (
    <div className="auth-shell">
      <div className="auth-hero">
        <div className="brand auth-brand">
          <div className="brand-mark">R</div>
          <div><b>ReliefGrid</b><small>RESPONSE INTELLIGENCE</small></div>
        </div>
        <h1>Coordinate critical relief supplies without guesswork.</h1>
        <p className="auth-lead">
          Constraint-aware allocation combining urgency, shortage ratio, affected population,
          warehouse capacity, and delivery feasibility — backed by transactional reservation locks.
        </p>
        <div className="auth-pillars">
          <div><ShieldCheck size={18} /><span><b>Zero Over-Allocation</b><small>Pessimistic row locking & versioned entities</small></span></div>
          <div><Users size={18} /><span><b>Role-Based Access</b><small>NGOs, warehouse managers & coordinators</small></span></div>
          <div><Truck size={18} /><span><b>Dispatch & Cloud Ready</b><small>S3 evidence, SQS/SNS events & CloudWatch</small></span></div>
        </div>
      </div>

      <div className="auth-card">
        <div className="auth-tabs">
          <button type="button" className={mode === 'login' ? 'active' : ''} onClick={() => { setMode('login'); setError('') }}>Sign in</button>
          <button type="button" className={mode === 'register' ? 'active' : ''} onClick={() => { setMode('register'); setError('') }}>Create account</button>
        </div>

        <h2>{mode === 'login' ? 'Welcome back' : 'Join ReliefGrid'}</h2>
        <p className="auth-sub">
          {mode === 'login' ? 'Sign in with your operational account.' : 'Register to coordinate emergencies and supplies.'}
        </p>

        {error && <div className="alert"><AlertTriangle size={16} />{error}</div>}

        <form className="auth-form" onSubmit={submit}>
          {mode === 'register' && (
            <>
              <label className="field">
                <span>Full name</span>
                <input required value={form.fullName} onChange={e => setForm({ ...form, fullName: e.target.value })} placeholder="Dr. Kavya Menon" />
              </label>
              <label className="field">
                <span>Role</span>
                <select value={form.role} onChange={e => setForm({ ...form, role: e.target.value })}>
                  <option value="NGO">NGO / Field Responder</option>
                  <option value="WAREHOUSE_MANAGER">Warehouse Manager</option>
                  <option value="COORDINATOR">Relief Coordinator</option>
                </select>
              </label>
              <label className="field">
                <span>Organization</span>
                <input value={form.organization} onChange={e => setForm({ ...form, organization: e.target.value })} placeholder="Organization name" />
              </label>
            </>
          )}
          <label className="field">
            <span>Email address</span>
            <input required type="email" value={form.email} onChange={e => setForm({ ...form, email: e.target.value })} placeholder="you@organization.org" />
          </label>
          <label className="field">
            <span>Password</span>
            <input required type="password" minLength={mode === 'register' ? 8 : 1} value={form.password} onChange={e => setForm({ ...form, password: e.target.value })} placeholder={mode === 'register' ? 'At least 8 characters' : 'Enter password'} />
          </label>
          <button className="btn primary full" disabled={busy}>
            {busy ? 'Authenticating...' : (mode === 'login' ? 'Sign in to Operations' : 'Create account')}
          </button>
        </form>

        {mode === 'login' && (
          <div className="demo-panel">
            <div className="demo-head">LOCAL DEMO ACCOUNTS (when demo seed is enabled)</div>
            <div className="demo-grid">
              {DEMO_ACCOUNTS.map(acc => (
                <button key={acc.email} type="button" className="demo-chip" onClick={() => quickFill(acc.email)}>
                  <b>{acc.label}</b>
                  <small>{acc.desc}</small>
                </button>
              ))}
            </div>
          </div>
        )}
      </div>
    </div>
  )
}
