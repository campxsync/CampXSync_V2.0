'use client';

import React, { useEffect, useMemo, useState } from 'react';
import {
  AlertTriangle,
  CheckCircle2,
  Copy,
  Lock,
  Plus,
  RefreshCw,
  RotateCcw,
  ShieldCheck,
} from 'lucide-react';
import {
  Hrm05Banner,
  Hrm05DeskShell,
  Hrm05EmptyState,
  Hrm05ErrorState,
  Hrm05LoadingState,
  Hrm05PermissionDeniedState,
  KpiCard,
  StatusChip,
} from '@/components/hrm05/hrm05-ui';

interface BatchRow {
  id: string;
  campusId: string;
  payPeriod: string;
  batchType: string;
  sequenceNo: number;
  status: string;
  employeeCount: number;
  canonicalSha256?: string | null;
  sealedAt?: string | null;
  isVoided?: boolean;
  voidedAt?: string | null;
  latestAckStatus?: string | null;
  latestAckRef?: string | null;
  latestDiscrepancyJson?: string | null;
  acknowledgedAt?: string | null;
}

interface ReadinessInfo {
  batchId: string;
  payPeriod: string;
  batchType: string;
  status: string;
  pendingFixationCount: number;
  unfinalizedUpstreamCount: number;
  approvedFixationCount: number;
  approvedExclusionCount: number;
  readyToSeal: boolean;
  blockers: string[];
}

interface ExclusionRow {
  id: string;
  campusId: string;
  payPeriod: string;
  employeeId: string;
  reason: string;
  status: string;
  approvedAt?: string | null;
  rolledToBatchId?: string | null;
}

export default function PayrollBatchesPage() {
  const [mounted, setMounted] = useState(false);
  const [loading, setLoading] = useState(true);
  const [httpError, setHttpError] = useState<{ status: number; message: string } | null>(null);
  const [batches, setBatches] = useState<BatchRow[]>([]);
  const [exclusions, setExclusions] = useState<ExclusionRow[]>([]);
  const [readiness, setReadiness] = useState<ReadinessInfo | null>(null);
  const [loadingReadinessId, setLoadingReadinessId] = useState<string | null>(null);
  const [busyId, setBusyId] = useState<string | null>(null);

  // Create batch form
  const [campusId, setCampusId] = useState('');
  const [payPeriod, setPayPeriod] = useState('2026-12');
  const [batchType, setBatchType] = useState('REGULAR');
  const [creatingBatch, setCreatingBatch] = useState(false);

  // Exclusion request form
  const [showExclForm, setShowExclForm] = useState(false);
  const [exclCampusId, setExclCampusId] = useState('');
  const [exclPayPeriod, setExclPayPeriod] = useState('2026-12');
  const [exclEmployeeId, setExclEmployeeId] = useState('');
  const [exclReason, setExclReason] = useState('');

  // Reopen / Void form
  const [reopenTargetId, setReopenTargetId] = useState<string | null>(null);
  const [reopenReason, setReopenReason] = useState('');

  const [error, setError] = useState<string | null>(null);
  const [msg, setMsg] = useState<string | null>(null);

  const loadAll = async () => {
    setLoading(true);
    setHttpError(null);
    setError(null);
    try {
      const [bRes, exRes] = await Promise.all([
        fetch('/api/college/payroll-fixation/batches', { cache: 'no-store' }),
        fetch('/api/college/payroll-fixation/batches/exclusions', { cache: 'no-store' }),
      ]);
      if (bRes.status === 401 || bRes.status === 403) {
        const body = await bRes.json().catch(() => ({}));
        setHttpError({ status: 403, message: body.detail || 'Access denied for Batch Console.' });
        return;
      }
      if (!bRes.ok) {
        const body = await bRes.json().catch(() => ({}));
        setHttpError({ status: bRes.status, message: body.detail || `Unable to load batches (HTTP ${bRes.status})` });
        return;
      }
      const bJson = await bRes.json().catch(() => ({}));
      setBatches(bJson.items || []);
      if (exRes.ok) {
        const exJson = await exRes.json().catch(() => ({}));
        setExclusions(exJson.items || []);
      }
    } catch {
      setHttpError({ status: 503, message: 'Unable to reach HRM-05 batches endpoint via API Gateway.' });
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    setMounted(true);
    loadAll();
  }, []);

  const handleCreateBatch = async (e: React.FormEvent) => {
    e.preventDefault();
    setError(null);
    setMsg(null);
    setCreatingBatch(true);
    try {
      const res = await fetch('/api/college/payroll-fixation/batches', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ campusId: campusId.trim(), payPeriod: payPeriod.trim(), batchType }),
      });
      const data = await res.json().catch(() => ({}));
      if (!res.ok) {
        setError(data.detail || `Create batch failed (HTTP ${res.status})`);
        return;
      }
      setMsg(`Created ${data.batchType} batch #${data.sequenceNo} for ${data.payPeriod}.`);
      await loadAll();
      if (data.id) {
        await checkReadiness(data.id);
      }
    } finally {
      setCreatingBatch(false);
    }
  };

  const checkReadiness = async (batchId: string, preserveError = false) => {
    setLoadingReadinessId(batchId);
    if (!preserveError) setError(null);
    try {
      const res = await fetch(`/api/college/payroll-fixation/batches/${batchId}/readiness`, { cache: 'no-store' });
      const data = await res.json().catch(() => ({}));
      if (!res.ok) {
        setError(data.detail || `Readiness check failed (HTTP ${res.status})`);
        return;
      }
      setReadiness(data);
    } finally {
      setLoadingReadinessId(null);
    }
  };

  const handleSeal = async (batchId: string) => {
    setError(null);
    setMsg(null);
    setBusyId(batchId);
    try {
      const res = await fetch(`/api/college/payroll-fixation/batches/${batchId}/seal`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json', 'Idempotency-Key': `seal-${batchId}-${Date.now()}` },
        body: '{}',
      });
      const data = await res.json().catch(() => ({}));
      if (!res.ok) {
        setError(data.detail || `Seal failed (HTTP ${res.status})`);
        await checkReadiness(batchId, true);
        return;
      }
      setMsg(`Batch sealed (${data.employeeCount} employees; SHA-256 ${String(data.canonicalSha256 || '').slice(0, 12)}…).`);
      setReadiness(null);
      await loadAll();
    } finally {
      setBusyId(null);
    }
  };

  const handleReopenVoid = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!reopenTargetId) return;
    setError(null);
    setMsg(null);
    setBusyId(reopenTargetId);
    try {
      const res = await fetch(`/api/college/payroll-fixation/batches/${reopenTargetId}/reopen`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ reason: reopenReason.trim() }),
      });
      const data = await res.json().catch(() => ({}));
      if (!res.ok) {
        setError(data.detail || `Reopen/void failed (HTTP ${res.status})`);
        return;
      }
      setMsg(`Batch ${reopenTargetId.slice(0, 8)} reopened and marked VOIDED (excluded from FIN-06).`);
      setReopenTargetId(null);
      setReopenReason('');
      await loadAll();
    } finally {
      setBusyId(null);
    }
  };

  const handleCreateExclusion = async (e: React.FormEvent) => {
    e.preventDefault();
    setError(null);
    setMsg(null);
    const res = await fetch('/api/college/payroll-fixation/batches/exclusions', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({
        campusId: exclCampusId.trim(),
        payPeriod: exclPayPeriod.trim(),
        employeeId: exclEmployeeId.trim(),
        reason: exclReason.trim(),
      }),
    });
    const data = await res.json().catch(() => ({}));
    if (!res.ok) {
      setError(data.detail || `Exclusion request failed (HTTP ${res.status})`);
      return;
    }
    setMsg(`Requested seal exclusion ${data.id.slice(0, 8)} (awaiting Principal R05 approval).`);
    setExclEmployeeId('');
    setExclReason('');
    setShowExclForm(false);
    await loadAll();
  };

  const handleApproveExclusion = async (exclusionId: string) => {
    setError(null);
    setMsg(null);
    setBusyId(exclusionId);
    try {
      const res = await fetch(`/api/college/payroll-fixation/batches/exclusions/${exclusionId}/approve`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: '{}',
      });
      const data = await res.json().catch(() => ({}));
      if (!res.ok) {
        setError(data.detail || `Approve exclusion failed (HTTP ${res.status})`);
        return;
      }
      setMsg(`Exclusion ${exclusionId.slice(0, 8)} approved by Principal (will roll into next SUPPLEMENTARY batch).`);
      await loadAll();
    } finally {
      setBusyId(null);
    }
  };

  const copyChecksum = (sha: string) => {
    if (typeof navigator !== 'undefined' && navigator.clipboard) {
      navigator.clipboard.writeText(sha).catch(() => {});
      setMsg(`Copied SHA-256 ${sha.slice(0, 16)}… to clipboard.`);
    }
  };

  const counts = useMemo(
    () => ({
      sealed: batches.filter((b) => b.status === 'SEALED' && !b.isVoided).length,
      accepted: batches.filter((b) => b.latestAckStatus === 'ACCEPTED').length,
      discrepancyOrVoided: batches.filter((b) => b.latestAckStatus === 'DISCREPANCY_REJECTED' || b.isVoided).length,
    }),
    [batches]
  );

  if (!mounted) return null;

  return (
    <Hrm05DeskShell
      title="Monthly & Supplementary Batch Console"
      description="Run readiness checks, manage Principal-approved seal exclusions, seal append-only fixation_snapshots with canonical SHA-256, and track FIN-06 acknowledgement status (HRM05-OD-14)."
      testId="hrm05-batches-page"
      actions={
        <div className="flex items-center gap-2">
          <button
            type="button"
            onClick={() => setShowExclForm((v) => !v)}
            className="inline-flex items-center gap-1.5 rounded-lg border border-slate-200 bg-white px-3.5 py-2 text-xs font-medium text-slate-800 hover:bg-slate-50"
            data-testid="hrm05-toggle-exclusion-btn"
          >
            <Plus className="h-3.5 w-3.5" aria-hidden="true" />
            Request Exclusion
          </button>
          <button
            type="button"
            onClick={loadAll}
            className="inline-flex items-center gap-1.5 rounded-lg border border-slate-200 bg-white px-3.5 py-2 text-xs font-medium text-slate-800 hover:bg-slate-50"
          >
            <RefreshCw className="h-3.5 w-3.5" aria-hidden="true" />
            Refresh
          </button>
        </div>
      }
    >
      {loading ? (
        <Hrm05LoadingState label="Loading batch console..." />
      ) : httpError?.status === 403 ? (
        <Hrm05PermissionDeniedState detail={httpError.message} onRetry={loadAll} />
      ) : httpError ? (
        <Hrm05ErrorState message={httpError.message} onRetry={loadAll} />
      ) : (
        <>
          <div className="grid grid-cols-1 gap-4 sm:grid-cols-2 lg:grid-cols-4">
            <KpiCard label="Total Batches" value={batches.length} sublabel="REGULAR & SUPPLEMENTARY" accent="indigo" />
            <KpiCard label="Active Sealed" value={counts.sealed} sublabel="Immutable SHA-256 snapshots" accent="emerald" />
            <KpiCard label="FIN-06 Accepted" value={counts.accepted} sublabel="Acknowledged handoffs" accent="emerald" />
            <KpiCard label="Discrepancy / Voided" value={counts.discrepancyOrVoided} sublabel="Requires reopen or supplement" accent="rose" />
          </div>

          {error && <Hrm05Banner kind="error" message={error} testId="hrm05-error-banner" onDismiss={() => setError(null)} />}
          {msg && <Hrm05Banner kind="success" message={msg} testId="hrm05-batch-status-banner" onDismiss={() => setMsg(null)} />}

          {/* Create Batch Form */}
          <section className="rounded-lg border border-slate-200 bg-white p-5">
            <h2 className="mb-3 text-base font-semibold text-slate-900">Create Payroll Fixation Batch</h2>
            <form onSubmit={handleCreateBatch} className="grid grid-cols-1 gap-3 sm:grid-cols-2 lg:grid-cols-4">
              <div>
                <label htmlFor="hrm05-batch-campus" className="mb-1 block text-xs font-medium text-slate-700">Campus UUID</label>
                <input
                  id="hrm05-batch-campus"
                  value={campusId}
                  onChange={(e) => setCampusId(e.target.value)}
                  placeholder="Campus UUID"
                  required
                  className="h-10 w-full rounded-lg border border-slate-200 px-3 font-mono text-xs text-slate-900 focus:border-indigo-600 focus:outline-none"
                  data-testid="hrm05-batch-campus-input"
                />
              </div>
              <div>
                <label htmlFor="hrm05-batch-period" className="mb-1 block text-xs font-medium text-slate-700">Pay Period (YYYY-MM)</label>
                <input
                  id="hrm05-batch-period"
                  value={payPeriod}
                  onChange={(e) => setPayPeriod(e.target.value)}
                  placeholder="YYYY-MM"
                  required
                  className="h-10 w-full rounded-lg border border-slate-200 px-3 font-mono text-sm text-slate-900 focus:border-indigo-600 focus:outline-none"
                  data-testid="hrm05-batch-period-input"
                />
              </div>
              <div>
                <label htmlFor="hrm05-batch-type" className="mb-1 block text-xs font-medium text-slate-700">Batch Type</label>
                <select
                  id="hrm05-batch-type"
                  value={batchType}
                  onChange={(e) => setBatchType(e.target.value)}
                  className="h-10 w-full rounded-lg border border-slate-200 bg-white px-3 text-sm text-slate-900"
                  data-testid="hrm05-batch-type-select"
                >
                  <option value="REGULAR">REGULAR</option>
                  <option value="SUPPLEMENTARY">SUPPLEMENTARY</option>
                </select>
              </div>
              <div className="flex items-end">
                <button
                  type="submit"
                  disabled={creatingBatch}
                  className="h-10 w-full rounded-lg bg-[#4F46E5] px-4 text-sm font-medium text-white hover:bg-indigo-700 disabled:opacity-50"
                  data-testid="hrm05-create-batch-btn"
                >
                  {creatingBatch ? 'Creating...' : 'Create Batch'}
                </button>
              </div>
            </form>
          </section>

          {/* Readiness Check Panel */}
          {readiness && (
            <section
              className={`rounded-lg border p-5 ${
                readiness.readyToSeal ? 'border-emerald-200 bg-emerald-50/50' : 'border-amber-200 bg-amber-50/60'
              }`}
              data-testid="hrm05-readiness-panel"
            >
              <div className="flex flex-wrap items-center justify-between gap-2">
                <div className="flex items-center gap-2">
                  {readiness.readyToSeal ? (
                    <CheckCircle2 className="h-5 w-5 text-emerald-600" aria-hidden="true" />
                  ) : (
                    <AlertTriangle className="h-5 w-5 text-amber-600" aria-hidden="true" />
                  )}
                  <h2 className="text-sm font-semibold text-slate-900">
                    Pre-Seal Readiness Check — {readiness.payPeriod} ({readiness.batchType})
                  </h2>
                </div>
                <StatusChip status={readiness.readyToSeal ? 'APPROVED' : 'PENDING'} label={readiness.readyToSeal ? 'Ready to Seal' : 'Blocked'} />
              </div>

              <div className="mt-3 grid grid-cols-2 gap-3 sm:grid-cols-4">
                <div className="rounded border border-slate-200 bg-white p-3">
                  <div className="text-[11px] text-slate-500">Approved Fixations</div>
                  <div className="font-mono text-base font-semibold text-slate-900">{readiness.approvedFixationCount}</div>
                </div>
                <div className="rounded border border-slate-200 bg-white p-3">
                  <div className="text-[11px] text-slate-500">Pending Unapproved</div>
                  <div className={`font-mono text-base font-semibold ${readiness.pendingFixationCount > 0 ? 'text-rose-600' : 'text-emerald-700'}`}>
                    {readiness.pendingFixationCount}
                  </div>
                </div>
                <div className="rounded border border-slate-200 bg-white p-3">
                  <div className="text-[11px] text-slate-500">Unfinalized Upstream</div>
                  <div className={`font-mono text-base font-semibold ${readiness.unfinalizedUpstreamCount > 0 ? 'text-rose-600' : 'text-emerald-700'}`}>
                    {readiness.unfinalizedUpstreamCount}
                  </div>
                </div>
                <div className="rounded border border-slate-200 bg-white p-3">
                  <div className="text-[11px] text-slate-500">Approved Exclusions</div>
                  <div className="font-mono text-base font-semibold text-indigo-700">{readiness.approvedExclusionCount}</div>
                </div>
              </div>

              {readiness.blockers.length > 0 && (
                <ul className="mt-3 list-disc space-y-1 pl-5 text-xs text-amber-900" data-testid="hrm05-readiness-blockers">
                  {readiness.blockers.map((b, i) => (
                    <li key={i}>{b}</li>
                  ))}
                </ul>
              )}
            </section>
          )}

          {/* Reopen / Void Drawer */}
          {reopenTargetId && (
            <section className="rounded-lg border border-rose-200 bg-rose-50/60 p-5" data-testid="hrm05-reopen-panel">
              <div className="flex items-center justify-between">
                <h2 className="text-sm font-semibold text-rose-900">
                  Void &amp; Reopen Sealed Batch ({reopenTargetId.slice(0, 8)}…)
                </h2>
                <button type="button" onClick={() => setReopenTargetId(null)} className="text-xs text-rose-700 underline">
                  Cancel
                </button>
              </div>
              <form onSubmit={handleReopenVoid} className="mt-3 flex flex-col gap-3 sm:flex-row">
                <input
                  value={reopenReason}
                  onChange={(e) => setReopenReason(e.target.value)}
                  placeholder="Mandatory reason (permitted only pre-ack or after FIN-06 DISCREPANCY_REJECTED)..."
                  required
                  className="h-10 flex-1 rounded-lg border border-rose-300 bg-white px-3 text-sm"
                />
                <button
                  type="submit"
                  disabled={busyId === reopenTargetId}
                  className="h-10 rounded-lg bg-[#E11D48] px-4 text-xs font-medium text-white hover:bg-rose-700"
                >
                  Confirm Void &amp; Reopen
                </button>
              </form>
            </section>
          )}

          {/* Request Exclusion Form */}
          {showExclForm && (
            <section className="rounded-lg border border-indigo-200 bg-white p-5">
              <h2 className="mb-3 text-base font-semibold text-slate-900">Request Employee Seal Exclusion (Requires Principal R05 Approval)</h2>
              <form onSubmit={handleCreateExclusion} className="grid grid-cols-1 gap-3 sm:grid-cols-2 lg:grid-cols-5">
                <input value={exclCampusId} onChange={(e) => setExclCampusId(e.target.value)} placeholder="Campus UUID" required className="h-10 rounded-lg border border-slate-200 px-3 font-mono text-xs" />
                <input value={exclPayPeriod} onChange={(e) => setExclPayPeriod(e.target.value)} placeholder="YYYY-MM" required className="h-10 rounded-lg border border-slate-200 px-3 font-mono text-xs" />
                <input value={exclEmployeeId} onChange={(e) => setExclEmployeeId(e.target.value)} placeholder="Employee UUID" required className="h-10 rounded-lg border border-slate-200 px-3 font-mono text-xs" />
                <input value={exclReason} onChange={(e) => setExclReason(e.target.value)} placeholder="Exclusion justification" required className="h-10 rounded-lg border border-slate-200 px-3 text-xs" />
                <button type="submit" className="h-10 rounded-lg bg-[#4F46E5] px-4 text-xs font-medium text-white hover:bg-indigo-700">
                  Submit Exclusion
                </button>
              </form>
            </section>
          )}

          {/* Batches Table */}
          <section className="rounded-lg border border-slate-200 bg-white p-5">
            <h2 className="mb-4 text-base font-semibold text-slate-900">
              Fixation Batches &amp; FIN-06 Handoff Status <span className="font-mono text-xs font-normal text-slate-500">({batches.length})</span>
            </h2>
            {batches.length === 0 ? (
              <Hrm05EmptyState
                title="No batches created yet"
                description="Create a REGULAR monthly or SUPPLEMENTARY batch above to run readiness checks and seal fixation snapshots."
              />
            ) : (
              <div className="overflow-x-auto">
                <table className="w-full text-left text-sm">
                  <thead className="border-b border-slate-200 bg-slate-50 text-xs font-medium uppercase tracking-wider text-slate-500">
                    <tr>
                      <th className="px-3 py-2.5">Period / Type</th>
                      <th className="px-3 py-2.5">Seq</th>
                      <th className="px-3 py-2.5 text-right">Employees</th>
                      <th className="px-3 py-2.5">Batch Status</th>
                      <th className="px-3 py-2.5">FIN-06 Ack</th>
                      <th className="px-3 py-2.5">Canonical SHA-256</th>
                      <th className="px-3 py-2.5 text-right">Actions</th>
                    </tr>
                  </thead>
                  <tbody className="divide-y divide-slate-200">
                    {batches.map((b) => (
                      <tr key={b.id} className="hover:bg-slate-50/80">
                        <td className="px-3 py-3">
                          <div className="font-mono text-xs font-semibold text-slate-900">{b.payPeriod}</div>
                          <div className="mt-1"><StatusChip status={b.batchType} /></div>
                        </td>
                        <td className="px-3 py-3 font-mono text-xs text-slate-700">#{b.sequenceNo}</td>
                        <td className="px-3 py-3 text-right font-mono text-xs tabular-nums text-slate-900">{b.employeeCount}</td>
                        <td className="px-3 py-3">
                          <div className="flex flex-wrap items-center gap-1">
                            <StatusChip status={b.status} />
                            {b.isVoided && <StatusChip status="VOIDED" />}
                          </div>
                        </td>
                        <td className="px-3 py-3">
                          {b.latestAckStatus ? (
                            <div className="space-y-1">
                              <StatusChip status={b.latestAckStatus} />
                              {b.latestAckRef && (
                                <div className="font-mono text-[11px] text-slate-500">{b.latestAckRef}</div>
                              )}
                            </div>
                          ) : b.status === 'SEALED' && !b.isVoided ? (
                            <span className="text-xs text-slate-500">Awaiting FIN-06</span>
                          ) : (
                            <span className="text-xs text-slate-400">—</span>
                          )}
                        </td>
                        <td className="px-3 py-3">
                          {b.canonicalSha256 ? (
                            <button
                              type="button"
                              onClick={() => copyChecksum(b.canonicalSha256!)}
                              className="inline-flex items-center gap-1.5 rounded border border-slate-200 bg-slate-50 px-2 py-1 font-mono text-[11px] text-slate-700 hover:bg-slate-100"
                              title={b.canonicalSha256}
                            >
                              <span>{b.canonicalSha256.slice(0, 14)}…</span>
                              <Copy className="h-3 w-3 text-slate-400" aria-hidden="true" />
                            </button>
                          ) : (
                            <span className="font-mono text-xs text-slate-400">—</span>
                          )}
                        </td>
                        <td className="px-3 py-3">
                          <div className="flex flex-wrap items-center justify-end gap-1.5">
                            {b.status !== 'SEALED' ? (
                              <>
                                <button
                                  type="button"
                                  disabled={loadingReadinessId === b.id}
                                  onClick={() => checkReadiness(b.id)}
                                  className="rounded-md border border-slate-200 bg-white px-2.5 py-1.5 text-xs font-medium text-slate-700 hover:bg-slate-50"
                                  data-testid="hrm05-readiness-btn"
                                >
                                  Readiness
                                </button>
                                <button
                                  type="button"
                                  disabled={busyId === b.id}
                                  onClick={() => handleSeal(b.id)}
                                  className="inline-flex items-center gap-1 rounded-md bg-slate-900 px-2.5 py-1.5 text-xs font-medium text-white hover:bg-slate-800 disabled:opacity-50"
                                  data-testid="hrm05-seal-batch-btn"
                                >
                                  <Lock className="h-3 w-3" aria-hidden="true" />
                                  Seal Batch
                                </button>
                              </>
                            ) : !b.isVoided && b.latestAckStatus !== 'ACCEPTED' ? (
                              <button
                                type="button"
                                onClick={() => setReopenTargetId(b.id)}
                                className="inline-flex items-center gap-1 rounded-md border border-rose-200 bg-white px-2.5 py-1.5 text-xs font-medium text-rose-700 hover:bg-rose-50"
                                data-testid="hrm05-reopen-batch-btn"
                              >
                                <RotateCcw className="h-3 w-3" aria-hidden="true" />
                                Void / Reopen
                              </button>
                            ) : (
                              <span className="inline-flex items-center gap-1 text-xs font-medium text-emerald-700">
                                <ShieldCheck className="h-3.5 w-3.5" aria-hidden="true" />
                                {b.isVoided ? 'Voided' : 'Locked'}
                              </span>
                            )}
                          </div>
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            )}
          </section>

          {/* Seal Exclusion List */}
          <section className="rounded-lg border border-slate-200 bg-white p-5" data-testid="hrm05-exclusions-section">
            <h2 className="mb-3 text-base font-semibold text-slate-900">
              Seal Exclusions <span className="font-mono text-xs font-normal text-slate-500">({exclusions.length})</span>
            </h2>
            <p className="mb-4 text-xs text-slate-500">
              Principal-approved exclusions unblock a REGULAR monthly seal and automatically roll into the next SUPPLEMENTARY batch.
            </p>
            {exclusions.length === 0 ? (
              <Hrm05EmptyState
                title="No seal exclusions recorded"
                description="Use Request Exclusion if an individual employee must be held out of a monthly seal with Principal (R05) approval."
              />
            ) : (
              <div className="overflow-x-auto">
                <table className="w-full text-left text-sm">
                  <thead className="border-b border-slate-200 bg-slate-50 text-xs font-medium uppercase tracking-wider text-slate-500">
                    <tr>
                      <th className="px-3 py-2">Period</th>
                      <th className="px-3 py-2">Employee</th>
                      <th className="px-3 py-2">Reason</th>
                      <th className="px-3 py-2">Status</th>
                      <th className="px-3 py-2 text-right">Action</th>
                    </tr>
                  </thead>
                  <tbody className="divide-y divide-slate-200">
                    {exclusions.map((ex) => (
                      <tr key={ex.id}>
                        <td className="px-3 py-2.5 font-mono text-xs">{ex.payPeriod}</td>
                        <td className="px-3 py-2.5 font-mono text-xs text-slate-700">{ex.employeeId.slice(0, 8)}…</td>
                        <td className="px-3 py-2.5 text-xs text-slate-700">{ex.reason}</td>
                        <td className="px-3 py-2.5">
                          <StatusChip status={ex.status} />
                          {ex.rolledToBatchId && (
                            <span className="ml-1.5 font-mono text-[11px] text-indigo-600">
                              → {ex.rolledToBatchId.slice(0, 8)}
                            </span>
                          )}
                        </td>
                        <td className="px-3 py-2.5 text-right">
                          {ex.status === 'PENDING' ? (
                            <button
                              type="button"
                              disabled={busyId === ex.id}
                              onClick={() => handleApproveExclusion(ex.id)}
                              className="rounded-md bg-[#059669] px-2.5 py-1 text-xs font-medium text-white hover:bg-emerald-700"
                            >
                              Approve (R05)
                            </button>
                          ) : (
                            <span className="text-xs text-slate-400">—</span>
                          )}
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            )}
          </section>
        </>
      )}
    </Hrm05DeskShell>
  );
}
