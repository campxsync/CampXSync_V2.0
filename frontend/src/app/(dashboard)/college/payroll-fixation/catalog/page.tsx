'use client';

import React, { useEffect, useMemo, useState } from 'react';
import { Plus, RefreshCw, Search, ShieldCheck } from 'lucide-react';
import {
  formatINR,
  Hrm05Banner,
  Hrm05DeskShell,
  Hrm05EmptyState,
  Hrm05ErrorState,
  Hrm05LoadingState,
  Hrm05PermissionDeniedState,
  KpiCard,
  StatusChip,
} from '@/components/hrm05/hrm05-ui';

interface PayComponent {
  id: string;
  code: string;
  name: string;
  category: string;
  formulaType: string;
  roundingMode: string;
  roundingScale: number;
  status: string;
}

interface PayGrade {
  id: string;
  gradeCode: string;
  name: string;
  designationRef: string;
  minCtc: string;
  maxCtc: string;
  status: string;
}

export default function PayrollFixationCatalogPage() {
  const [mounted, setMounted] = useState(false);
  const [loading, setLoading] = useState(true);
  const [httpError, setHttpError] = useState<{ status: number; message: string } | null>(null);
  const [components, setComponents] = useState<PayComponent[]>([]);
  const [grades, setGrades] = useState<PayGrade[]>([]);
  const [error, setError] = useState<string | null>(null);
  const [statusMsg, setStatusMsg] = useState<string | null>(null);
  const [search, setSearch] = useState('');
  const [savingGrade, setSavingGrade] = useState(false);
  const [savingComp, setSavingComp] = useState(false);
  const [showCompForm, setShowCompForm] = useState(false);

  // Pay Grade form
  const [gradeCode, setGradeCode] = useState('');
  const [gradeName, setGradeName] = useState('');
  const [designationRef, setDesignationRef] = useState('ASSOC_PROF');
  const [minCtc, setMinCtc] = useState('600000.00');
  const [maxCtc, setMaxCtc] = useState('1400000.00');

  // Pay Component form
  const [compCode, setCompCode] = useState('');
  const [compName, setCompName] = useState('');
  const [compCategory, setCompCategory] = useState('ALLOWANCE');
  const [compFormula, setCompFormula] = useState('FIXED');

  const loadAll = async () => {
    setLoading(true);
    setHttpError(null);
    setError(null);
    try {
      const [cRes, gRes] = await Promise.all([
        fetch('/api/college/payroll-fixation/pay-components', { cache: 'no-store' }),
        fetch('/api/college/payroll-fixation/pay-grades', { cache: 'no-store' }),
      ]);
      if (gRes.status === 401 || gRes.status === 403 || cRes.status === 401 || cRes.status === 403) {
        const body = await (gRes.ok ? cRes : gRes).json().catch(() => ({}));
        setHttpError({ status: 403, message: body.detail || 'Access denied for Pay Catalog.' });
        return;
      }
      if (!gRes.ok) {
        const body = await gRes.json().catch(() => ({}));
        setHttpError({ status: gRes.status, message: body.detail || `Catalog unavailable (HTTP ${gRes.status})` });
        return;
      }
      const [cJson, gJson] = await Promise.all([
        cRes.ok ? cRes.json().catch(() => ({})) : Promise.resolve({}),
        gRes.json().catch(() => ({})),
      ]);
      setComponents(cJson.items || []);
      setGrades(gJson.items || []);
    } catch {
      setHttpError({ status: 503, message: 'Unable to reach HRM-05 Payroll Fixation Service via API Gateway.' });
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    setMounted(true);
    loadAll();
  }, []);

  const handleCreateGrade = async (e: React.FormEvent) => {
    e.preventDefault();
    setError(null);
    setStatusMsg(null);
    setSavingGrade(true);
    try {
      const res = await fetch('/api/college/payroll-fixation/pay-grades', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ gradeCode: gradeCode.trim(), name: gradeName.trim(), designationRef: designationRef.trim(), minCtc, maxCtc }),
      });
      const data = await res.json().catch(() => ({}));
      if (!res.ok) {
        setError(data.detail || `Failed to create pay grade (HTTP ${res.status})`);
        return;
      }
      setStatusMsg(`Created pay grade ${data.gradeCode} (${formatINR(data.minCtc)} – ${formatINR(data.maxCtc)} annual Total CTC).`);
      setGradeCode('');
      setGradeName('');
      await loadAll();
    } finally {
      setSavingGrade(false);
    }
  };

  const handleCreateComponent = async (e: React.FormEvent) => {
    e.preventDefault();
    setError(null);
    setStatusMsg(null);
    setSavingComp(true);
    try {
      const res = await fetch('/api/college/payroll-fixation/pay-components', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({
          code: compCode.trim().toUpperCase(),
          name: compName.trim(),
          category: compCategory,
          formulaType: compFormula,
          roundingMode: 'HALF_UP',
          roundingScale: 2,
        }),
      });
      const data = await res.json().catch(() => ({}));
      if (!res.ok) {
        setError(data.detail || `Failed to create pay component (HTTP ${res.status})`);
        return;
      }
      setStatusMsg(`Created pay component ${data.code} (${data.category}).`);
      setCompCode('');
      setCompName('');
      setShowCompForm(false);
      await loadAll();
    } finally {
      setSavingComp(false);
    }
  };

  const filteredGrades = useMemo(() => {
    const q = search.trim().toLowerCase();
    if (!q) return grades;
    return grades.filter(
      (g) =>
        g.gradeCode.toLowerCase().includes(q) ||
        g.name.toLowerCase().includes(q) ||
        g.designationRef.toLowerCase().includes(q)
    );
  }, [grades, search]);

  const activeComponents = useMemo(() => components.filter((c) => c.status === 'ACTIVE').length, [components]);

  if (!mounted) return null;

  return (
    <Hrm05DeskShell
      title="Pay Catalog & Total CTC Bands"
      description="Authoritative pay components and versioned Total CTC pay grades (HRM05-OD-08). Statutory rate tables and slabs are owned by Finance (FIN-06) per HRM05-OD-01."
      testId="hrm05-catalog-page"
      actions={
        <div className="flex items-center gap-2">
          <button
            type="button"
            onClick={() => setShowCompForm((v) => !v)}
            className="inline-flex items-center gap-1.5 rounded-lg border border-slate-200 bg-white px-3.5 py-2 text-xs font-medium text-slate-800 hover:bg-slate-50 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-indigo-600"
            data-testid="hrm05-toggle-component-form-btn"
          >
            <Plus className="h-3.5 w-3.5" aria-hidden="true" />
            New Component
          </button>
          <button
            type="button"
            onClick={loadAll}
            className="inline-flex items-center gap-1.5 rounded-lg border border-slate-200 bg-white px-3.5 py-2 text-xs font-medium text-slate-800 hover:bg-slate-50 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-indigo-600"
          >
            <RefreshCw className="h-3.5 w-3.5" aria-hidden="true" />
            Refresh
          </button>
        </div>
      }
    >
      {loading ? (
        <Hrm05LoadingState label="Loading pay catalog..." />
      ) : httpError?.status === 403 ? (
        <Hrm05PermissionDeniedState detail={httpError.message} onRetry={loadAll} />
      ) : httpError ? (
        <Hrm05ErrorState message={httpError.message} onRetry={loadAll} />
      ) : (
        <>
          {/* KPI Summary Row */}
          <div className="grid grid-cols-1 gap-4 sm:grid-cols-2 lg:grid-cols-4">
            <KpiCard label="Pay Grades" value={grades.length} sublabel="Versioned Total CTC bands" accent="indigo" />
            <KpiCard label="Active Components" value={activeComponents} sublabel={`${components.length} total catalog items`} accent="emerald" />
            <KpiCard label="Rounding Policy" value="HALF_UP : 2" sublabel="Deterministic BigDecimal" />
            <KpiCard
              label="Statutory Rates"
              value="FIN-06 Owned"
              sublabel="Flags + F4 refs only in HRM-05"
              mono={false}
            />
          </div>

          {error && <Hrm05Banner kind="error" message={error} testId="hrm05-error-banner" onDismiss={() => setError(null)} />}
          {statusMsg && <Hrm05Banner kind="success" message={statusMsg} testId="hrm05-status-banner" onDismiss={() => setStatusMsg(null)} />}

          {/* Create Pay Grade Form */}
          <section className="rounded-lg border border-slate-200 bg-white p-5">
            <div className="mb-4 flex flex-wrap items-center justify-between gap-2">
              <div>
                <h2 className="text-base font-semibold text-slate-900">Create Pay Grade (Total CTC Band)</h2>
                <p className="text-xs text-slate-500">
                  Fixations outside [Min CTC, Max CTC] require Registrar (R31) exception approval per HRM05-OD-03.
                </p>
              </div>
            </div>
            <form onSubmit={handleCreateGrade} className="grid grid-cols-1 gap-3 sm:grid-cols-2 lg:grid-cols-6">
              <div>
                <label htmlFor="hrm05-grade-code" className="mb-1 block text-xs font-medium text-slate-700">
                  Grade Code
                </label>
                <input
                  id="hrm05-grade-code"
                  value={gradeCode}
                  onChange={(e) => setGradeCode(e.target.value)}
                  placeholder="Grade Code (e.g. FAC-G3)"
                  required
                  className="h-10 w-full rounded-lg border border-slate-200 bg-white px-3 text-sm text-slate-900 placeholder:text-slate-400 focus:border-indigo-600 focus:outline-none focus:ring-2 focus:ring-indigo-600/20"
                  data-testid="hrm05-grade-code-input"
                />
              </div>
              <div>
                <label htmlFor="hrm05-grade-name" className="mb-1 block text-xs font-medium text-slate-700">
                  Grade Name
                </label>
                <input
                  id="hrm05-grade-name"
                  value={gradeName}
                  onChange={(e) => setGradeName(e.target.value)}
                  placeholder="Grade Name"
                  required
                  className="h-10 w-full rounded-lg border border-slate-200 bg-white px-3 text-sm text-slate-900 placeholder:text-slate-400 focus:border-indigo-600 focus:outline-none focus:ring-2 focus:ring-indigo-600/20"
                  data-testid="hrm05-grade-name-input"
                />
              </div>
              <div>
                <label htmlFor="hrm05-designation-ref" className="mb-1 block text-xs font-medium text-slate-700">
                  Designation Ref
                </label>
                <input
                  id="hrm05-designation-ref"
                  value={designationRef}
                  onChange={(e) => setDesignationRef(e.target.value)}
                  placeholder="HRM-01 Designation Ref"
                  required
                  className="h-10 w-full rounded-lg border border-slate-200 bg-white px-3 text-sm text-slate-900 placeholder:text-slate-400 focus:border-indigo-600 focus:outline-none focus:ring-2 focus:ring-indigo-600/20"
                />
              </div>
              <div>
                <label htmlFor="hrm05-min-ctc" className="mb-1 block text-xs font-medium text-slate-700">
                  Min Annual CTC (₹)
                </label>
                <input
                  id="hrm05-min-ctc"
                  value={minCtc}
                  onChange={(e) => setMinCtc(e.target.value)}
                  placeholder="Min CTC"
                  required
                  className="h-10 w-full rounded-lg border border-slate-200 bg-white px-3 font-mono text-sm text-slate-900 placeholder:text-slate-400 focus:border-indigo-600 focus:outline-none focus:ring-2 focus:ring-indigo-600/20"
                />
              </div>
              <div>
                <label htmlFor="hrm05-max-ctc" className="mb-1 block text-xs font-medium text-slate-700">
                  Max Annual CTC (₹)
                </label>
                <input
                  id="hrm05-max-ctc"
                  value={maxCtc}
                  onChange={(e) => setMaxCtc(e.target.value)}
                  placeholder="Max CTC"
                  required
                  className="h-10 w-full rounded-lg border border-slate-200 bg-white px-3 font-mono text-sm text-slate-900 placeholder:text-slate-400 focus:border-indigo-600 focus:outline-none focus:ring-2 focus:ring-indigo-600/20"
                />
              </div>
              <div className="flex items-end">
                <button
                  type="submit"
                  disabled={savingGrade}
                  className="h-10 w-full rounded-lg bg-[#4F46E5] px-4 text-sm font-medium text-white hover:bg-indigo-700 disabled:opacity-50 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-indigo-600"
                  data-testid="hrm05-create-grade-btn"
                >
                  {savingGrade ? 'Saving...' : 'Save Grade'}
                </button>
              </div>
            </form>
          </section>

          {/* Optional Create Pay Component Form */}
          {showCompForm && (
            <section className="rounded-lg border border-indigo-200 bg-white p-5">
              <h2 className="mb-3 text-base font-semibold text-slate-900">Create Pay Component</h2>
              <form onSubmit={handleCreateComponent} className="grid grid-cols-1 gap-3 sm:grid-cols-2 lg:grid-cols-5">
                <div>
                  <label htmlFor="hrm05-comp-code" className="mb-1 block text-xs font-medium text-slate-700">Code</label>
                  <input
                    id="hrm05-comp-code"
                    value={compCode}
                    onChange={(e) => setCompCode(e.target.value)}
                    placeholder="e.g. SPL_ALLOW"
                    required
                    className="h-10 w-full rounded-lg border border-slate-200 px-3 font-mono text-sm"
                  />
                </div>
                <div>
                  <label htmlFor="hrm05-comp-name" className="mb-1 block text-xs font-medium text-slate-700">Name</label>
                  <input
                    id="hrm05-comp-name"
                    value={compName}
                    onChange={(e) => setCompName(e.target.value)}
                    placeholder="Special Allowance"
                    required
                    className="h-10 w-full rounded-lg border border-slate-200 px-3 text-sm"
                  />
                </div>
                <div>
                  <label htmlFor="hrm05-comp-cat" className="mb-1 block text-xs font-medium text-slate-700">Category</label>
                  <select
                    id="hrm05-comp-cat"
                    value={compCategory}
                    onChange={(e) => setCompCategory(e.target.value)}
                    className="h-10 w-full rounded-lg border border-slate-200 bg-white px-3 text-sm"
                  >
                    <option value="EARNING">EARNING</option>
                    <option value="ALLOWANCE">ALLOWANCE</option>
                    <option value="EMPLOYER_CONTRIBUTION">EMPLOYER_CONTRIBUTION</option>
                    <option value="NON_STATUTORY_DEDUCTION">NON_STATUTORY_DEDUCTION</option>
                  </select>
                </div>
                <div>
                  <label htmlFor="hrm05-comp-formula" className="mb-1 block text-xs font-medium text-slate-700">Formula</label>
                  <select
                    id="hrm05-comp-formula"
                    value={compFormula}
                    onChange={(e) => setCompFormula(e.target.value)}
                    className="h-10 w-full rounded-lg border border-slate-200 bg-white px-3 text-sm"
                  >
                    <option value="FIXED">FIXED</option>
                    <option value="PCT_OF_BASIC">PCT_OF_BASIC</option>
                    <option value="PCT_OF_GROSS">PCT_OF_GROSS</option>
                  </select>
                </div>
                <div className="flex items-end">
                  <button
                    type="submit"
                    disabled={savingComp}
                    className="h-10 w-full rounded-lg bg-[#4F46E5] px-4 text-sm font-medium text-white hover:bg-indigo-700 disabled:opacity-50"
                  >
                    {savingComp ? 'Saving...' : 'Save Component'}
                  </button>
                </div>
              </form>
            </section>
          )}

          {/* Pay Grades & Pay Components Tables */}
          <div className="grid grid-cols-1 gap-6 lg:grid-cols-12">
            <section className="rounded-lg border border-slate-200 bg-white p-5 lg:col-span-7">
              <div className="mb-4 flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
                <h2 className="text-base font-semibold text-slate-900">
                  Pay Grades (Total CTC Bands) <span className="font-mono text-xs font-normal text-slate-500">({filteredGrades.length})</span>
                </h2>
                <div className="relative">
                  <Search className="pointer-events-none absolute left-3 top-2.5 h-4 w-4 text-slate-400" aria-hidden="true" />
                  <input
                    value={search}
                    onChange={(e) => setSearch(e.target.value)}
                    placeholder="Filter code or designation..."
                    aria-label="Filter pay grades"
                    className="h-9 w-full rounded-lg border border-slate-200 bg-slate-50 pl-9 pr-3 text-xs text-slate-900 placeholder:text-slate-400 focus:border-indigo-600 focus:bg-white focus:outline-none sm:w-56"
                  />
                </div>
              </div>

              {filteredGrades.length === 0 ? (
                <Hrm05EmptyState
                  title="No pay grades match"
                  description="Create a Total CTC pay grade above to start drafting employee salary fixations."
                />
              ) : (
                <div className="overflow-x-auto">
                  <table className="w-full text-left text-sm">
                    <thead className="border-b border-slate-200 bg-slate-50 text-xs font-medium uppercase tracking-wider text-slate-500">
                      <tr>
                        <th className="px-3 py-2.5">Code</th>
                        <th className="px-3 py-2.5">Designation</th>
                        <th className="px-3 py-2.5 text-right">Min CTC / Yr</th>
                        <th className="px-3 py-2.5 text-right">Max CTC / Yr</th>
                        <th className="px-3 py-2.5">Status</th>
                      </tr>
                    </thead>
                    <tbody className="divide-y divide-slate-200">
                      {filteredGrades.map((g) => (
                        <tr key={g.id} className="hover:bg-slate-50/80">
                          <td className="px-3 py-3">
                            <div className="font-mono text-xs font-semibold text-slate-900">{g.gradeCode}</div>
                            <div className="text-xs text-slate-500">{g.name}</div>
                          </td>
                          <td className="px-3 py-3 text-xs text-slate-700">{g.designationRef}</td>
                          <td className="px-3 py-3 text-right font-mono text-xs tabular-nums text-slate-900">{formatINR(g.minCtc)}</td>
                          <td className="px-3 py-3 text-right font-mono text-xs tabular-nums text-slate-900">{formatINR(g.maxCtc)}</td>
                          <td className="px-3 py-3">
                            <StatusChip status={g.status} />
                          </td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                </div>
              )}
            </section>

            <section className="space-y-4 rounded-lg border border-slate-200 bg-white p-5 lg:col-span-5">
              <div className="flex items-center justify-between">
                <h2 className="text-base font-semibold text-slate-900">
                  Pay Components <span className="font-mono text-xs font-normal text-slate-500">({components.length})</span>
                </h2>
              </div>

              {components.length === 0 ? (
                <Hrm05EmptyState
                  title="No pay components configured"
                  description="Use New Component to define earnings, allowances, and employer contributions."
                />
              ) : (
                <div className="overflow-x-auto">
                  <table className="w-full text-left text-sm">
                    <thead className="border-b border-slate-200 bg-slate-50 text-xs font-medium uppercase tracking-wider text-slate-500">
                      <tr>
                        <th className="px-3 py-2.5">Code</th>
                        <th className="px-3 py-2.5">Category</th>
                        <th className="px-3 py-2.5">Formula</th>
                        <th className="px-3 py-2.5">Status</th>
                      </tr>
                    </thead>
                    <tbody className="divide-y divide-slate-200">
                      {components.map((c) => (
                        <tr key={c.id} className="hover:bg-slate-50/80">
                          <td className="px-3 py-2.5">
                            <div className="font-mono text-xs font-semibold text-slate-900">{c.code}</div>
                            <div className="text-[11px] text-slate-500">{c.name}</div>
                          </td>
                          <td className="px-3 py-2.5 text-xs text-slate-600">{c.category}</td>
                          <td className="px-3 py-2.5 font-mono text-xs text-slate-700">{c.formulaType}</td>
                          <td className="px-3 py-2.5">
                            <StatusChip status={c.status} />
                          </td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                </div>
              )}

              <div className="rounded-lg border border-slate-200 bg-slate-50 p-3.5">
                <div className="flex items-start gap-2.5">
                  <ShieldCheck className="mt-0.5 h-4 w-4 shrink-0 text-indigo-600" aria-hidden="true" />
                  <div className="text-xs leading-relaxed text-slate-600">
                    <span className="font-semibold text-slate-900">Statutory Rates &amp; Slabs (FIN-06 Owned):</span>{' '}
                    EPF, ESI, PT, LWF, and NPS rate tables are owned by Finance (FIN-06) per HRM05-OD-01. HRM-05 maintains employee statutory applicability flags and masked F4 identifiers only.
                  </div>
                </div>
              </div>
            </section>
          </div>
        </>
      )}
    </Hrm05DeskShell>
  );
}
