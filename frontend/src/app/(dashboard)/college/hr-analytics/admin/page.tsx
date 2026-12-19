'use client';

import React, { useCallback, useEffect, useState } from 'react';
import Link from 'next/link';

interface PolicyData {
  kAnonymityMinCohort?: number;
  staleDataThresholdHours?: number;
  exportRetentionTtlDays?: number;
  a4ExportRetentionTtlDays?: number;
  a4DualApprovalRowThreshold?: number | null;
  exportRowCap?: number;
  pendingGovernanceChange?: Record<string, unknown> | null;
}

interface KpiDef {
  id: string;
  kpiCode: string;
  formulaVersion: number;
  name: string;
  domainSource: string;
  sensitivityTier: string;
  formulaExpression: string;
  periodCalendar: string;
}

interface PurposeItem {
  id: string;
  code: string;
  label: string;
  category: string;
  requiresDualApproval: boolean;
}

interface SyncRun {
  syncRunId: string;
  runType: string;
  asOfDate: string;
  status: string;
  reconciliationVariance: number | null;
  completedAt: string | null;
}

export default function HrAnalyticsAdminPage() {
  const [activeTab, setActiveTab] = useState<'policies' | 'kpis' | 'purposes' | 'sync'>('policies');
  const [policy, setPolicy] = useState<PolicyData | null>(null);
  const [kpis, setKpis] = useState<KpiDef[]>([]);
  const [purposes, setPurposes] = useState<PurposeItem[]>([]);
  const [syncRuns, setSyncRuns] = useState<SyncRun[]>([]);

  // Policy editor inputs
  const [editK, setEditK] = useState('5');
  const [editTtl, setEditTtl] = useState('7');
  const [editA4Ttl, setEditA4Ttl] = useState('1');
  const [editReason, setEditReason] = useState('');

  // Backfill inputs
  const [fromPeriod, setFromPeriod] = useState('AY-2025-26');
  const [toPeriod, setToPeriod] = useState('AY-2026-27');

  // Purpose code inputs
  const [newPurposeCode, setNewPurposeCode] = useState('');
  const [newPurposeLabel, setNewPurposeLabel] = useState('');

  const [busy, setBusy] = useState(false);
  const [msg, setMsg] = useState<string | null>(null);
  const [err, setErr] = useState<string | null>(null);

  const loadAll = useCallback(async () => {
    try {
      const [polRes, kpiRes, purRes, syncRes] = await Promise.all([
        fetch('/api/college/hr-analytics/policies', { cache: 'no-store' }),
        fetch('/api/college/hr-analytics/kpis', { cache: 'no-store' }),
        fetch('/api/college/hr-analytics/purpose-codes', { cache: 'no-store' }),
        fetch('/api/college/hr-analytics/sync/runs', { cache: 'no-store' }),
      ]);
      if (polRes.ok) {
        const p: PolicyData = await polRes.json();
        setPolicy(p);
        if (p.kAnonymityMinCohort != null) setEditK(String(p.kAnonymityMinCohort));
        if (p.exportRetentionTtlDays != null) setEditTtl(String(p.exportRetentionTtlDays));
        if (p.a4ExportRetentionTtlDays != null) setEditA4Ttl(String(p.a4ExportRetentionTtlDays));
      } else if (polRes.status === 401 || polRes.status === 403) {
        setErr('Governance Console requires HR Manager (R17) or Principal (R05) authorization.');
      }
      if (kpiRes.ok) {
        const k = await kpiRes.json();
        setKpis(Array.isArray(k.items) ? k.items : []);
      }
      if (purRes.ok) {
        const pu = await purRes.json();
        setPurposes(Array.isArray(pu.items) ? pu.items : []);
      }
      if (syncRes.ok) {
        const s = await syncRes.json();
        setSyncRuns(Array.isArray(s.items) ? s.items : []);
      }
    } catch {
      setErr('Unable to reach HRM-08 governance gateway.');
    }
  }, []);

  useEffect(() => {
    loadAll();
  }, [loadAll]);

  async function handleSavePolicy(e: React.FormEvent) {
    e.preventDefault();
    setBusy(true);
    setErr(null);
    setMsg(null);
    try {
      const res = await fetch('/api/college/hr-analytics/policies', {
        method: 'PUT',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({
          kAnonymityMinCohort: Number(editK),
          exportRetentionTtlDays: Number(editTtl),
          a4ExportRetentionTtlDays: Number(editA4Ttl),
          reason: editReason || 'Governance policy update',
        }),
      });
      const json = await res.json();
      if (!res.ok) {
        setErr(`${json.code || res.status}: ${json.detail || 'Policy update failed.'}`);
      } else {
        setMsg(`Policy update status: ${json.status}.`);
        setEditReason('');
        await loadAll();
      }
    } catch {
      setErr('Network error updating policy.');
    } finally {
      setBusy(false);
    }
  }

  async function decidePendingPolicy(approve: boolean) {
    setBusy(true);
    setErr(null);
    setMsg(null);
    try {
      const res = await fetch('/api/college/hr-analytics/policies/approve-pending', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ approve }),
      });
      const json = await res.json();
      if (!res.ok) {
        setErr(`${json.code || res.status}: ${json.detail || 'Decision failed.'}`);
      } else {
        setMsg(`Pending governance change ${json.status}.`);
        await loadAll();
      }
    } catch {
      setErr('Network error resolving pending policy change.');
    } finally {
      setBusy(false);
    }
  }

  async function handleCreatePurpose(e: React.FormEvent) {
    e.preventDefault();
    setBusy(true);
    setErr(null);
    setMsg(null);
    try {
      const res = await fetch('/api/college/hr-analytics/purpose-codes', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({
          code: newPurposeCode,
          label: newPurposeLabel,
          category: 'STATUTORY_FILING',
          requiresDualApproval: true,
        }),
      });
      const json = await res.json();
      if (!res.ok) {
        setErr(`${json.code || res.status}: ${json.detail || 'Purpose code save failed.'}`);
      } else {
        setMsg(`Managed purpose code ${json.code} saved.`);
        setNewPurposeCode('');
        setNewPurposeLabel('');
        await loadAll();
      }
    } catch {
      setErr('Network error saving purpose code.');
    } finally {
      setBusy(false);
    }
  }

  async function triggerManualSync() {
    setBusy(true);
    setErr(null);
    setMsg(null);
    try {
      const res = await fetch('/api/college/hr-analytics/sync/refresh', {
        method: 'POST',
        headers: {
          'Content-Type': 'application/json',
          'Idempotency-Key': `ui-sync-${new Date().toISOString().slice(0, 16)}`,
        },
        body: JSON.stringify({ runType: 'MANUAL' }),
      });
      const json = await res.json();
      if (!res.ok) {
        setErr(`${json.code || res.status}: ${json.detail || 'Sync refresh failed.'}`);
      } else {
        setMsg(`Sync ${json.status} — HRM-01 variance: ${json.reconciliationVariance ?? 0}.`);
        await loadAll();
      }
    } catch {
      setErr('Network error triggering manual refresh.');
    } finally {
      setBusy(false);
    }
  }

  async function triggerBackfill(e: React.FormEvent) {
    e.preventDefault();
    setBusy(true);
    setErr(null);
    setMsg(null);
    try {
      const qs = new URLSearchParams({ fromPeriod, toPeriod }).toString();
      const res = await fetch(`/api/college/hr-analytics/sync/backfill?${qs}`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ fromPeriod, toPeriod, records: [] }),
      });
      const json = await res.json();
      if (!res.ok) {
        setErr(`${json.code || res.status}: ${json.detail || 'Backfill failed.'}`);
      } else {
        setMsg(`Historical backfill ${fromPeriod}..${toPeriod} completed (${json.recordsProcessed ?? 0} rows).`);
        await loadAll();
      }
    } catch {
      setErr('Network error triggering historical backfill.');
    } finally {
      setBusy(false);
    }
  }

  return (
    <div className="min-h-screen bg-slate-50 p-6" data-testid="hrm08-admin-page">
      <div className="mx-auto max-w-7xl space-y-6">
        {/* Hero Card */}
        <div className="rounded-xl border border-slate-200 bg-white p-6 shadow-sm">
          <div className="flex flex-col gap-4 md:flex-row md:items-start md:justify-between">
            <div>
              <p className="text-xs font-semibold uppercase tracking-wider text-indigo-600">
                HRM-08 · Analytics Governance &amp; Sync Console (US-035)
              </p>
              <h1 className="mt-1 text-2xl font-bold text-slate-900">
                Analytics Governance &amp; Admin (/college/hr-analytics/admin)
              </h1>
              <p className="mt-1 text-sm text-slate-600">
                Restricted to HR Manager (R17) and Principal (R05): privacy &amp; TTL policies with directional SoD dual-approval, versioned KPI catalogue, purpose codes, and HRM-01 reconciliation.
              </p>
            </div>
            <nav className="flex flex-wrap items-center gap-2">
              <span className="rounded-full bg-indigo-50 px-3 py-1 text-xs font-semibold text-indigo-700 ring-1 ring-indigo-200">
                R17 / R05 Only
              </span>
              <Link href="/college/hr-analytics/overview" className="rounded-lg border border-slate-200 bg-white px-3.5 py-2 text-xs font-semibold text-slate-700 hover:bg-slate-50">
                Overview
              </Link>
              <Link href="/college/hr-analytics/reports" className="rounded-lg border border-slate-200 bg-white px-3.5 py-2 text-xs font-semibold text-slate-700 hover:bg-slate-50">
                Statutory &amp; Exports
              </Link>
              <Link href="/college/hr-analytics/admin" className="rounded-lg bg-indigo-600 px-3.5 py-2 text-xs font-semibold text-white">
                Governance &amp; Admin
              </Link>
            </nav>
          </div>
        </div>

        {/* 4-Column Governance KPI Strip */}
        <section className="grid grid-cols-2 gap-4 sm:grid-cols-4" data-testid="hrm08-policy-summary">
          <div className="rounded-xl border border-slate-200 bg-white p-4 shadow-sm">
            <div className="text-xs font-medium text-slate-500">k-Anonymity Floor</div>
            <div className="mt-1 tabular-nums text-2xl font-bold text-slate-900">
              {policy?.kAnonymityMinCohort != null ? `k ≥ ${policy.kAnonymityMinCohort}` : '—'}
            </div>
          </div>
          <div className="rounded-xl border border-slate-200 bg-white p-4 shadow-sm">
            <div className="text-xs font-medium text-slate-500">Export TTL (General / A4)</div>
            <div className="mt-1 tabular-nums text-2xl font-bold text-indigo-600">
              {policy?.exportRetentionTtlDays != null
                ? `${policy.exportRetentionTtlDays}d / ${policy.a4ExportRetentionTtlDays ?? '—'}d`
                : '—'}
            </div>
          </div>
          <div className="rounded-xl border border-slate-200 bg-white p-4 shadow-sm">
            <div className="text-xs font-medium text-slate-500">Stale Threshold</div>
            <div className="mt-1 tabular-nums text-2xl font-bold text-amber-600">
              {policy?.staleDataThresholdHours != null ? `${policy.staleDataThresholdHours}h` : '—'}
            </div>
          </div>
          <div className="rounded-xl border border-slate-200 bg-white p-4 shadow-sm">
            <div className="text-xs font-medium text-slate-500">Active KPI Versions</div>
            <div className="mt-1 tabular-nums text-2xl font-bold text-emerald-600">{kpis.length}</div>
          </div>
        </section>

        {err && (
          <div className="rounded-xl border border-rose-200 bg-rose-50 px-4 py-3 text-sm text-rose-800" data-testid="hrm08-admin-error">
            {err}
          </div>
        )}
        {msg && (
          <div className="rounded-xl border border-emerald-200 bg-emerald-50 px-4 py-3 text-sm text-emerald-800" data-testid="hrm08-admin-status">
            {msg}
          </div>
        )}

        {policy?.pendingGovernanceChange && (
          <section className="rounded-xl border border-amber-300 bg-amber-50 p-5 shadow-sm" data-testid="hrm08-pending-policy-queue">
            <h2 className="text-sm font-bold text-amber-900">Pending Dual-Approval Policy Relaxation</h2>
            <p className="mt-1 text-xs text-amber-800">
              Lowering k or shortening retention TTL requires an institution-scoped second approver (approver != requester; single-college R05 rejected per HRM08-OD-14).
            </p>
            <div className="mt-3 flex gap-2">
              <button
                type="button"
                disabled={busy}
                onClick={() => decidePendingPolicy(true)}
                className="rounded-lg bg-emerald-600 px-3.5 py-1.5 text-xs font-semibold text-white hover:bg-emerald-700"
              >
                Approve Change
              </button>
              <button
                type="button"
                disabled={busy}
                onClick={() => decidePendingPolicy(false)}
                className="rounded-lg bg-rose-600 px-3.5 py-1.5 text-xs font-semibold text-white hover:bg-rose-700"
              >
                Reject Change
              </button>
            </div>
          </section>
        )}

        {/* 4-Tab Pill Bar */}
        <div className="flex flex-wrap gap-2">
          {([
            ['policies', 'Privacy & TTL Policies'],
            ['kpis', 'KPI Formula Catalogue'],
            ['purposes', 'Purpose Codes'],
            ['sync', 'Sync & Backfill Runs'],
          ] as const).map(([key, label]) => (
            <button
              key={key}
              type="button"
              onClick={() => setActiveTab(key)}
              data-testid={`hrm08-admin-tab-${key}`}
              className={`rounded-lg px-4 py-2 text-xs font-semibold transition-colors ${
                activeTab === key
                  ? 'bg-indigo-600 text-white shadow-sm'
                  : 'border border-slate-200 bg-white text-slate-700 hover:bg-slate-50'
              }`}
            >
              {label}
            </button>
          ))}
        </div>

        {/* Tab 1: Privacy & TTL Policy Editor */}
        {activeTab === 'policies' && (
          <form onSubmit={handleSavePolicy} className="rounded-xl border border-slate-200 bg-white p-6 shadow-sm" data-testid="hrm08-policy-editor">
            <h2 className="text-base font-semibold text-slate-900">Tenant Privacy &amp; Retention Policy Editor</h2>
            <p className="mt-0.5 text-xs text-slate-500">
              Hard floor k &ge; 5. Tightening applies immediately; lowering k or shortening general/A4 TTL queues dual approval. A4 row threshold fails closed when NULL.
            </p>
            <div className="mt-4 grid grid-cols-1 gap-4 md:grid-cols-5">
              <div>
                <label className="block text-xs font-semibold text-slate-700">Min Cohort (k &ge; 5)</label>
                <input
                  type="number"
                  min={5}
                  value={editK}
                  onChange={(e) => setEditK(e.target.value)}
                  className="mt-1 w-full rounded-lg border border-slate-200 px-3 py-2 text-sm"
                />
              </div>
              <div>
                <label className="block text-xs font-semibold text-slate-700">General TTL (Days)</label>
                <input
                  type="number"
                  min={1}
                  value={editTtl}
                  onChange={(e) => setEditTtl(e.target.value)}
                  className="mt-1 w-full rounded-lg border border-slate-200 px-3 py-2 text-sm"
                />
              </div>
              <div>
                <label className="block text-xs font-semibold text-slate-700">Shorter A4 TTL (Days)</label>
                <input
                  type="number"
                  min={1}
                  value={editA4Ttl}
                  onChange={(e) => setEditA4Ttl(e.target.value)}
                  className="mt-1 w-full rounded-lg border border-slate-200 px-3 py-2 text-sm"
                />
              </div>
              <div>
                <label className="block text-xs font-semibold text-slate-700">Audit Justification</label>
                <input
                  type="text"
                  placeholder="Reason for change"
                  value={editReason}
                  onChange={(e) => setEditReason(e.target.value)}
                  className="mt-1 w-full rounded-lg border border-slate-200 px-3 py-2 text-sm"
                />
              </div>
              <div className="flex items-end">
                <button
                  type="submit"
                  disabled={busy}
                  data-testid="hrm08-save-policy-btn"
                  className="w-full rounded-lg bg-indigo-600 px-4 py-2 text-sm font-semibold text-white hover:bg-indigo-700 disabled:opacity-50"
                >
                  Save Policy
                </button>
              </div>
            </div>
          </form>
        )}

        {/* Tab 2: KPI Formula Catalogue */}
        {activeTab === 'kpis' && (
          <section className="rounded-xl border border-slate-200 bg-white p-6 shadow-sm" data-testid="hrm08-kpi-catalogue">
            <h2 className="text-base font-semibold text-slate-900">Versioned KPI Formula Catalogue (Appendix A)</h2>
            <div className="mt-4 overflow-x-auto">
              <table className="min-w-full divide-y divide-slate-200 text-sm">
                <thead className="bg-slate-50">
                  <tr className="text-left text-xs font-semibold uppercase tracking-wider text-slate-500">
                    <th className="px-3 py-2.5">KPI Code</th>
                    <th className="px-3 py-2.5">Version</th>
                    <th className="px-3 py-2.5">Source</th>
                    <th className="px-3 py-2.5">Tier</th>
                    <th className="px-3 py-2.5">Calendar</th>
                    <th className="px-3 py-2.5">Formula Expression</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-100">
                  {kpis.length === 0 ? (
                    <tr>
                      <td colSpan={6} className="px-3 py-6 text-center text-slate-500">
                        No KPI definitions loaded.
                      </td>
                    </tr>
                  ) : (
                    kpis.map((k) => (
                      <tr key={k.id} className="hover:bg-slate-50/70">
                        <td className="px-3 py-3 font-semibold text-slate-900">{k.kpiCode}</td>
                        <td className="px-3 py-3 tabular-nums text-slate-700">v{k.formulaVersion}</td>
                        <td className="px-3 py-3 text-slate-700">{k.domainSource}</td>
                        <td className="px-3 py-3">
                          <span className="rounded bg-indigo-50 px-2 py-0.5 text-xs font-semibold text-indigo-700">
                            {k.sensitivityTier}
                          </span>
                        </td>
                        <td className="px-3 py-3 text-slate-600">{k.periodCalendar}</td>
                        <td className="px-3 py-3 font-mono text-xs text-slate-600">{k.formulaExpression}</td>
                      </tr>
                    ))
                  )}
                </tbody>
              </table>
            </div>
          </section>
        )}

        {/* Tab 3: Managed Purpose Codes */}
        {activeTab === 'purposes' && (
          <section className="space-y-5" data-testid="hrm08-purpose-catalogue">
            <form onSubmit={handleCreatePurpose} className="rounded-xl border border-slate-200 bg-white p-6 shadow-sm">
              <h2 className="text-base font-semibold text-slate-900">Add Managed Purpose Code (US-048)</h2>
              <div className="mt-4 grid grid-cols-1 gap-4 md:grid-cols-3">
                <input
                  type="text"
                  required
                  placeholder="CODE (e.g. STATUTORY_UGC)"
                  value={newPurposeCode}
                  onChange={(e) => setNewPurposeCode(e.target.value)}
                  className="rounded-lg border border-slate-200 px-3 py-2 text-sm"
                />
                <input
                  type="text"
                  required
                  placeholder="Plain-language label"
                  value={newPurposeLabel}
                  onChange={(e) => setNewPurposeLabel(e.target.value)}
                  className="rounded-lg border border-slate-200 px-3 py-2 text-sm"
                />
                <button
                  type="submit"
                  disabled={busy}
                  className="rounded-lg bg-indigo-600 px-4 py-2 text-sm font-semibold text-white hover:bg-indigo-700 disabled:opacity-50"
                >
                  Save Purpose Code
                </button>
              </div>
            </form>

            <div className="rounded-xl border border-slate-200 bg-white p-6 shadow-sm">
              <div className="overflow-x-auto">
                <table className="min-w-full divide-y divide-slate-200 text-sm">
                  <thead className="bg-slate-50">
                    <tr className="text-left text-xs font-semibold uppercase tracking-wider text-slate-500">
                      <th className="px-3 py-2.5">Code</th>
                      <th className="px-3 py-2.5">Label</th>
                      <th className="px-3 py-2.5">Category</th>
                      <th className="px-3 py-2.5">Dual Approval</th>
                    </tr>
                  </thead>
                  <tbody className="divide-y divide-slate-100">
                    {purposes.length === 0 ? (
                      <tr>
                        <td colSpan={4} className="px-3 py-6 text-center text-slate-500">
                          No purpose codes loaded.
                        </td>
                      </tr>
                    ) : (
                      purposes.map((p) => (
                        <tr key={p.id}>
                          <td className="px-3 py-3 font-mono text-xs font-semibold text-slate-900">{p.code}</td>
                          <td className="px-3 py-3 text-slate-700">{p.label}</td>
                          <td className="px-3 py-3 text-xs text-slate-600">{p.category}</td>
                          <td className="px-3 py-3">
                            <span className="rounded-full bg-emerald-50 px-2.5 py-0.5 text-xs font-semibold text-emerald-700">
                              {p.requiresDualApproval ? 'Required' : 'Optional'}
                            </span>
                          </td>
                        </tr>
                      ))
                    )}
                  </tbody>
                </table>
              </div>
            </div>
          </section>
        )}

        {/* Tab 4: Sync & Backfill Runs */}
        {activeTab === 'sync' && (
          <section className="space-y-5" data-testid="hrm08-sync-panel">
            <div className="flex flex-col gap-4 rounded-xl border border-slate-200 bg-white p-6 shadow-sm md:flex-row md:items-end md:justify-between">
              <form onSubmit={triggerBackfill} className="flex flex-wrap items-end gap-3">
                <div>
                  <label className="block text-xs font-semibold text-slate-700">From Period</label>
                  <input
                    type="text"
                    value={fromPeriod}
                    onChange={(e) => setFromPeriod(e.target.value)}
                    className="mt-1 rounded-lg border border-slate-200 px-3 py-1.5 text-sm"
                  />
                </div>
                <div>
                  <label className="block text-xs font-semibold text-slate-700">To Period</label>
                  <input
                    type="text"
                    value={toPeriod}
                    onChange={(e) => setToPeriod(e.target.value)}
                    className="mt-1 rounded-lg border border-slate-200 px-3 py-1.5 text-sm"
                  />
                </div>
                <button
                  type="submit"
                  disabled={busy}
                  data-testid="hrm08-trigger-backfill-btn"
                  className="rounded-lg border border-slate-200 bg-white px-4 py-2 text-xs font-semibold text-slate-700 hover:bg-slate-50"
                >
                  Run Historical Backfill
                </button>
              </form>
              <button
                type="button"
                disabled={busy}
                onClick={triggerManualSync}
                data-testid="hrm08-trigger-sync-btn"
                className="rounded-lg bg-indigo-600 px-4 py-2 text-xs font-semibold text-white hover:bg-indigo-700 disabled:opacity-50"
              >
                Trigger Manual Refresh
              </button>
            </div>

            <div className="rounded-xl border border-slate-200 bg-white p-6 shadow-sm">
              <h3 className="text-sm font-semibold text-slate-900">Upstream Sync &amp; HRM-01 Reconciliation History</h3>
              <div className="mt-3 overflow-x-auto">
                <table className="min-w-full divide-y divide-slate-200 text-sm">
                  <thead className="bg-slate-50">
                    <tr className="text-left text-xs font-semibold uppercase tracking-wider text-slate-500">
                      <th className="px-3 py-2.5">Run Type</th>
                      <th className="px-3 py-2.5">As Of</th>
                      <th className="px-3 py-2.5">Status</th>
                      <th className="px-3 py-2.5">HRM-01 Variance</th>
                      <th className="px-3 py-2.5">Completed At</th>
                    </tr>
                  </thead>
                  <tbody className="divide-y divide-slate-100">
                    {syncRuns.length === 0 ? (
                      <tr>
                        <td colSpan={5} className="px-3 py-6 text-center text-slate-500">
                          No sync runs recorded yet.
                        </td>
                      </tr>
                    ) : (
                      syncRuns.slice(0, 10).map((r) => (
                        <tr key={r.syncRunId}>
                          <td className="px-3 py-3 font-medium text-slate-900">{r.runType}</td>
                          <td className="px-3 py-3 tabular-nums text-slate-600">{r.asOfDate}</td>
                          <td className="px-3 py-3">
                            <span
                              className={`inline-flex rounded-full px-2.5 py-0.5 text-xs font-semibold ring-1 ${
                                r.status === 'COMPLETED'
                                  ? 'bg-emerald-50 text-emerald-700 ring-emerald-200'
                                  : 'bg-amber-50 text-amber-800 ring-amber-200'
                              }`}
                            >
                              {r.status}
                            </span>
                          </td>
                          <td className="px-3 py-3 tabular-nums font-semibold text-slate-900">{r.reconciliationVariance ?? 0}</td>
                          <td className="px-3 py-3 text-xs text-slate-500">{r.completedAt || 'Running'}</td>
                        </tr>
                      ))
                    )}
                  </tbody>
                </table>
              </div>
            </div>
          </section>
        )}
      </div>
    </div>
  );
}
