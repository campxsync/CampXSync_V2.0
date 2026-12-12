'use client';

import { useEffect, useState } from 'react';
import { RecruitmentNav } from '@/components/hrm06/RecruitmentNav';

interface Requisition {
  id: string;
  requisitionCode: string;
  title: string;
  designationRef: string;
  employmentType: string;
  staffCategory: string;
  approvedVacancies: number;
  reservedVacancies: number;
  filledVacancies: number;
  status: string;
}

export default function Hrm06RequisitionsPage() {
  const [items, setItems] = useState<Requisition[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [title, setTitle] = useState('');
  const [designationRef, setDesignationRef] = useState('ASST_PROF');
  const [employmentType, setEmploymentType] = useState('REGULAR');
  const [vacancies, setVacancies] = useState(1);

  async function load() {
    setLoading(true);
    setError(null);
    try {
      const res = await fetch('/api/hrm/06/requisitions', { cache: 'no-store' });
      const data = await res.json();
      if (!res.ok) throw new Error(data.detail || 'Failed to load requisitions');
      setItems(Array.isArray(data.items) ? data.items : []);
    } catch (e: unknown) {
      setError(e instanceof Error ? e.message : 'Unable to load requisitions');
    } finally {
      setLoading(false);
    }
  }

  useEffect(() => {
    load();
  }, []);

  async function handleCreate(e: React.FormEvent) {
    e.preventDefault();
    setError(null);
    const res = await fetch('/api/hrm/06/requisitions', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({
        title,
        designationRef,
        employmentType,
        staffCategory: 'TEACHING',
        postType: 'NEW_POST',
        approvedVacancies: vacancies,
      }),
    });
    const data = await res.json();
    if (!res.ok) {
      setError(data.detail || 'Failed to create requisition');
      return;
    }
    setTitle('');
    await load();
  }

  return (
    <div className="min-h-screen bg-slate-50" data-testid="hrm06-requisitions-page">
      <RecruitmentNav />
      <div className="mx-auto max-w-7xl space-y-6 p-6">
        <form onSubmit={handleCreate} className="grid grid-cols-1 gap-4 rounded-xl border border-slate-200 bg-white p-5 shadow-sm md:grid-cols-5">
          <input
            data-testid="hrm06-req-title"
            value={title}
            onChange={(e) => setTitle(e.target.value)}
            placeholder="Position title (e.g. Assistant Professor - AI)"
            required
            className="rounded-lg border border-slate-300 px-3 py-2 text-sm md:col-span-2"
          />
          <input
            data-testid="hrm06-req-designation"
            value={designationRef}
            onChange={(e) => setDesignationRef(e.target.value)}
            placeholder="HRM-01 Designation Ref"
            className="rounded-lg border border-slate-300 px-3 py-2 text-sm"
          />
          <select
            data-testid="hrm06-req-emptype"
            value={employmentType}
            onChange={(e) => setEmploymentType(e.target.value)}
            className="rounded-lg border border-slate-300 px-3 py-2 text-sm"
          >
            <option value="REGULAR">REGULAR</option>
            <option value="CONTRACT">CONTRACT</option>
            <option value="PROBATION">PROBATION</option>
            <option value="GUEST">GUEST</option>
            <option value="VISITING">VISITING</option>
          </select>
          <div className="flex gap-2">
            <input
              type="number"
              min={1}
              value={vacancies}
              onChange={(e) => setVacancies(Number(e.target.value))}
              className="w-20 rounded-lg border border-slate-300 px-3 py-2 text-sm tabular-nums"
            />
            <button
              type="submit"
              data-testid="hrm06-req-submit"
              className="flex-1 rounded-lg bg-indigo-600 px-4 py-2 text-sm font-medium text-white hover:bg-indigo-700"
            >
              Create Requisition
            </button>
          </div>
        </form>

        {error && (
          <div className="rounded-lg border border-amber-200 bg-amber-50 px-4 py-3 text-sm text-amber-800">
            {error}
          </div>
        )}

        <div className="overflow-hidden rounded-xl border border-slate-200 bg-white shadow-sm">
          <table className="min-w-full divide-y divide-slate-200 text-sm">
            <thead className="bg-slate-50 text-left text-xs font-semibold uppercase tracking-wider text-slate-500">
              <tr>
                <th className="px-4 py-3">Code</th>
                <th className="px-4 py-3">Title &amp; Designation</th>
                <th className="px-4 py-3">Type</th>
                <th className="px-4 py-3">Vacancy Lock (Res / Fill / App)</th>
                <th className="px-4 py-3">Status</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-100">
              {loading ? (
                <tr><td colSpan={5} className="px-4 py-8 text-center text-slate-400">Loading requisitions via Gateway...</td></tr>
              ) : items.length === 0 ? (
                <tr><td colSpan={5} className="px-4 py-8 text-center text-slate-400">No requisitions yet. Create one above.</td></tr>
              ) : (
                items.map((r) => (
                  <tr key={r.id} className="hover:bg-slate-50">
                    <td className="px-4 py-3 font-mono text-xs text-slate-700">{r.requisitionCode}</td>
                    <td className="px-4 py-3">
                      <div className="font-medium text-slate-900">{r.title}</div>
                      <div className="text-xs text-slate-500">{r.designationRef} · {r.staffCategory}</div>
                    </td>
                    <td className="px-4 py-3 text-xs font-medium text-slate-600">{r.employmentType}</td>
                    <td className="px-4 py-3 font-mono text-xs tabular-nums text-slate-700">
                      {r.reservedVacancies} / {r.filledVacancies} / {r.approvedVacancies}
                    </td>
                    <td className="px-4 py-3">
                      <span className="inline-flex rounded-full bg-indigo-50 px-2.5 py-0.5 text-xs font-semibold text-indigo-700">
                        {r.status}
                      </span>
                    </td>
                  </tr>
                ))
              )}
            </tbody>
          </table>
        </div>
      </div>
    </div>
  );
}
