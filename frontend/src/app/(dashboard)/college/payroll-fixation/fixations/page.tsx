'use client';

import React, { useEffect, useMemo, useState } from 'react';
import { Calculator, Lock, RefreshCw, Send } from 'lucide-react';
import {
  formatINR,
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

interface FixationRow {
  id: string;
  employeeId: string;
  payGradeId?: string;
  designationRef: string;
  fixationReason: string;
  effectiveFrom: string;
  effectiveTo?: string | null;
  grossMonthly: string;
  totalCtcMonthly: string;
  totalCtcAnnual: string;
  exceptionFlag: boolean;
  salaryHoldFlag: boolean;
  status: string;
  version: number;
}

interface PayGradeOption {
  id: string;
  gradeCode: string;
  name: string;
  minCtc: string;
  maxCtc: string;
}

const STATUS_FILTERS = [
  'ALL',
  'DRAFT',
  'PENDING_EXCEPTION_APPROVAL',
  'PENDING_HR_REVIEW',
  'PENDING_APPROVAL',
  'APPROVED',
  'REJECTED',
];

export default function PayrollFixationsWorkspacePage() {
  const [mounted, setMounted] = useState(false);
  const [loading, setLoading] = useState(true);
  const [httpError, setHttpError] = useState<{ status: number; message: string } | null>(null);
  const [fixations, setFixations] = useState<FixationRow[]>([]);
  const [grades, setGrades] = useState<PayGradeOption[]>([]);
  const [amountsMasked, setAmountsMasked] = useState(false);
  const [statusFilter, setStatusFilter] = useState('ALL');

  // Draft & Preview inputs
  const [employeeId, setEmployeeId] = useState('');
  const [payGradeId, setPayGradeId] = useState('');
  const [designationRef, setDesignationRef] = useState('ASSOC_PROF');
  const [fixationReason, setFixationReason] = useState('NEW_HIRE');
  const [effectiveFrom, setEffectiveFrom] = useState('2026-12-01');
  const [basicVal, setBasicVal] = useState('50000.00');
  const [hraPct, setHraPct] = useState('40');
  const [epfPct, setEpfPct] = useState('12');
  const [exceptionFlag, setExceptionFlag] = useState(false);
  const [exceptionJustification, setExceptionJustification] = useState('');

  const [submitting, setSubmitting] = useState(false);
  const [previewing, setPreviewing] = useState(false);
  const [msg, setMsg] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [preview, setPreview] = useState<{
    grossMonthly: string;
    totalCtcMonthly: string;
    totalCtcAnnual: string;
    note?: string;
  } | null>(null);

  const loadData = async () => {
    setLoading(true);
    setHttpError(null);
    setError(null);
    try {
      const [fRes, gRes] = await Promise.all([
        fetch('/api/college/payroll-fixation/fixations', { cache: 'no-store' }),
        fetch('/api/college/payroll-fixation/pay-grades', { cache: 'no-store' }),
      ]);
      if (fRes.status === 401 || fRes.status === 403) {
        const body = await fRes.json().catch(() => ({}));
        setHttpError({ status: 403, message: body.detail || 'Access denied for Fixations workspace.' });
        return;
      }
      if (!fRes.ok) {
        const body = await fRes.json().catch(() => ({}));
        setHttpError({ status: fRes.status, message: body.detail || `Unable to load fixations (HTTP ${fRes.status})` });
        return;
      }
      const fJson = await fRes.json().catch(() => ({}));
      setFixations(fJson.items || []);
      setAmountsMasked(Boolean(fJson.amountsMaskedByDefault));
      if (gRes.ok) {
        const gJson = await gRes.json().catch(() => ({}));
        setGrades(gJson.items || []);
      }
    } catch {
      setHttpError({ status: 503, message: 'Unable to reach HRM-05 Payroll Fixation Service via API Gateway.' });
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    setMounted(true);
    loadData();
  }, []);

  const buildItemsPayload = () => [
    { componentCode: 'BASIC', componentName: 'Basic Pay', category: 'EARNING', formulaType: 'FIXED', value: basicVal },
    { componentCode: 'HRA', componentName: 'House Rent Allowance', category: 'ALLOWANCE', formulaType: 'PCT_OF_BASIC', value: hraPct },
    { componentCode: 'EPF_ER', componentName: 'Employer PF (Indicative)', category: 'EMPLOYER_CONTRIBUTION', formulaType: 'PCT_OF_BASIC', value: epfPct },
  ];

  const handlePreview = async (e: React.FormEvent) => {
    e.preventDefault();
    setError(null);
    setPreviewing(true);
    try {
      const res = await fetch('/api/college/payroll-fixation/fixations/preview', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ items: buildItemsPayload() }),
      });
      const data = await res.json().catch(() => ({}));
      if (!res.ok) {
        setError(data.detail || `Preview failed (HTTP ${res.status})`);
        return;
      }
      setPreview(data);
    } finally {
      setPreviewing(false);
    }
  };

  const handleDraftAndSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    setError(null);
    setMsg(null);
    setSubmitting(true);
    try {
      const dRes = await fetch('/api/college/payroll-fixation/fixations', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({
          employeeId: employeeId.trim(),
          payGradeId: payGradeId.trim(),
          designationRef: designationRef.trim(),
          fixationReason,
          effectiveFrom,
          exceptionFlag,
          exceptionJustification: exceptionFlag ? exceptionJustification.trim() : undefined,
          items: buildItemsPayload(),
        }),
      });
      const dData = await dRes.json().catch(() => ({}));
      if (!dRes.ok) {
        setError(dData.detail || `Draft failed (HTTP ${dRes.status})`);
        return;
      }
      const sRes = await fetch(`/api/college/payroll-fixation/fixations/${dData.id}/submit`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: '{}',
      });
      const sData = await sRes.json().catch(() => ({}));
      if (!sRes.ok) {
        setError(sData.detail || `Submit failed (HTTP ${sRes.status})`);
        return;
      }
      setMsg(`Drafted & submitted fixation ${dData.id.slice(0, 8)} → ${sData.status}.`);
      setExceptionFlag(false);
      setExceptionJustification('');
      await loadData();
    } finally {
      setSubmitting(false);
    }
  };

  const filteredFixations = useMemo(() => {
    if (statusFilter === 'ALL') return fixations;
    return fixations.filter((f) => f.status === statusFilter);
  }, [fixations, statusFilter]);

  const counts = useMemo(() => {
    const approved = fixations.filter((f) => f.status === 'APPROVED').length;
    const pending = fixations.filter((f) =>
      ['PENDING_EXCEPTION_APPROVAL', 'PENDING_HR_REVIEW', 'PENDING_APPROVAL'].includes(f.status)
    ).length;
    const exceptions = fixations.filter((f) => f.exceptionFlag || f.salaryHoldFlag).length;
    return { approved, pending, exceptions };
  }, [fixations]);

  if (!mounted) return null;

  return (
    <Hrm05DeskShell
      title="Salary Fixations — Draft, Preview & Register"
      description="Deterministic BigDecimal Gross & Total CTC preview and effective-dated fixation register. Zero net-pay or payslip computation in HRM-05 (HRM05-OD-13)."
      testId="hrm05-fixations-page"
      actions={
        <button
          type="button"
          onClick={loadData}
          className="inline-flex items-center gap-1.5 rounded-lg border border-slate-200 bg-white px-3.5 py-2 text-xs font-medium text-slate-800 hover:bg-slate-50"
        >
          <RefreshCw className="h-3.5 w-3.5" aria-hidden="true" />
          Refresh
        </button>
      }
    >
      {loading ? (
        <Hrm05LoadingState label="Loading salary fixations..." />
      ) : httpError?.status === 403 ? (
        <Hrm05PermissionDeniedState detail={httpError.message} onRetry={loadData} />
      ) : httpError ? (
        <Hrm05ErrorState message={httpError.message} onRetry={loadData} />
      ) : (
        <>
          {amountsMasked && (
            <div
              className="flex items-center gap-2.5 rounded-lg border border-slate-200 bg-slate-100 px-4 py-3 text-xs text-slate-700"
              data-testid="hrm05-auditor-mask-banner"
            >
              <Lock className="h-4 w-4 shrink-0 text-slate-500" aria-hidden="true" />
              <span>
                <strong>Auditor View (R28):</strong> Salary amounts are masked by default per HRM05-OD-10. Scoped unmasking requires audited justification via the audit trail endpoint.
              </span>
            </div>
          )}

          <div className="grid grid-cols-1 gap-4 sm:grid-cols-2 lg:grid-cols-4">
            <KpiCard label="Total Fixations" value={fixations.length} sublabel="Tenant-scoped records" accent="indigo" />
            <KpiCard label="Approved" value={counts.approved} sublabel="Eligible for batch sealing" accent="emerald" />
            <KpiCard label="In Workflow" value={counts.pending} sublabel="Awaiting Exception / HR / Principal" accent="amber" />
            <KpiCard label="Exceptions & Holds" value={counts.exceptions} sublabel="Out-of-band or SALARY_HOLD" accent="rose" />
          </div>

          {error && <Hrm05Banner kind="error" message={error} testId="hrm05-error-banner" onDismiss={() => setError(null)} />}
          {msg && <Hrm05Banner kind="success" message={msg} testId="hrm05-fixation-status-banner" onDismiss={() => setMsg(null)} />}

          {/* Split-pane: Draft & Submit + Server-Side Gross/CTC Preview */}
          <div className="grid grid-cols-1 gap-6 lg:grid-cols-12">
            <section className="rounded-lg border border-slate-200 bg-white p-5 lg:col-span-7">
              <div className="mb-4">
                <h2 className="text-base font-semibold text-slate-900">Draft &amp; Submit Fixation</h2>
                <p className="text-xs text-slate-500">
                  Creates a DRAFT fixation and immediately submits it into the 2-stage SoD workflow (or Registrar exception queue if out-of-band).
                </p>
              </div>
              <form onSubmit={handleDraftAndSubmit} className="space-y-4">
                <div className="grid grid-cols-1 gap-3 sm:grid-cols-2">
                  <div>
                    <label htmlFor="hrm05-emp-id" className="mb-1 block text-xs font-medium text-slate-700">Employee UUID</label>
                    <input
                      id="hrm05-emp-id"
                      value={employeeId}
                      onChange={(e) => setEmployeeId(e.target.value)}
                      placeholder="Employee UUID"
                      required
                      className="h-10 w-full rounded-lg border border-slate-200 px-3 font-mono text-xs text-slate-900 focus:border-indigo-600 focus:outline-none focus:ring-2 focus:ring-indigo-600/20"
                      data-testid="hrm05-emp-id-input"
                    />
                  </div>
                  <div>
                    <label htmlFor="hrm05-grade-id" className="mb-1 block text-xs font-medium text-slate-700">Pay Grade UUID</label>
                    <input
                      id="hrm05-grade-id"
                      list="hrm05-grade-options"
                      value={payGradeId}
                      onChange={(e) => setPayGradeId(e.target.value)}
                      placeholder="Select or paste Pay Grade UUID"
                      required
                      className="h-10 w-full rounded-lg border border-slate-200 px-3 font-mono text-xs text-slate-900 focus:border-indigo-600 focus:outline-none focus:ring-2 focus:ring-indigo-600/20"
                      data-testid="hrm05-grade-id-input"
                    />
                    <datalist id="hrm05-grade-options">
                      {grades.map((g) => (
                        <option key={g.id} value={g.id}>
                          {g.gradeCode} — {g.name} ({formatINR(g.minCtc)}–{formatINR(g.maxCtc)})
                        </option>
                      ))}
                    </datalist>
                  </div>
                </div>

                <div className="grid grid-cols-1 gap-3 sm:grid-cols-3">
                  <div>
                    <label htmlFor="hrm05-fix-desig" className="mb-1 block text-xs font-medium text-slate-700">Designation Ref</label>
                    <input
                      id="hrm05-fix-desig"
                      value={designationRef}
                      onChange={(e) => setDesignationRef(e.target.value)}
                      required
                      className="h-10 w-full rounded-lg border border-slate-200 px-3 text-sm text-slate-900"
                    />
                  </div>
                  <div>
                    <label htmlFor="hrm05-fix-reason" className="mb-1 block text-xs font-medium text-slate-700">Fixation Reason</label>
                    <select
                      id="hrm05-fix-reason"
                      value={fixationReason}
                      onChange={(e) => setFixationReason(e.target.value)}
                      className="h-10 w-full rounded-lg border border-slate-200 bg-white px-3 text-sm text-slate-900"
                    >
                      <option value="NEW_HIRE">NEW_HIRE</option>
                      <option value="ANNUAL_INCREMENT">ANNUAL_INCREMENT</option>
                      <option value="PROMOTION">PROMOTION</option>
                      <option value="REVISION">REVISION</option>
                      <option value="CORRECTION">CORRECTION</option>
                    </select>
                  </div>
                  <div>
                    <label htmlFor="hrm05-fix-eff" className="mb-1 block text-xs font-medium text-slate-700">Effective From</label>
                    <input
                      id="hrm05-fix-eff"
                      type="date"
                      value={effectiveFrom}
                      onChange={(e) => setEffectiveFrom(e.target.value)}
                      required
                      className="h-10 w-full rounded-lg border border-slate-200 px-3 font-mono text-sm text-slate-900"
                    />
                  </div>
                </div>

                {/* Out-of-band exception toggle */}
                <div className="rounded-lg border border-slate-200 bg-slate-50 p-3">
                  <label className="flex cursor-pointer items-center gap-2 text-xs font-medium text-slate-800">
                    <input
                      type="checkbox"
                      checked={exceptionFlag}
                      onChange={(e) => setExceptionFlag(e.target.checked)}
                      className="h-4 w-4 rounded border-slate-300 text-indigo-600 focus:ring-indigo-600"
                      data-testid="hrm05-exception-flag-checkbox"
                    />
                    <span>Flag as Out-of-Band CTC Exception (routes to Registrar R31)</span>
                  </label>
                  {exceptionFlag && (
                    <div className="mt-2">
                      <label htmlFor="hrm05-exc-just" className="sr-only">Exception justification</label>
                      <input
                        id="hrm05-exc-just"
                        value={exceptionJustification}
                        onChange={(e) => setExceptionJustification(e.target.value)}
                        placeholder="Mandatory justification for out-of-band CTC..."
                        required={exceptionFlag}
                        className="h-9 w-full rounded-lg border border-amber-300 bg-white px-3 text-xs text-slate-900"
                        data-testid="hrm05-exception-justification-input"
                      />
                    </div>
                  )}
                </div>

                <div className="flex flex-wrap items-center justify-end gap-2">
                  <button
                    type="submit"
                    disabled={submitting}
                    className="inline-flex h-10 items-center gap-2 rounded-lg bg-[#4F46E5] px-4 text-sm font-medium text-white hover:bg-indigo-700 disabled:opacity-50 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-indigo-600"
                    data-testid="hrm05-draft-submit-btn"
                  >
                    <Send className="h-4 w-4" aria-hidden="true" />
                    {submitting ? 'Submitting...' : 'Draft & Submit'}
                  </button>
                </div>
              </form>
            </section>

            {/* Server-side Gross & CTC Preview */}
            <section className="space-y-4 rounded-lg border border-slate-200 bg-white p-5 lg:col-span-5">
              <div>
                <h2 className="text-base font-semibold text-slate-900">Server-Side Gross &amp; Total CTC Preview</h2>
                <p className="text-xs text-slate-500">
                  Employer-contribution lines are indicative; Finance (FIN-06) statutory calculation is authoritative (HRM05-OD-01).
                </p>
              </div>
              <form onSubmit={handlePreview} className="space-y-3">
                <div className="grid grid-cols-1 gap-3 sm:grid-cols-3">
                  <div>
                    <label htmlFor="hrm05-basic-val" className="mb-1 block text-xs font-medium text-slate-700">Basic / Mo (₹)</label>
                    <input
                      id="hrm05-basic-val"
                      value={basicVal}
                      onChange={(e) => setBasicVal(e.target.value)}
                      className="h-10 w-full rounded-lg border border-slate-200 px-3 font-mono text-sm"
                    />
                  </div>
                  <div>
                    <label htmlFor="hrm05-hra-pct" className="mb-1 block text-xs font-medium text-slate-700">HRA % Basic</label>
                    <input
                      id="hrm05-hra-pct"
                      value={hraPct}
                      onChange={(e) => setHraPct(e.target.value)}
                      className="h-10 w-full rounded-lg border border-slate-200 px-3 font-mono text-sm"
                    />
                  </div>
                  <div>
                    <label htmlFor="hrm05-epf-pct" className="mb-1 block text-xs font-medium text-slate-700">EPF ER %</label>
                    <input
                      id="hrm05-epf-pct"
                      value={epfPct}
                      onChange={(e) => setEpfPct(e.target.value)}
                      className="h-10 w-full rounded-lg border border-slate-200 px-3 font-mono text-sm"
                    />
                  </div>
                </div>
                <button
                  type="submit"
                  disabled={previewing}
                  className="inline-flex h-10 w-full items-center justify-center gap-2 rounded-lg border border-slate-200 bg-slate-900 px-4 text-sm font-medium text-white hover:bg-slate-800 disabled:opacity-50"
                  data-testid="hrm05-preview-btn"
                >
                  <Calculator className="h-4 w-4" aria-hidden="true" />
                  {previewing ? 'Computing...' : 'Compute Preview'}
                </button>
              </form>

              {preview && (
                <div className="grid grid-cols-1 gap-3 border-t border-slate-200 pt-4 sm:grid-cols-3" data-testid="hrm05-preview-result">
                  <div className="rounded-lg border border-slate-200 bg-slate-50 p-3">
                    <div className="text-[11px] font-medium uppercase tracking-wide text-slate-500">Gross / Mo</div>
                    <div className="mt-1 font-mono text-sm font-semibold tabular-nums text-slate-900">{formatINR(preview.grossMonthly)}</div>
                  </div>
                  <div className="rounded-lg border border-slate-200 bg-slate-50 p-3">
                    <div className="text-[11px] font-medium uppercase tracking-wide text-slate-500">Total CTC / Mo</div>
                    <div className="mt-1 font-mono text-sm font-semibold tabular-nums text-slate-900">{formatINR(preview.totalCtcMonthly)}</div>
                  </div>
                  <div className="rounded-lg border border-indigo-200 bg-indigo-50/60 p-3">
                    <div className="text-[11px] font-medium uppercase tracking-wide text-indigo-700">Total CTC / Yr</div>
                    <div className="mt-1 font-mono text-sm font-semibold tabular-nums text-indigo-900">{formatINR(preview.totalCtcAnnual)}</div>
                  </div>
                </div>
              )}
            </section>
          </div>

          {/* Fixations Register with Status Chips */}
          <section className="rounded-lg border border-slate-200 bg-white p-5">
            <div className="mb-4 flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
              <h2 className="text-base font-semibold text-slate-900">
                Employee Salary Fixations <span className="font-mono text-xs font-normal text-slate-500">({filteredFixations.length})</span>
              </h2>
              <div className="flex flex-wrap gap-1.5" role="group" aria-label="Filter fixations by status">
                {STATUS_FILTERS.map((st) => (
                  <button
                    key={st}
                    type="button"
                    onClick={() => setStatusFilter(st)}
                    className={`rounded-md border px-2.5 py-1 text-[11px] font-medium transition-colors ${
                      statusFilter === st
                        ? 'border-indigo-600 bg-indigo-50 text-indigo-700'
                        : 'border-slate-200 bg-white text-slate-600 hover:bg-slate-50'
                    }`}
                  >
                    {st === 'ALL' ? 'All' : st.replace(/_/g, ' ')}
                  </button>
                ))}
              </div>
            </div>

            {filteredFixations.length === 0 ? (
              <Hrm05EmptyState
                title="No fixations in this status"
                description="Draft and submit a new salary fixation above or switch the status filter."
              />
            ) : (
              <div className="overflow-x-auto">
                <table className="w-full text-left text-sm">
                  <thead className="border-b border-slate-200 bg-slate-50 text-xs font-medium uppercase tracking-wider text-slate-500">
                    <tr>
                      <th className="px-3 py-2.5">Employee Ref</th>
                      <th className="px-3 py-2.5">Reason / Designation</th>
                      <th className="px-3 py-2.5">Effective Window</th>
                      <th className="px-3 py-2.5 text-right">Gross / Mo</th>
                      <th className="px-3 py-2.5 text-right">Total CTC / Yr</th>
                      <th className="px-3 py-2.5">Status</th>
                    </tr>
                  </thead>
                  <tbody className="divide-y divide-slate-200">
                    {filteredFixations.map((f) => (
                      <tr key={f.id} className="hover:bg-slate-50/80">
                        <td className="px-3 py-3 font-mono text-xs text-slate-700">{f.employeeId.slice(0, 8)}…</td>
                        <td className="px-3 py-3">
                          <div className="text-xs font-medium text-slate-900">{f.fixationReason.replace(/_/g, ' ')}</div>
                          <div className="text-[11px] text-slate-500">{f.designationRef}</div>
                        </td>
                        <td className="px-3 py-3 font-mono text-xs text-slate-700">
                          {f.effectiveFrom}{f.effectiveTo ? ` → ${f.effectiveTo}` : ' → Open'}
                        </td>
                        <td className="px-3 py-3 text-right text-xs">
                          <MaskedAmount value={f.grossMonthly} masked={amountsMasked} />
                        </td>
                        <td className="px-3 py-3 text-right text-xs font-semibold">
                          <MaskedAmount value={f.totalCtcAnnual} masked={amountsMasked} />
                        </td>
                        <td className="px-3 py-3">
                          <div className="flex flex-wrap items-center gap-1">
                            <StatusChip status={f.status} />
                            {f.exceptionFlag && <StatusChip status="EXCEPTION" label="Out-of-Band" />}
                            {f.salaryHoldFlag && <StatusChip status="HOLD" label="Hold" />}
                          </div>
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
