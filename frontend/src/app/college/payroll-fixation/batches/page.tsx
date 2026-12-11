'use client';

import React, { useEffect, useState } from 'react';
import Link from 'next/link';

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
}

export default function PayrollBatchesPage() {
  const [mounted, setMounted] = useState(false);
  const [batches, setBatches] = useState<BatchRow[]>([]);
  const [campusId, setCampusId] = useState('');
  const [payPeriod, setPayPeriod] = useState('2026-12');
  const [batchType, setBatchType] = useState('SUPPLEMENTARY');
  const [error, setError] = useState<string | null>(null);
  const [msg, setMsg] = useState<string | null>(null);

  const loadBatches = async () => {
    setError(null);
    try {
      const res = await fetch('/api/college/payroll-fixation/batches', { cache: 'no-store' });
      const data = await res.json().catch(() => ({}));
      if (!res.ok) {
        setError(data.detail || `Unable to load batches (HTTP ${res.status})`);
        return;
      }
      setBatches(data.items || []);
    } catch {
      setError('Unable to reach HRM-05 batches endpoint.');
    }
  };

  useEffect(() => {
    setMounted(true);
    loadBatches();
  }, []);

  const handleCreateBatch = async (e: React.FormEvent) => {
    e.preventDefault();
    setError(null);
    setMsg(null);
    const res = await fetch('/api/college/payroll-fixation/batches', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ campusId, payPeriod, batchType }),
    });
    const data = await res.json().catch(() => ({}));
    if (!res.ok) {
      setError(data.detail || `Create batch failed (HTTP ${res.status})`);
      return;
    }
    setMsg(`Created ${data.batchType} batch #${data.sequenceNo} for ${data.payPeriod}.`);
    loadBatches();
  };

  const handleSeal = async (batchId: string) => {
    setError(null);
    setMsg(null);
    const res = await fetch(`/api/college/payroll-fixation/batches/${batchId}/seal`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json', 'Idempotency-Key': `seal-${batchId}-${Date.now()}` },
      body: '{}',
    });
    const data = await res.json().catch(() => ({}));
    if (!res.ok) {
      setError(data.detail || `Seal failed (HTTP ${res.status})`);
      return;
    }
    setMsg(`Batch sealed (${data.employeeCount} employees; SHA-256 ${String(data.canonicalSha256 || '').slice(0, 12)}...).`);
    loadBatches();
  };

  if (!mounted) return null;

  return (
    <div className="p-6 max-w-7xl mx-auto space-y-6" data-testid="hrm05-batches-page">
      <div className="flex flex-wrap items-center justify-between gap-4 border-b pb-4">
        <div>
          <h1 className="text-2xl font-semibold text-slate-900">Payroll Fixation — Monthly &amp; Supplementary Batches</h1>
          <p className="text-sm text-slate-600">
            Consolidate and seal REGULAR &amp; SUPPLEMENTARY batches into append-only fixation_snapshots for FIN-06 consumption (HRM05-OD-14).
          </p>
        </div>
        <nav className="flex gap-2 text-sm">
          <Link href="/college/payroll-fixation/catalog" className="px-3 py-1.5 rounded border text-slate-700 hover:bg-slate-50">Catalog</Link>
          <Link href="/college/payroll-fixation/fixations" className="px-3 py-1.5 rounded border text-slate-700 hover:bg-slate-50">Fixations</Link>
          <Link href="/college/payroll-fixation/approvals" className="px-3 py-1.5 rounded border text-slate-700 hover:bg-slate-50">Approvals</Link>
          <Link href="/college/payroll-fixation/batches" className="px-3 py-1.5 rounded bg-slate-900 text-white">Batches</Link>
        </nav>
      </div>

      {error && <div role="alert" className="p-3 rounded border border-red-200 bg-red-50 text-red-800 text-sm">{error}</div>}
      {msg && <div className="p-3 rounded border border-emerald-200 bg-emerald-50 text-emerald-800 text-sm" data-testid="hrm05-batch-status-banner">{msg}</div>}

      <section className="rounded-lg border bg-white p-5 shadow-sm">
        <h2 className="text-lg font-medium text-slate-900 mb-3">Create Payroll Fixation Batch</h2>
        <form onSubmit={handleCreateBatch} className="grid grid-cols-1 md:grid-cols-4 gap-3">
          <input value={campusId} onChange={(e) => setCampusId(e.target.value)} placeholder="Campus UUID" required className="border rounded px-3 py-2 text-sm" data-testid="hrm05-batch-campus-input" />
          <input value={payPeriod} onChange={(e) => setPayPeriod(e.target.value)} placeholder="YYYY-MM" required className="border rounded px-3 py-2 text-sm" data-testid="hrm05-batch-period-input" />
          <select value={batchType} onChange={(e) => setBatchType(e.target.value)} className="border rounded px-3 py-2 text-sm">
            <option value="REGULAR">REGULAR</option>
            <option value="SUPPLEMENTARY">SUPPLEMENTARY</option>
          </select>
          <button type="submit" className="bg-slate-900 text-white rounded px-4 py-2 text-sm font-medium hover:bg-slate-800" data-testid="hrm05-create-batch-btn">
            Create Batch
          </button>
        </form>
      </section>

      <section className="rounded-lg border bg-white p-5 shadow-sm">
        <h2 className="text-lg font-medium text-slate-900 mb-3">Fixation Batches ({batches.length})</h2>
        <div className="overflow-x-auto">
          <table className="w-full text-sm text-left">
            <thead className="bg-slate-50 text-slate-600 border-b">
              <tr>
                <th className="py-2 px-3">Pay Period</th>
                <th className="py-2 px-3">Type</th>
                <th className="py-2 px-3">Seq</th>
                <th className="py-2 px-3">Employees</th>
                <th className="py-2 px-3">Status</th>
                <th className="py-2 px-3">Canonical SHA-256</th>
                <th className="py-2 px-3">Action</th>
              </tr>
            </thead>
            <tbody>
              {batches.map((b) => (
                <tr key={b.id} className="border-b last:border-0">
                  <td className="py-2 px-3 font-medium">{b.payPeriod}</td>
                  <td className="py-2 px-3">{b.batchType}</td>
                  <td className="py-2 px-3">#{b.sequenceNo}</td>
                  <td className="py-2 px-3">{b.employeeCount}</td>
                  <td className="py-2 px-3"><span className="px-2 py-0.5 rounded text-xs bg-slate-100">{b.status}</span></td>
                  <td className="py-2 px-3 font-mono text-xs">{b.canonicalSha256 ? `${b.canonicalSha256.slice(0, 16)}...` : '—'}</td>
                  <td className="py-2 px-3">
                    {b.status !== 'SEALED' ? (
                      <button onClick={() => handleSeal(b.id)} className="px-3 py-1 rounded bg-slate-900 text-white text-xs">Seal Batch</button>
                    ) : (
                      <span className="text-xs text-emerald-700 font-medium">Ready for FIN-06</span>
                    )}
                  </td>
                </tr>
              ))}
              {batches.length === 0 && (
                <tr><td colSpan={7} className="py-4 text-center text-slate-500">No batches created yet.</td></tr>
              )}
            </tbody>
          </table>
        </div>
      </section>
    </div>
  );
}
