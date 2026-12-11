'use client';

import React, { useEffect, useState } from 'react';
import Link from 'next/link';

interface FixationRow {
  id: string;
  employeeId: string;
  designationRef: string;
  fixationReason: string;
  effectiveFrom: string;
  grossMonthly: string;
  totalCtcAnnual: string;
  exceptionFlag: boolean;
  salaryHoldFlag: boolean;
  status: string;
  version: number;
}

export default function PayrollFixationsWorkspacePage() {
  const [mounted, setMounted] = useState(false);
  const [fixations, setFixations] = useState<FixationRow[]>([]);
  const [basicVal, setBasicVal] = useState('50000.00');
  const [hraPct, setHraPct] = useState('40');
  const [epfPct, setEpfPct] = useState('12');
  const [employeeId, setEmployeeId] = useState('');
  const [payGradeId, setPayGradeId] = useState('');
  const [designationRef, setDesignationRef] = useState('ASSOC_PROF');
  const [effectiveFrom, setEffectiveFrom] = useState('2026-12-01');
  const [msg, setMsg] = useState<string | null>(null);
  const [preview, setPreview] = useState<{ grossMonthly: string; totalCtcMonthly: string; totalCtcAnnual: string; note?: string } | null>(null);
  const [error, setError] = useState<string | null>(null);

  const loadFixations = async () => {
    setError(null);
    try {
      const res = await fetch('/api/college/payroll-fixation/fixations', { cache: 'no-store' });
      const data = await res.json().catch(() => ({}));
      if (!res.ok) {
        setError(data.detail || `Unable to load fixations (HTTP ${res.status})`);
        return;
      }
      setFixations(data.items || []);
    } catch {
      setError('Unable to reach HRM-05 service.');
    }
  };

  useEffect(() => {
    setMounted(true);
    loadFixations();
  }, []);

  const handlePreview = async (e: React.FormEvent) => {
    e.preventDefault();
    setError(null);
    const res = await fetch('/api/college/payroll-fixation/fixations/preview', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({
        items: [
          { componentCode: 'BASIC', componentName: 'Basic Pay', category: 'EARNING', formulaType: 'FIXED', value: basicVal },
          { componentCode: 'HRA', componentName: 'HRA', category: 'ALLOWANCE', formulaType: 'PCT_OF_BASIC', value: hraPct },
          { componentCode: 'EPF_ER', componentName: 'Employer PF', category: 'EMPLOYER_CONTRIBUTION', formulaType: 'PCT_OF_BASIC', value: epfPct },
        ],
      }),
    });
    const data = await res.json().catch(() => ({}));
    if (!res.ok) {
      setError(data.detail || `Preview failed (HTTP ${res.status})`);
      return;
    }
    setPreview(data);
  };

  const handleDraftAndSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    setError(null);
    setMsg(null);
    const dRes = await fetch('/api/college/payroll-fixation/fixations', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({
        employeeId,
        payGradeId,
        designationRef,
        fixationReason: 'NEW_HIRE',
        effectiveFrom,
        items: [
          { componentCode: 'BASIC', componentName: 'Basic Pay', category: 'EARNING', formulaType: 'FIXED', value: basicVal },
          { componentCode: 'HRA', componentName: 'HRA', category: 'ALLOWANCE', formulaType: 'PCT_OF_BASIC', value: hraPct },
          { componentCode: 'EPF_ER', componentName: 'Employer PF', category: 'EMPLOYER_CONTRIBUTION', formulaType: 'PCT_OF_BASIC', value: epfPct },
        ],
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
    setMsg(`Drafted & submitted fixation ${dData.id.slice(0, 8)} (${sData.status}).`);
    loadFixations();
  };

  if (!mounted) return null;

  return (
    <div className="p-6 max-w-7xl mx-auto space-y-6" data-testid="hrm05-fixations-page">
      <div className="flex flex-wrap items-center justify-between gap-4 border-b pb-4">
        <div>
          <h1 className="text-2xl font-semibold text-slate-900">Payroll Fixation — Draft &amp; Gross/CTC Preview</h1>
          <p className="text-sm text-slate-600">
            Deterministic BigDecimal Gross &amp; Total CTC preview and effective-dated fixation register (zero net-pay/payslip math per HRM05-OD-13).
          </p>
        </div>
        <nav className="flex gap-2 text-sm">
          <Link href="/college/payroll-fixation/catalog" className="px-3 py-1.5 rounded border text-slate-700 hover:bg-slate-50">Catalog</Link>
          <Link href="/college/payroll-fixation/fixations" className="px-3 py-1.5 rounded bg-slate-900 text-white">Fixations</Link>
          <Link href="/college/payroll-fixation/approvals" className="px-3 py-1.5 rounded border text-slate-700 hover:bg-slate-50">Approvals</Link>
          <Link href="/college/payroll-fixation/batches" className="px-3 py-1.5 rounded border text-slate-700 hover:bg-slate-50">Batches</Link>
        </nav>
      </div>

      {error && (
        <div role="alert" className="p-3 rounded border border-red-200 bg-red-50 text-red-800 text-sm" data-testid="hrm05-error-banner">
          {error}
        </div>
      )}
      {msg && (
        <div className="p-3 rounded border border-emerald-200 bg-emerald-50 text-emerald-800 text-sm" data-testid="hrm05-fixation-status-banner">
          {msg}
        </div>
      )}

      <section className="rounded-lg border bg-white p-5 shadow-sm space-y-4">
        <h2 className="text-lg font-medium text-slate-900">Draft &amp; Submit Fixation</h2>
        <form onSubmit={handleDraftAndSubmit} className="grid grid-cols-1 md:grid-cols-5 gap-3">
          <input value={employeeId} onChange={(e) => setEmployeeId(e.target.value)} placeholder="Employee UUID" required className="border rounded px-3 py-2 text-sm" data-testid="hrm05-emp-id-input" />
          <input value={payGradeId} onChange={(e) => setPayGradeId(e.target.value)} placeholder="Pay Grade UUID" required className="border rounded px-3 py-2 text-sm" data-testid="hrm05-grade-id-input" />
          <input value={designationRef} onChange={(e) => setDesignationRef(e.target.value)} placeholder="Designation Ref" required className="border rounded px-3 py-2 text-sm" />
          <input value={effectiveFrom} onChange={(e) => setEffectiveFrom(e.target.value)} placeholder="YYYY-MM-DD" required className="border rounded px-3 py-2 text-sm" />
          <button type="submit" className="bg-emerald-700 text-white rounded px-4 py-2 text-sm font-medium hover:bg-emerald-800" data-testid="hrm05-draft-submit-btn">
            Draft &amp; Submit
          </button>
        </form>
      </section>

      <section className="rounded-lg border bg-white p-5 shadow-sm space-y-4">
        <h2 className="text-lg font-medium text-slate-900">Server-Side Gross &amp; Total CTC Preview</h2>
        <p className="text-xs text-slate-500">Employer-contribution lines are indicative; Finance statutory calculation is authoritative (HRM05-OD-01).</p>
        <form onSubmit={handlePreview} className="grid grid-cols-1 md:grid-cols-4 gap-3">
          <input value={basicVal} onChange={(e) => setBasicVal(e.target.value)} placeholder="Basic Monthly" className="border rounded px-3 py-2 text-sm" />
          <input value={hraPct} onChange={(e) => setHraPct(e.target.value)} placeholder="HRA % of Basic" className="border rounded px-3 py-2 text-sm" />
          <input value={epfPct} onChange={(e) => setEpfPct(e.target.value)} placeholder="Employer PF % of Basic" className="border rounded px-3 py-2 text-sm" />
          <button type="submit" className="bg-slate-900 text-white rounded px-4 py-2 text-sm font-medium hover:bg-slate-800" data-testid="hrm05-preview-btn">
            Compute Preview
          </button>
        </form>
        {preview && (
          <div className="grid grid-cols-1 md:grid-cols-3 gap-4 pt-2" data-testid="hrm05-preview-result">
            <div className="p-3 rounded bg-slate-50 border">
              <div className="text-xs text-slate-500">Gross Monthly</div>
              <div className="text-lg font-semibold">{preview.grossMonthly}</div>
            </div>
            <div className="p-3 rounded bg-slate-50 border">
              <div className="text-xs text-slate-500">Total CTC Monthly</div>
              <div className="text-lg font-semibold">{preview.totalCtcMonthly}</div>
            </div>
            <div className="p-3 rounded bg-slate-50 border">
              <div className="text-xs text-slate-500">Total CTC Annual</div>
              <div className="text-lg font-semibold">{preview.totalCtcAnnual}</div>
            </div>
          </div>
        )}
      </section>

      <section className="rounded-lg border bg-white p-5 shadow-sm">
        <h2 className="text-lg font-medium text-slate-900 mb-3">Employee Salary Fixations ({fixations.length})</h2>
        <div className="overflow-x-auto">
          <table className="w-full text-sm text-left">
            <thead className="bg-slate-50 text-slate-600 border-b">
              <tr>
                <th className="py-2 px-3">Employee Ref</th>
                <th className="py-2 px-3">Reason</th>
                <th className="py-2 px-3">Effective From</th>
                <th className="py-2 px-3">Gross / Mo</th>
                <th className="py-2 px-3">Total CTC / Yr</th>
                <th className="py-2 px-3">Status</th>
              </tr>
            </thead>
            <tbody>
              {fixations.map((f) => (
                <tr key={f.id} className="border-b last:border-0">
                  <td className="py-2 px-3 font-mono text-xs">{f.employeeId.slice(0, 8)}...</td>
                  <td className="py-2 px-3">{f.fixationReason}</td>
                  <td className="py-2 px-3">{f.effectiveFrom}</td>
                  <td className="py-2 px-3">{f.grossMonthly}</td>
                  <td className="py-2 px-3 font-medium">{f.totalCtcAnnual}</td>
                  <td className="py-2 px-3">
                    <span className="px-2 py-0.5 rounded text-xs bg-slate-100">{f.status}</span>
                    {f.exceptionFlag && <span className="ml-1 px-2 py-0.5 rounded text-xs bg-amber-100 text-amber-800">EXCEPTION</span>}
                    {f.salaryHoldFlag && <span className="ml-1 px-2 py-0.5 rounded text-xs bg-red-100 text-red-800">HOLD</span>}
                  </td>
                </tr>
              ))}
              {fixations.length === 0 && (
                <tr><td colSpan={6} className="py-4 text-center text-slate-500">No salary fixations recorded yet.</td></tr>
              )}
            </tbody>
          </table>
        </div>
      </section>
    </div>
  );
}
