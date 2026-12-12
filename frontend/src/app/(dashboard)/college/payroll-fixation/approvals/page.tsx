'use client';

import React, { useEffect, useMemo, useState } from 'react';
import { Check, Lock, RefreshCw, ShieldAlert, X } from 'lucide-react';
import {
  Hrm05Banner,
  Hrm05DeskShell,
  Hrm05EmptyState,
  Hrm05ErrorState,
  Hrm05LoadingState,
  Hrm05PermissionDeniedState,
  KpiCard,
  MaskedAmount,
  StatusChip,
} from '@/components/hrm05/hrm05-ui';

interface PendingFixation {
  id: string;
  employeeId: string;
  designationRef: string;
  fixationReason: string;
  effectiveFrom: string;
  grossMonthly: string;
  totalCtcAnnual: string;
  exceptionFlag: boolean;
  status: string;
}

type StageFilter = 'ALL' | 'PENDING_EXCEPTION_APPROVAL' | 'PENDING_HR_REVIEW' | 'PENDING_APPROVAL';

export default function PayrollApprovalsPage() {
  const [mounted, setMounted] = useState(false);
  const [loading, setLoading] = useState(true);
  const [httpError, setHttpError] = useState<{ status: number; message: string } | null>(null);
  const [queue, setQueue] = useState<PendingFixation[]>([]);
  const [amountsMasked, setAmountsMasked] = useState(false);
  const [stageFilter, setStageFilter] = useState<StageFilter>('ALL');
  const [busyId, setBusyId] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [msg, setMsg] = useState<string | null>(null);

  // Reject dialog state (Stage-1 HR reject, Exception reject, Stage-2 Principal reject)
  const [rejectTarget, setRejectTarget] = useState<{
    id: string;
    endpoint: 'hr-review/reject' | 'exception-reject' | 'reject';
    label: string;
  } | null>(null);
  const [rejectReason, setRejectReason] = useState('');

  const loadQueue = async () => {
    setLoading(true);
    setHttpError(null);
    setError(null);
    try {
      const res = await fetch('/api/college/payroll-fixation/fixations', { cache: 'no-store' });
      const data = await res.json().catch(() => ({}));
      if (res.status === 401 || res.status === 403) {
        setHttpError({ status: 403, message: data.detail || 'Access denied for Approval Queue.' });
        return;
      }
      if (!res.ok) {
        setHttpError({ status: res.status, message: data.detail || `Unable to load approval queue (HTTP ${res.status})` });
        return;
      }
      const all: PendingFixation[] = data.items || [];
      setAmountsMasked(Boolean(data.amountsMaskedByDefault));
      setQueue(
        all.filter((f) =>
          ['PENDING_EXCEPTION_APPROVAL', 'PENDING_HR_REVIEW', 'PENDING_APPROVAL'].includes(f.status)
        )
      );
    } catch {
      setHttpError({ status: 503, message: 'Unable to reach HRM-05 approval queue via API Gateway.' });
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    setMounted(true);
    loadQueue();
  }, []);

  const executeAction = async (
    id: string,
    endpoint: 'hr-review' | 'approve' | 'exception-approve' | 'hr-review/reject' | 'exception-reject' | 'reject',
    bodyObj: Record<string, unknown> = {}
  ) => {
    setError(null);
    setMsg(null);
    setBusyId(id);
    try {
      const res = await fetch(`/api/college/payroll-fixation/fixations/${id}/${endpoint}`, {
        method: 'POST',
        headers: {
          'Content-Type': 'application/json',
          'Idempotency-Key': `${endpoint.replace(/\//g, '-')}-${id}-${Date.now()}`,
        },
        body: JSON.stringify(bodyObj),
      });
      const data = await res.json().catch(() => ({}));
      if (!res.ok) {
        setError(data.detail || `Action ${endpoint} rejected (HTTP ${res.status})`);
        return;
      }
      setMsg(`Fixation ${id.slice(0, 8)} transitioned to ${data.status}.`);
      setRejectTarget(null);
      setRejectReason('');
      await loadQueue();
    } finally {
      setBusyId(null);
    }
  };

  const handleConfirmReject = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!rejectTarget) return;
    if (rejectReason.trim().length < 3) {
      setError('Please enter a rejection reason (at least 3 characters).');
      return;
    }
    await executeAction(rejectTarget.id, rejectTarget.endpoint, {
      rejectionReason: rejectReason.trim(),
      reason: rejectReason.trim(),
    });
  };

  const filteredQueue = useMemo(() => {
    if (stageFilter === 'ALL') return queue;
    return queue.filter((f) => f.status === stageFilter);
  }, [queue, stageFilter]);

  const counts = useMemo(
    () => ({
      exception: queue.filter((f) => f.status === 'PENDING_EXCEPTION_APPROVAL').length,
      hrReview: queue.filter((f) => f.status === 'PENDING_HR_REVIEW').length,
      principal: queue.filter((f) => f.status === 'PENDING_APPROVAL').length,
    }),
    [queue]
  );

  if (!mounted) return null;

  return (
    <Hrm05DeskShell
      title="2-Stage SoD & Exception Approval Queue"
      description="Actor-disjoint governance: Out-of-band CTC exceptions route to Registrar (R31), Stage-1 verification to HR Manager (R17), and final Stage-2 approval to Principal (R05) per D-RBAC-M13."
      testId="hrm05-approvals-page"
      actions={
        <button
          type="button"
          onClick={loadQueue}
          className="inline-flex items-center gap-1.5 rounded-lg border border-slate-200 bg-white px-3.5 py-2 text-xs font-medium text-slate-800 hover:bg-slate-50"
        >
          <RefreshCw className="h-3.5 w-3.5" aria-hidden="true" />
          Refresh
        </button>
      }
    >
      {loading ? (
        <Hrm05LoadingState label="Loading approval queue..." />
      ) : httpError?.status === 403 ? (
        <Hrm05PermissionDeniedState detail={httpError.message} onRetry={loadQueue} />
      ) : httpError ? (
        <Hrm05ErrorState message={httpError.message} onRetry={loadQueue} />
      ) : (
        <>
          {amountsMasked && (
            <div
              className="flex items-center gap-2.5 rounded-lg border border-slate-200 bg-slate-100 px-4 py-3 text-xs text-slate-700"
              data-testid="hrm05-auditor-mask-banner"
            >
              <Lock className="h-4 w-4 shrink-0 text-slate-500" aria-hidden="true" />
              <span><strong>Auditor View (R28):</strong> Salary figures are masked by default. Read-only access.</span>
            </div>
          )}

          <div className="grid grid-cols-1 gap-4 sm:grid-cols-2 lg:grid-cols-4">
            <KpiCard label="Total Pending" value={queue.length} sublabel="Active approval items" accent="indigo" />
            <KpiCard label="Registrar Exceptions" value={counts.exception} sublabel="Out-of-band CTC (R31)" accent="rose" />
            <KpiCard label="Stage-1 HR Review" value={counts.hrReview} sublabel="HR Manager (R17)" accent="amber" />
            <KpiCard label="Stage-2 Principal" value={counts.principal} sublabel="Principal (R05) / Delegate" accent="emerald" />
          </div>

          {error && <Hrm05Banner kind="error" message={error} testId="hrm05-error-banner" onDismiss={() => setError(null)} />}
          {msg && <Hrm05Banner kind="success" message={msg} testId="hrm05-approval-status-banner" onDismiss={() => setMsg(null)} />}

          {/* Reject with Reason Modal / Drawer */}
          {rejectTarget && (
            <section
              className="rounded-lg border border-rose-200 bg-rose-50/60 p-5"
              data-testid="hrm05-reject-reason-panel"
            >
              <div className="flex items-start justify-between gap-2">
                <div className="flex items-center gap-2">
                  <ShieldAlert className="h-4 w-4 text-rose-600" aria-hidden="true" />
                  <h2 className="text-sm font-semibold text-rose-900">
                    {rejectTarget.label} — Fixation {rejectTarget.id.slice(0, 8)}…
                  </h2>
                </div>
                <button
                  type="button"
                  onClick={() => { setRejectTarget(null); setRejectReason(''); }}
                  className="text-xs font-medium text-rose-700 hover:underline"
                >
                  Cancel
                </button>
              </div>
              <form onSubmit={handleConfirmReject} className="mt-3 flex flex-col gap-3 sm:flex-row">
                <label htmlFor="hrm05-reject-reason-input" className="sr-only">Rejection reason</label>
                <input
                  id="hrm05-reject-reason-input"
                  value={rejectReason}
                  onChange={(e) => setRejectReason(e.target.value)}
                  placeholder="Enter mandatory rejection reason (recorded in Shared Audit)..."
                  required
                  className="h-10 flex-1 rounded-lg border border-rose-300 bg-white px-3 text-sm text-slate-900 focus:border-rose-600 focus:outline-none"
                  data-testid="hrm05-reject-reason-input"
                />
                <button
                  type="submit"
                  disabled={busyId === rejectTarget.id}
                  className="h-10 rounded-lg bg-[#E11D48] px-4 text-xs font-medium text-white hover:bg-rose-700 disabled:opacity-50"
                  data-testid="hrm05-confirm-reject-btn"
                >
                  Confirm Rejection
                </button>
              </form>
            </section>
          )}

          {/* Queue Table */}
          <section className="rounded-lg border border-slate-200 bg-white p-5">
            <div className="mb-4 flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
              <h2 className="text-base font-semibold text-slate-900">
                Pending Approvals <span className="font-mono text-xs font-normal text-slate-500">({filteredQueue.length})</span>
              </h2>
              <div className="flex flex-wrap gap-1.5" role="group" aria-label="Filter queue by stage">
                {(
                  [
                    ['ALL', 'All Stages'],
                    ['PENDING_EXCEPTION_APPROVAL', 'Exception (R31)'],
                    ['PENDING_HR_REVIEW', 'Stage-1 HR (R17)'],
                    ['PENDING_APPROVAL', 'Stage-2 Principal (R05)'],
                  ] as Array<[StageFilter, string]>
                ).map(([key, label]) => (
                  <button
                    key={key}
                    type="button"
                    onClick={() => setStageFilter(key)}
                    className={`rounded-md border px-2.5 py-1 text-[11px] font-medium transition-colors ${
                      stageFilter === key
                        ? 'border-indigo-600 bg-indigo-50 text-indigo-700'
                        : 'border-slate-200 bg-white text-slate-600 hover:bg-slate-50'
                    }`}
                  >
                    {label}
                  </button>
                ))}
              </div>
            </div>

            {filteredQueue.length === 0 ? (
              <Hrm05EmptyState
                title="Approval queue is clear"
                description="No pending fixations require exception approval, Stage-1 HR review, or Stage-2 Principal sign-off."
              />
            ) : (
              <div className="overflow-x-auto">
                <table className="w-full text-left text-sm">
                  <thead className="border-b border-slate-200 bg-slate-50 text-xs font-medium uppercase tracking-wider text-slate-500">
                    <tr>
                      <th className="px-3 py-2.5">Employee</th>
                      <th className="px-3 py-2.5">Reason / Designation</th>
                      <th className="px-3 py-2.5">Effective From</th>
                      <th className="px-3 py-2.5 text-right">Total CTC / Yr</th>
                      <th className="px-3 py-2.5">Stage</th>
                      <th className="px-3 py-2.5 text-right">Actions</th>
                    </tr>
                  </thead>
                  <tbody className="divide-y divide-slate-200">
                    {filteredQueue.map((f) => {
                      const isBusy = busyId === f.id;
                      return (
                        <tr key={f.id} className="hover:bg-slate-50/80">
                          <td className="px-3 py-3 font-mono text-xs text-slate-700">{f.employeeId.slice(0, 8)}…</td>
                          <td className="px-3 py-3">
                            <div className="text-xs font-medium text-slate-900">{f.fixationReason.replace(/_/g, ' ')}</div>
                            <div className="text-[11px] text-slate-500">{f.designationRef}</div>
                          </td>
                          <td className="px-3 py-3 font-mono text-xs text-slate-700">{f.effectiveFrom}</td>
                          <td className="px-3 py-3 text-right text-xs font-semibold">
                            <MaskedAmount value={f.totalCtcAnnual} masked={amountsMasked} />
                          </td>
                          <td className="px-3 py-3">
                            <div className="flex flex-wrap items-center gap-1">
                              <StatusChip status={f.status} />
                              {f.exceptionFlag && <StatusChip status="EXCEPTION" label="Out-of-Band" />}
                            </div>
                          </td>
                          <td className="px-3 py-3">
                            <div className="flex flex-wrap items-center justify-end gap-1.5">
                              {f.status === 'PENDING_EXCEPTION_APPROVAL' && (
                                <>
                                  <button
                                    type="button"
                                    disabled={isBusy}
                                    onClick={() => executeAction(f.id, 'exception-approve')}
                                    className="inline-flex items-center gap-1 rounded-md bg-[#4F46E5] px-2.5 py-1.5 text-xs font-medium text-white hover:bg-indigo-700 disabled:opacity-50"
                                    data-testid="hrm05-exception-approve-btn"
                                  >
                                    <Check className="h-3.5 w-3.5" aria-hidden="true" />
                                    Exception Approve (R31)
                                  </button>
                                  <button
                                    type="button"
                                    disabled={isBusy}
                                    onClick={() => setRejectTarget({ id: f.id, endpoint: 'exception-reject', label: 'Reject Exception (R31)' })}
                                    className="inline-flex items-center gap-1 rounded-md border border-rose-200 bg-white px-2.5 py-1.5 text-xs font-medium text-rose-700 hover:bg-rose-50 disabled:opacity-50"
                                    data-testid="hrm05-exception-reject-btn"
                                  >
                                    <X className="h-3.5 w-3.5" aria-hidden="true" />
                                    Reject
                                  </button>
                                </>
                              )}
                              {f.status === 'PENDING_HR_REVIEW' && (
                                <>
                                  <button
                                    type="button"
                                    disabled={isBusy}
                                    onClick={() => executeAction(f.id, 'hr-review')}
                                    className="inline-flex items-center gap-1 rounded-md bg-slate-900 px-2.5 py-1.5 text-xs font-medium text-white hover:bg-slate-800 disabled:opacity-50"
                                    data-testid="hrm05-hr-review-btn"
                                  >
                                    <Check className="h-3.5 w-3.5" aria-hidden="true" />
                                    HR Review (R17)
                                  </button>
                                  <button
                                    type="button"
                                    disabled={isBusy}
                                    onClick={() => setRejectTarget({ id: f.id, endpoint: 'hr-review/reject', label: 'Stage-1 HR Reject (R17)' })}
                                    className="inline-flex items-center gap-1 rounded-md border border-rose-200 bg-white px-2.5 py-1.5 text-xs font-medium text-rose-700 hover:bg-rose-50 disabled:opacity-50"
                                    data-testid="hrm05-hr-reject-btn"
                                  >
                                    <X className="h-3.5 w-3.5" aria-hidden="true" />
                                    Reject
                                  </button>
                                </>
                              )}
                              {f.status === 'PENDING_APPROVAL' && (
                                <>
                                  <button
                                    type="button"
                                    disabled={isBusy}
                                    onClick={() => executeAction(f.id, 'approve')}
                                    className="inline-flex items-center gap-1 rounded-md bg-[#059669] px-2.5 py-1.5 text-xs font-medium text-white hover:bg-emerald-700 disabled:opacity-50"
                                    data-testid="hrm05-principal-approve-btn"
                                  >
                                    <Check className="h-3.5 w-3.5" aria-hidden="true" />
                                    Approve (R05)
                                  </button>
                                  <button
                                    type="button"
                                    disabled={isBusy}
                                    onClick={() => setRejectTarget({ id: f.id, endpoint: 'reject', label: 'Stage-2 Principal Reject (R05)' })}
                                    className="inline-flex items-center gap-1 rounded-md border border-rose-200 bg-white px-2.5 py-1.5 text-xs font-medium text-rose-700 hover:bg-rose-50 disabled:opacity-50"
                                    data-testid="hrm05-principal-reject-btn"
                                  >
                                    <X className="h-3.5 w-3.5" aria-hidden="true" />
                                    Reject
                                  </button>
                                </>
                              )}
                            </div>
                          </td>
                        </tr>
                      );
                    })}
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
