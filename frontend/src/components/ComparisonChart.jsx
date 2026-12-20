import React from 'react'
import {
  BarChart, Bar, XAxis, YAxis, CartesianGrid, Tooltip, Legend, ResponsiveContainer
} from 'recharts'
import { formatNum } from './Shared'

export function ComparisonChart({ run }) {
  if (!run) return null

  const pAlloc = run.priorityAllocated ?? run.priorityMetrics?.allocated ?? 0
  const fAlloc = run.fcfsAllocated ?? run.fcfsMetrics?.allocated ?? 0
  const pCrit = run.priorityCriticalFulfilled ?? run.priorityMetrics?.criticalFulfilled ?? 0
  const fCrit = run.fcfsCriticalFulfilled ?? run.fcfsMetrics?.criticalFulfilled ?? 0
  const pHigh = run.priorityHighFulfilled ?? run.priorityMetrics?.highFulfilled ?? 0
  const fHigh = run.fcfsHighFulfilled ?? run.fcfsMetrics?.highFulfilled ?? 0
  const pFeas = run.priorityDeadlineFeasible ?? run.priorityMetrics?.deadlineFeasibleUnits ?? 0
  const fFeas = run.fcfsDeadlineFeasible ?? run.fcfsMetrics?.deadlineFeasibleUnits ?? 0
  const pScore = run.priorityWeightedScore ?? run.priorityMetrics?.weightedScore ?? 0
  const fScore = run.fcfsWeightedScore ?? run.fcfsMetrics?.weightedScore ?? 0

  const data = [
    { metric: 'Total Allocated', Priority: pAlloc, FCFS: fAlloc },
    { metric: 'Critical Fulfilled', Priority: pCrit, FCFS: fCrit },
    { metric: 'High Urgency', Priority: pHigh, FCFS: fHigh },
    { metric: 'Deadline Feasible', Priority: pFeas, FCFS: fFeas }
  ]

  const critDelta = pCrit - fCrit
  const scoreDelta = pScore - fScore

  return (
    <div className="comparison-wrap">
      <div className="metric-grid four">
        <div className="metric">
          <small>Critical Units Fulfilled</small>
          <b>{formatNum(pCrit)} <span className="muted-inline">vs {formatNum(fCrit)} FCFS</span></b>
          <em className={critDelta >= 0 ? 'pos' : 'neg'}>
            {critDelta >= 0 ? `+${formatNum(critDelta)}` : formatNum(critDelta)} critical delta
          </em>
        </div>
        <div className="metric">
          <small>Weighted Urgency Score</small>
          <b>{formatNum(Math.round(pScore))}</b>
          <em className={scoreDelta >= 0 ? 'pos' : 'neg'}>
            {scoreDelta >= 0 ? `+${formatNum(Math.round(scoreDelta))}` : formatNum(Math.round(scoreDelta))} vs FCFS ({formatNum(Math.round(fScore))})
          </em>
        </div>
        <div className="metric">
          <small>Unmet Demand</small>
          <b>{formatNum(run.priorityUnmet ?? run.totalUnmet ?? 0)}</b>
          <em className="neutral">out of {formatNum(run.totalShortage ?? 0)} needed</em>
        </div>
        <div className="metric">
          <small>Infeasible Routes Skipped</small>
          <b>{formatNum(run.infeasibleCount ?? 0)}</b>
          <em className="neutral">distance / ETA constraints</em>
        </div>
      </div>

      <div className="chart-box">
        <ResponsiveContainer width="100%" height={240}>
          <BarChart data={data} margin={{ top: 10, right: 16, left: 0, bottom: 5 }}>
            <CartesianGrid stroke="#1e2e43" strokeDasharray="3 3" vertical={false} />
            <XAxis dataKey="metric" stroke="#8094ae" tick={{ fill: '#9fb1c8', fontSize: 11 }} />
            <YAxis stroke="#8094ae" tick={{ fill: '#9fb1c8', fontSize: 11 }} />
            <Tooltip
              contentStyle={{
                background: '#0d1728',
                border: '1px solid #2b405b',
                borderRadius: 8,
                color: '#e7edf7',
                fontSize: 12
              }}
            />
            <Legend wrapperStyle={{ fontSize: 12 }} />
            <Bar dataKey="Priority" name="Priority-Aware" fill="#35c49d" radius={[6, 6, 0, 0]} />
            <Bar dataKey="FCFS" name="FCFS Baseline" fill="#526a8a" radius={[6, 6, 0, 0]} />
          </BarChart>
        </ResponsiveContainer>
      </div>
    </div>
  )
}
