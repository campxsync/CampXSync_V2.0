'use client';

import React, { useEffect, useState } from 'react';
import Link from 'next/link';

interface PendingFixation {
  id: string;
  employeeId: string;
  designationRef: string;
  fixationReason: string;
  effectiveFrom: string;
  totalCtcAnnual: string;
  exceptionFlag: boolean;
  status: string;
}

export default function PayrollApprovalsPage() {
  const [mounted, setMounted] = useState(false);
  const [queue, setQueue] = useState<PendingFixation[]>([]);
  const [error, setError] = useState<string | null>(null);
  const [msg, setMsg] = useState<string | null>(null);

  const loadQueue = async () => {
    setError(null);
    try {
      const res = await fetch('/api/college/payroll-fixation/fixations', { cache: 'no-store' });
      const data = await res.json().catch(() => ({}));
      if (!res.ok) {
        setError(data.detail || `Unable to load approval queue (HTTP ${res.status})`);
        return;
      }
      const all: PendingFixation[] = data.items || [];
      setQueue(all.filter((f) => f.status === 'PENDING_HR_REVIEW' || f.status === 'PENDING_APPROVAL'));
    } catch {
      setError('Unable to reach HRM-05 approval queue.');
    }
  };

  useEffect(() => {
    setMounted(true);
    loadQueue();
  }, []);

  const act = async (id: string, action: 'hr-review' | 'approve') => {
    setError(null);
    setMsg(null);
    const res = await fetch(`/api/college/payroll-fixation/fixations/${id}/${action}`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json', 'Idempotency-Key': `${action}-${id}-${Date.now()}` },
      body: '{}',
    });
    const data = await res.json().catch(() => ({}));
    if (!res.ok) {
      setError(data.detail || `Action ${action} rejected (HTTP ${res.status})`);
      return;
    }
    setMsg(`Fixation ${id.slice(0, 8)} transitioned to ${data.status}.`);
    loadQueue();
  };

  if (!mounted) return null;

  return (
    <div className="p-6 max-w-7xl mx-auto space-y-6" data-testid="hrm05-approvals-page">
      <div className="flex flex-wrap items-center justify-between gap-4 border-b pb-4">
        <div>
          <h1 className="text-2xl font-semibold text-slate-900">Payroll Fixation — 2-Stage SoD Approval Queue</h1>
          <p className="text-sm text-slate-600">
            Stage-1 HR Manager (R17) verification and Stage-2 Principal (R05) approval with full actor disjointness (D-RBAC-M13).
          </p>
        </div>
        <nav className="flex gap-2 text-sm">
          <Link href="/college/payroll-fixation/catalog" className="px-3 py-1.5 rounded border text-slate-700 hover:bg-slate-50">Catalog</Link>
          <Link href="/college/payroll-fixation/fixations" className="px-3 py-1.5 rounded border text-slate-700 hover:bg-slate-50">Fixations</Link>
          <Link href="/college/payroll-fixation/approvals" className="px-3 py-1.5 rounded bg-slate-900 text-white">Approvals</Link>
          <Link href="/college/payroll-fixation/batches" className="px-3 py-1.5 rounded border text-slate-700 hover:bg-slate-50">Batches</Link>
        </nav>
      </div>

      {error && <div role="alert" className="p-3 rounded border border-red-200 bg-red-50 text-red-800 text-sm">{error}</div>}
      {msg && <div className="p-3 rounded border border-emerald-200 bg-emerald-50 text-emerald-800 text-sm">{msg}</div>}

      <section className="rounded-lg border bg-white p-5 shadow-sm">
        <h2 className="text-lg font-medium text-slate-900 mb-3">Pending Approvals ({queue.length})</h2>
        <div className="overflow-x-auto">
          <table className="w-full text-sm text-left">
            <thead className="bg-slate-50 text-slate-600 border-b">
              <tr>
                <th className="py-2 px-3">Employee</th>
                <th className="py-2 px-3">Reason</th>
                <th className="py-2 px-3">Effective From</th>
                <th className="py-2 px-3">Total CTC / Yr</th>
                <th className="py-2 px-3">Stage</th>
                <th className="py-2 px-3">Action</th>
              </tr>
            </thead>
            <tbody>
              {queue.map((f) => (
                <tr key={f.id} className="border-b last:border-0">
                  <td className="py-2 px-3 font-mono text-xs">{f.employeeId.slice(0, 8)}...</td>
                  <td className="py-2 px-3">{f.fixationReason}</td>
                  <td className="py-2 px-3">{f.effectiveFrom}</td>
                  <td className="py-2 px-3 font-medium">{f.totalCtcAnnual}</td>
                  <td className="py-2 px-3">
                    <span className="px-2 py-0.5 rounded text-xs bg-blue-50 text-blue-800">{f.status}</span>
                    {f.exceptionFlag && <span className="ml-1 px-2 py-0.5 rounded text-xs bg-amber-100 text-amber-800">OUT-OF-BAND</span>}
                  </td>
                  <td className="py-2 px-3">
                    {f.status === 'PENDING_HR_REVIEW' ? (
                      <button onClick={() => act(f.id, 'hr-review')} className="px-3 py-1 rounded bg-slate-800 text-white text-xs">HR Review (R17)</button>
                    ) : (
                      <button onClick={() => act(f.id, 'approve')} className="px-3 py-1 rounded bg-emerald-700 text-white text-xs">Approve (R05)</button>
                    )}
                  </td>
                </tr>
              ))}
              {queue.length === 0 && (
                <tr><td colSpan={6} className="py-4 text-center text-slate-500">No pending fixations awaiting review or approval.</td></tr>
              )}
            </tbody>
          </table>
        </div>
      </section>
    </div>
  );
}
