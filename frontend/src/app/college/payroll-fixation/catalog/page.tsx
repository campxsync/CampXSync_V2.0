'use client';

import React, { useEffect, useState } from 'react';
import Link from 'next/link';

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

interface StatutorySlab {
  id: string;
  slabType: string;
  stateCode?: string | null;
  slabVersion: string;
  effectiveFrom: string;
  status: string;
}

export default function PayrollFixationCatalogPage() {
  const [mounted, setMounted] = useState(false);
  const [components, setComponents] = useState<PayComponent[]>([]);
  const [grades, setGrades] = useState<PayGrade[]>([]);
  const [slabs, setSlabs] = useState<StatutorySlab[]>([]);
  const [error, setError] = useState<string | null>(null);
  const [statusMsg, setStatusMsg] = useState<string | null>(null);

  const [gradeCode, setGradeCode] = useState('');
  const [gradeName, setGradeName] = useState('');
  const [designationRef, setDesignationRef] = useState('ASSOC_PROF');
  const [minCtc, setMinCtc] = useState('600000.00');
  const [maxCtc, setMaxCtc] = useState('1400000.00');

  const loadAll = async () => {
    setError(null);
    try {
      const [cRes, gRes, sRes] = await Promise.all([
        fetch('/api/college/payroll-fixation/pay-components', { cache: 'no-store' }),
        fetch('/api/college/payroll-fixation/pay-grades', { cache: 'no-store' }),
        fetch('/api/college/payroll-fixation/statutory-slabs', { cache: 'no-store' }),
      ]);
      if (cRes.ok) setComponents((await cRes.json()).items || []);
      if (gRes.ok) setGrades((await gRes.json()).items || []);
      if (sRes.ok) setSlabs((await sRes.json()).items || []);
      if (!gRes.ok) {
        const body = await gRes.json().catch(() => ({}));
        setError(body.detail || `Catalog unavailable (HTTP ${gRes.status})`);
      }
    } catch {
      setError('Unable to reach HRM-05 Payroll Fixation Service via Gateway.');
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
    const res = await fetch('/api/college/payroll-fixation/pay-grades', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ gradeCode, name: gradeName, designationRef, minCtc, maxCtc }),
    });
    const data = await res.json().catch(() => ({}));
    if (!res.ok) {
      setError(data.detail || `Failed to create pay grade (HTTP ${res.status})`);
      return;
    }
    setStatusMsg(`Created pay grade ${data.gradeCode} (Total CTC band).`);
    setGradeCode('');
    setGradeName('');
    loadAll();
  };

  if (!mounted) return null;

  return (
    <div className="p-6 max-w-7xl mx-auto space-y-6" data-testid="hrm05-catalog-page">
      <div className="flex flex-wrap items-center justify-between gap-4 border-b pb-4">
        <div>
          <h1 className="text-2xl font-semibold text-slate-900">Payroll Fixation — Pay Catalog &amp; Statutory Slabs</h1>
          <p className="text-sm text-slate-600">
            HRM-05 authoritative pay components, versioned Total CTC pay grades (HRM05-OD-08), and campus-state statutory slabs.
          </p>
        </div>
        <nav className="flex gap-2 text-sm">
          <Link href="/college/payroll-fixation/catalog" className="px-3 py-1.5 rounded bg-slate-900 text-white">Catalog</Link>
          <Link href="/college/payroll-fixation/fixations" className="px-3 py-1.5 rounded border text-slate-700 hover:bg-slate-50">Fixations</Link>
          <Link href="/college/payroll-fixation/approvals" className="px-3 py-1.5 rounded border text-slate-700 hover:bg-slate-50">Approvals</Link>
          <Link href="/college/payroll-fixation/batches" className="px-3 py-1.5 rounded border text-slate-700 hover:bg-slate-50">Batches</Link>
        </nav>
      </div>

      {error && (
        <div role="alert" className="p-3 rounded border border-red-200 bg-red-50 text-red-800 text-sm" data-testid="hrm05-error-banner">
          {error}
        </div>
      )}
      {statusMsg && (
        <div className="p-3 rounded border border-emerald-200 bg-emerald-50 text-emerald-800 text-sm" data-testid="hrm05-status-banner">
          {statusMsg}
        </div>
      )}

      <section className="rounded-lg border bg-white p-5 shadow-sm">
        <h2 className="text-lg font-medium text-slate-900 mb-3">Create Pay Grade (Total CTC Band)</h2>
        <form onSubmit={handleCreateGrade} className="grid grid-cols-1 md:grid-cols-6 gap-3">
          <input value={gradeCode} onChange={(e) => setGradeCode(e.target.value)} placeholder="Grade Code (e.g. FAC-G3)" required className="border rounded px-3 py-2 text-sm" />
          <input value={gradeName} onChange={(e) => setGradeName(e.target.value)} placeholder="Grade Name" required className="border rounded px-3 py-2 text-sm" />
          <input value={designationRef} onChange={(e) => setDesignationRef(e.target.value)} placeholder="HRM-01 Designation Ref" required className="border rounded px-3 py-2 text-sm" />
          <input value={minCtc} onChange={(e) => setMinCtc(e.target.value)} placeholder="Min CTC" required className="border rounded px-3 py-2 text-sm" />
          <input value={maxCtc} onChange={(e) => setMaxCtc(e.target.value)} placeholder="Max CTC" required className="border rounded px-3 py-2 text-sm" />
          <button type="submit" className="bg-slate-900 text-white rounded px-4 py-2 text-sm font-medium hover:bg-slate-800" data-testid="hrm05-create-grade-btn">
            Save Grade
          </button>
        </form>
      </section>

      <div className="grid grid-cols-1 lg:grid-cols-2 gap-6">
        <section className="rounded-lg border bg-white p-5 shadow-sm">
          <h2 className="text-lg font-medium text-slate-900 mb-3">Pay Grades ({grades.length})</h2>
          <div className="overflow-x-auto">
            <table className="w-full text-sm text-left">
              <thead className="bg-slate-50 text-slate-600 border-b">
                <tr>
                  <th className="py-2 px-3">Code</th>
                  <th className="py-2 px-3">Designation</th>
                  <th className="py-2 px-3">Min CTC</th>
                  <th className="py-2 px-3">Max CTC</th>
                  <th className="py-2 px-3">Status</th>
                </tr>
              </thead>
              <tbody>
                {grades.map((g) => (
                  <tr key={g.id} className="border-b last:border-0">
                    <td className="py-2 px-3 font-medium">{g.gradeCode}</td>
                    <td className="py-2 px-3">{g.designationRef}</td>
                    <td className="py-2 px-3">{g.minCtc}</td>
                    <td className="py-2 px-3">{g.maxCtc}</td>
                    <td className="py-2 px-3">{g.status}</td>
                  </tr>
                ))}
                {grades.length === 0 && (
                  <tr><td colSpan={5} className="py-4 text-center text-slate-500">No pay grades configured yet.</td></tr>
                )}
              </tbody>
            </table>
          </div>
        </section>

        <section className="rounded-lg border bg-white p-5 shadow-sm">
          <h2 className="text-lg font-medium text-slate-900 mb-3">Pay Components ({components.length}) &amp; Statutory Slabs ({slabs.length})</h2>
          <div className="space-y-4">
            <div className="overflow-x-auto">
              <table className="w-full text-sm text-left">
                <thead className="bg-slate-50 text-slate-600 border-b">
                  <tr>
                    <th className="py-2 px-3">Code</th>
                    <th className="py-2 px-3">Category</th>
                    <th className="py-2 px-3">Formula</th>
                    <th className="py-2 px-3">Rounding</th>
                  </tr>
                </thead>
                <tbody>
                  {components.map((c) => (
                    <tr key={c.id} className="border-b last:border-0">
                      <td className="py-2 px-3 font-medium">{c.code}</td>
                      <td className="py-2 px-3">{c.category}</td>
                      <td className="py-2 px-3">{c.formulaType}</td>
                      <td className="py-2 px-3">{c.roundingMode}:{c.roundingScale}</td>
                    </tr>
                  ))}
                  {components.length === 0 && (
                    <tr><td colSpan={4} className="py-3 text-center text-slate-500">No components yet.</td></tr>
                  )}
                </tbody>
              </table>
            </div>
            <div className="border-t pt-3">
              <h3 className="text-sm font-medium text-slate-700 mb-2">Statutory Slabs (EPF / ESI / Campus-State PT)</h3>
              <ul className="text-sm space-y-1">
                {slabs.map((s) => (
                  <li key={s.id} className="flex justify-between py-1 border-b last:border-0">
                    <span className="font-medium">{s.slabType}{s.stateCode ? ` (${s.stateCode})` : ''} — {s.slabVersion}</span>
                    <span className="text-slate-500">{s.effectiveFrom}</span>
                  </li>
                ))}
                {slabs.length === 0 && <li className="text-slate-500">No statutory slabs configured yet.</li>}
              </ul>
            </div>
          </div>
        </section>
      </div>
    </div>
  );
}
