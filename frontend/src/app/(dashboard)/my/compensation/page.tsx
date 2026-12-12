'use client';

import React, { useEffect, useState } from 'react';
import { Calendar, Download, FileText, Lock, RefreshCw, ShieldCheck } from 'lucide-react';
import {
  formatINR,
  Hrm05Banner,
  Hrm05EmptyState,
  Hrm05ErrorState,
  Hrm05LoadingState,
  Hrm05PermissionDeniedState,
  KpiCard,
  StatusChip,
} from '@/components/hrm05/hrm05-ui';

interface SelfFixationItem {
  componentCode: string;
  componentName: string;
  category: string;
  monthlyAmount: string;
  annualAmount: string;
}

interface SelfFixation {
  id: string;
  fixationReason: string;
  effectiveFrom: string;
  effectiveTo?: string | null;
  grossMonthly: string;
  totalCtcMonthly: string;
  totalCtcAnnual: string;
  letterDocumentRef?: string | null;
  items?: SelfFixationItem[];
}

interface SelfStatProfile {
  versionNo: number;
  effectiveFrom: string;
  epfApplicable: boolean;
  esiApplicable: boolean;
  ptApplicable: boolean;
  ptStateCode?: string | null;
  npsApplicable: boolean;
  uanMasked?: string | null;
  esicMasked?: string | null;
}

export default function MyCompensationPage() {
  const [mounted, setMounted] = useState(false);
  const [loading, setLoading] = useState(true);
  const [httpError, setHttpError] = useState<{ status: number; message: string } | null>(null);
  const [currentFixation, setCurrentFixation] = useState<SelfFixation | null>(null);
  const [history, setHistory] = useState<SelfFixation[]>([]);
  const [statProfile, setStatProfile] = useState<SelfStatProfile | null>(null);
  const [employeeId, setEmployeeId] = useState<string | null>(null);
  const [statusMsg, setStatusMsg] = useState<string | null>(null);

  const loadSelf = async () => {
    setLoading(true);
    setHttpError(null);
    try {
      const res = await fetch('/api/my/compensation/fixations', { cache: 'no-store' });
      const data = await res.json().catch(() => ({}));
      if (res.status === 401 || res.status === 403) {
        setHttpError({ status: 403, message: data.detail || 'Access denied for My Compensation.' });
        return;
      }
      if (!res.ok) {
        setHttpError({ status: res.status, message: data.detail || `Unable to load compensation profile (HTTP ${res.status})` });
        return;
      }
      setEmployeeId(data.employeeId || null);
      setCurrentFixation(data.currentFixation || null);
      setHistory(data.history || []);
      setStatProfile(data.statutoryProfile || null);
    } catch {
      setHttpError({ status: 503, message: 'Unable to reach HRM-05 self-service endpoint via API Gateway.' });
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    setMounted(true);
    loadSelf();
  }, []);

  const handleDownloadLetter = (fixation: SelfFixation) => {
    const ref = fixation.letterDocumentRef || `FIX-${fixation.id.slice(0, 8)}`;
    const lines = [
      'CAMPXSYNC — OFFICIAL SALARY FIXATION LETTER (SELF-SERVICE COPY)',
      '================================================================',
      `Document Reference (STM-06): ${ref}`,
      `Fixation ID: ${fixation.id}`,
      `Employee ID: ${employeeId || 'N/A'}`,
      `Effective From: ${fixation.effectiveFrom}`,
      `Fixation Reason: ${fixation.fixationReason}`,
      '',
      `Gross Monthly:     ${formatINR(fixation.grossMonthly)}`,
      `Total CTC Monthly: ${formatINR(fixation.totalCtcMonthly)}`,
      `Total CTC Annual:  ${formatINR(fixation.totalCtcAnnual)}`,
      '',
      'Note: Statutory deductions and monthly net-pay payslips are governed by Finance (FIN-06).',
    ];
    const blob = new Blob([lines.join('\n')], { type: 'text/plain;charset=utf-8' });
    const url = URL.createObjectURL(blob);
    const a = document.createElement('a');
    a.href = url;
    a.download = `Fixation_Letter_${fixation.effectiveFrom}_${fixation.id.slice(0, 8)}.txt`;
    document.body.appendChild(a);
    a.click();
    a.remove();
    URL.revokeObjectURL(url);
    setStatusMsg(`Downloaded fixation letter (${ref}).`);
  };

  if (!mounted) return null;

  return (
    <div className="min-h-screen bg-[#F8FAFC] px-4 py-6 sm:px-6 lg:px-8" data-testid="hrm05-my-compensation-page">
      <div className="mx-auto max-w-5xl space-y-6">
        <header className="flex flex-col gap-4 border-b border-slate-200 pb-5 sm:flex-row sm:items-start sm:justify-between">
          <div className="space-y-1">
            <div className="flex items-center gap-2">
              <span className="font-mono text-[11px] font-semibold uppercase tracking-wider text-indigo-600">
                Employee Self-Service
              </span>
              <span className="rounded border border-slate-200 bg-white px-2 py-0.5 font-mono text-[10px] font-semibold text-slate-600">
                HRM-05
              </span>
            </div>
            <h1 className="text-2xl font-semibold tracking-tight text-slate-900 sm:text-[28px] sm:leading-9">
              My Compensation &amp; Salary Structure
            </h1>
            <p className="max-w-2xl text-sm text-slate-500">
              Own-record view of your approved salary structure, fixation letter, and masked statutory applicability profile. Annual tax declarations are managed in Finance (FIN-04).
            </p>
          </div>
          <button
            type="button"
            onClick={loadSelf}
            className="inline-flex shrink-0 items-center gap-1.5 rounded-lg border border-slate-200 bg-white px-3.5 py-2 text-xs font-medium text-slate-800 hover:bg-slate-50"
          >
            <RefreshCw className="h-3.5 w-3.5" aria-hidden="true" />
            Refresh
          </button>
        </header>

        {loading ? (
          <Hrm05LoadingState label="Loading your compensation profile..." />
        ) : httpError?.status === 403 ? (
          <Hrm05PermissionDeniedState detail={httpError.message} onRetry={loadSelf} />
        ) : httpError ? (
          <Hrm05ErrorState message={httpError.message} onRetry={loadSelf} />
        ) : (
          <>
            {statusMsg && (
              <Hrm05Banner
                kind="success"
                message={statusMsg}
                testId="hrm05-self-status-banner"
                onDismiss={() => setStatusMsg(null)}
              />
            )}

            {/* Approved Salary Structure */}
            <section className="rounded-lg border border-slate-200 bg-white p-5 space-y-5">
              <div className="flex flex-wrap items-center justify-between gap-3">
                <div>
                  <h2 className="text-base font-semibold text-slate-900">Approved Salary Structure</h2>
                  {currentFixation && (
                    <p className="mt-0.5 text-xs text-slate-500">
                      Effective from <span className="font-mono font-medium text-slate-700">{currentFixation.effectiveFrom}</span> ·{' '}
                      {currentFixation.fixationReason.replace(/_/g, ' ')}
                    </p>
                  )}
                </div>
                {currentFixation && (
                  <button
                    type="button"
                    onClick={() => handleDownloadLetter(currentFixation)}
                    className="inline-flex items-center gap-1.5 rounded-lg bg-[#4F46E5] px-3.5 py-2 text-xs font-medium text-white hover:bg-indigo-700 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-indigo-600"
                    data-testid="hrm05-download-letter-btn"
                  >
                    <Download className="h-3.5 w-3.5" aria-hidden="true" />
                    Download Fixation Letter
                  </button>
                )}
              </div>

              {currentFixation ? (
                <>
                  <div className="grid grid-cols-1 gap-4 sm:grid-cols-3">
                    <KpiCard label="Gross Monthly" value={formatINR(currentFixation.grossMonthly)} sublabel="Before statutory deductions" />
                    <KpiCard label="Total CTC Monthly" value={formatINR(currentFixation.totalCtcMonthly)} sublabel="Includes indicative employer share" />
                    <KpiCard label="Total CTC Annual" value={formatINR(currentFixation.totalCtcAnnual)} sublabel="Approved annual package" accent="indigo" />
                  </div>

                  {currentFixation.items && currentFixation.items.length > 0 && (
                    <div className="overflow-x-auto rounded-lg border border-slate-200">
                      <table className="w-full text-left text-sm">
                        <thead className="border-b border-slate-200 bg-slate-50 text-xs font-medium uppercase tracking-wider text-slate-500">
                          <tr>
                            <th className="px-3 py-2.5">Component</th>
                            <th className="px-3 py-2.5">Category</th>
                            <th className="px-3 py-2.5 text-right">Monthly (₹)</th>
                            <th className="px-3 py-2.5 text-right">Annual (₹)</th>
                          </tr>
                        </thead>
                        <tbody className="divide-y divide-slate-200">
                          {currentFixation.items.map((it) => (
                            <tr key={it.componentCode}>
                              <td className="px-3 py-2.5">
                                <div className="text-xs font-semibold text-slate-900">{it.componentName}</div>
                                <div className="font-mono text-[11px] text-slate-500">{it.componentCode}</div>
                              </td>
                              <td className="px-3 py-2.5 text-xs text-slate-600">{it.category}</td>
                              <td className="px-3 py-2.5 text-right font-mono text-xs tabular-nums text-slate-900">
                                {formatINR(it.monthlyAmount)}
                              </td>
                              <td className="px-3 py-2.5 text-right font-mono text-xs tabular-nums text-slate-900">
                                {formatINR(it.annualAmount)}
                              </td>
                            </tr>
                          ))}
                        </tbody>
                      </table>
                    </div>
                  )}

                  {currentFixation.letterDocumentRef && (
                    <div
                      className="flex flex-wrap items-center justify-between gap-2 rounded-lg border border-slate-200 bg-slate-50 px-3.5 py-2.5 text-xs text-slate-600"
                      data-testid="hrm05-letter-ref"
                    >
                      <div className="flex items-center gap-2">
                        <FileText className="h-4 w-4 text-indigo-600" aria-hidden="true" />
                        <span>
                          STM-06 Fixation Letter Ref:{' '}
                          <span className="font-mono font-medium text-slate-900">{currentFixation.letterDocumentRef}</span>
                        </span>
                      </div>
                      <StatusChip status="APPROVED" label="Verified" />
                    </div>
                  )}
                </>
              ) : (
                <Hrm05EmptyState
                  title="No approved salary structure yet"
                  description="Once your salary fixation completes Stage-1 HR Review and Stage-2 Principal approval, it will appear here."
                />
              )}
            </section>

            {/* Statutory Applicability Profile (F4 Masked) */}
            <section className="rounded-lg border border-slate-200 bg-white p-5 space-y-4">
              <div className="flex items-center justify-between">
                <div className="flex items-center gap-2">
                  <ShieldCheck className="h-4 w-4 text-emerald-600" aria-hidden="true" />
                  <h2 className="text-base font-semibold text-slate-900">Statutory Applicability Profile (F4 Masked)</h2>
                </div>
                {statProfile && <span className="font-mono text-xs text-slate-500">v{statProfile.versionNo}</span>}
              </div>

              {statProfile ? (
                <dl className="grid grid-cols-1 gap-3 sm:grid-cols-2 lg:grid-cols-3 text-sm">
                  <div className="rounded-lg border border-slate-200 bg-slate-50 p-3">
                    <dt className="text-xs text-slate-500">EPF Applicable</dt>
                    <dd className="mt-1 font-medium text-slate-900">{statProfile.epfApplicable ? 'Yes' : 'No'}</dd>
                  </div>
                  <div className="rounded-lg border border-slate-200 bg-slate-50 p-3">
                    <dt className="text-xs text-slate-500">ESI Applicable</dt>
                    <dd className="mt-1 font-medium text-slate-900">{statProfile.esiApplicable ? 'Yes' : 'No'}</dd>
                  </div>
                  <div className="rounded-lg border border-slate-200 bg-slate-50 p-3">
                    <dt className="text-xs text-slate-500">PT Applicable</dt>
                    <dd className="mt-1 font-medium text-slate-900">
                      {statProfile.ptApplicable ? `Yes (${statProfile.ptStateCode || 'N/A'})` : 'No'}
                    </dd>
                  </div>
                  <div className="rounded-lg border border-slate-200 bg-slate-50 p-3">
                    <dt className="text-xs text-slate-500">NPS Applicable</dt>
                    <dd className="mt-1 font-medium text-slate-900">{statProfile.npsApplicable ? 'Yes' : 'No'}</dd>
                  </div>
                  <div className="rounded-lg border border-slate-200 bg-slate-50 p-3">
                    <dt className="flex items-center gap-1 text-xs text-slate-500">
                      <Lock className="h-3 w-3" aria-hidden="true" /> UAN (Masked)
                    </dt>
                    <dd className="mt-1 font-mono text-xs font-medium text-slate-900">{statProfile.uanMasked || '—'}</dd>
                  </div>
                  <div className="rounded-lg border border-slate-200 bg-slate-50 p-3">
                    <dt className="flex items-center gap-1 text-xs text-slate-500">
                      <Lock className="h-3 w-3" aria-hidden="true" /> ESIC (Masked)
                    </dt>
                    <dd className="mt-1 font-mono text-xs font-medium text-slate-900">{statProfile.esicMasked || '—'}</dd>
                  </div>
                </dl>
              ) : (
                <p className="text-sm text-slate-500">No statutory applicability profile recorded for your employee profile yet.</p>
              )}
            </section>

            {/* Effective-Dated Compensation History */}
            <section className="rounded-lg border border-slate-200 bg-white p-5 space-y-3">
              <div className="flex items-center gap-2">
                <Calendar className="h-4 w-4 text-indigo-600" aria-hidden="true" />
                <h2 className="text-base font-semibold text-slate-900">
                  Effective-Dated Compensation History <span className="font-mono text-xs font-normal text-slate-500">({history.length})</span>
                </h2>
              </div>
              {history.length === 0 ? (
                <p className="text-sm text-slate-500">No historical fixation records found.</p>
              ) : (
                <ul className="divide-y divide-slate-200 text-sm">
                  {history.map((h) => (
                    <li key={h.id} className="flex flex-wrap items-center justify-between gap-2 py-3">
                      <div>
                        <span className="font-mono text-xs font-semibold text-slate-900">{h.effectiveFrom}</span>
                        <span className="mx-2 text-slate-300">·</span>
                        <span className="text-xs text-slate-700">{h.fixationReason.replace(/_/g, ' ')}</span>
                      </div>
                      <div className="flex items-center gap-3">
                        <span className="font-mono text-xs font-semibold tabular-nums text-slate-900">
                          {formatINR(h.totalCtcAnnual)} / yr
                        </span>
                        <button
                          type="button"
                          onClick={() => handleDownloadLetter(h)}
                          className="text-xs font-medium text-indigo-600 hover:underline"
                        >
                          Letter
                        </button>
                      </div>
                    </li>
                  ))}
                </ul>
              )}
            </section>
          </>
        )}
      </div>
    </div>
  );
}
