'use client';

import { useEffect, useState } from 'react';

interface ClearanceRow {
  id: string;
  exitCaseId: string;
  unitCode: string;
  unitName: string;
  owningRoleCode: string;
  status: string;
  duesAmount?: string | null;
  duesDescription?: string | null;
  paymentReceiptRef?: string | null;
}

interface CampusReadinessRow {
  caseId: string;
  caseNumber: string;
  employeeNo?: string | null;
  status: string;
  approvedLwd?: string | null;
  clearedUnits: number;
  pendingUnits: number;
  duesFlaggedUnits: number;
}

const UNITS = [
  { code: 'ALL', label: 'All Units' },
  { code: 'IT_ASSETS', label: 'IT Assets (R41)' },
  { code: 'LIBRARY', label: 'Library (R21)' },
  { code: 'HOSTEL', label: 'Hostel (R22)' },
  { code: 'FACILITIES', label: 'Facilities (R24)' },
  { code: 'FINANCE', label: 'Finance (R15/R16)' },
  { code: 'ACADEMIC_DEPT', label: 'Dept / HOD (R08)' },
];

export default function ExitClearancesDeskPage() {
  const [tab, setTab] = useState<'queue' | 'readiness'>('queue');
  const [unitFilter, setUnitFilter] = useState('ALL');
  const [items, setItems] = useState<ClearanceRow[]>([]);
  const [readiness, setReadiness] = useState<CampusReadinessRow[]>([]);
  const [selected, setSelected] = useState<ClearanceRow | null>(null);
  const [banner, setBanner] = useState<string | null>(null);

  const [duesAmount, setDuesAmount] = useState('');
  const [duesDescription, setDuesDescription] = useState('');
  const [receiptRef, setReceiptRef] = useState('');
  const [remarks, setRemarks] = useState('');

  async function loadAll() {
    const [cRes, rRes] = await Promise.all([
      fetch('/api/college/exit-management/clearances', { cache: 'no-store' }),
      fetch('/api/college/exit-management/campus-offboarding', { cache: 'no-store' }),
    ]);
    if (cRes.ok) {
      const d = await cRes.json();
      setItems(Array.isArray(d.items) ? d.items : []);
    }
    if (rRes.ok) {
      const d = await rRes.json();
      setReadiness(Array.isArray(d.items) ? d.items : []);
    }
  }

  useEffect(() => {
    loadAll().catch(() => setBanner('Unable to load clearances from HRM-07 Gateway.'));
  }, []);

  async function runAction(path: string, method: string, body: Record<string, unknown>) {
    setBanner(null);
    const res = await fetch(`/api/college/exit-management/${path}`, {
      method,
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(body),
    });
    const data = await res.json();
    if (res.ok) {
      setBanner(`Clearance updated: ${data.status || 'OK'}`);
      await loadAll();
    } else {
      setBanner(data.detail || `Action failed (${res.status})`);
    }
  }

  const filtered = unitFilter === 'ALL' ? items : items.filter((i) => i.unitCode === unitFilter);

  return (
    <div className="min-h-screen bg-slate-50 p-6" data-testid="hrm07-clearances-desk-page">
      <div className="mx-auto max-w-7xl space-y-6">
        <div className="rounded-xl border border-slate-200 bg-white p-6 shadow-sm">
          <p className="text-xs font-semibold uppercase tracking-wider text-indigo-600">
            HRM-07 · Multi-Department No-Due Clearances Desk (US-036)
          </p>
          <h1 className="mt-1 text-2xl font-bold text-slate-900">No-Due Clearances (/college/exit-management/clearances)</h1>
          <p className="mt-1 text-sm text-slate-600">
            Scoped departmental sign-off (IT_ASSETS → IT Manager R41; zero R38 IAM Operator), dues flagging, R17/R05 fallback attestation, dual R17+R15 recovery approval, and R04 E1 Campus Offboarding Readiness.
          </p>
        </div>

        {banner && (
          <div className="rounded-lg border border-indigo-200 bg-indigo-50 px-4 py-3 text-sm text-indigo-900" data-testid="hrm07-clearances-banner">
            {banner}
          </div>
        )}

        <div className="flex flex-wrap items-center justify-between gap-3">
          <div className="flex gap-2">
            <button
              type="button"
              onClick={() => setTab('queue')}
              data-testid="hrm07-clearances-tab-queue"
              className={`rounded-lg px-4 py-2 text-xs font-semibold ${
                tab === 'queue' ? 'bg-indigo-600 text-white' : 'border border-slate-200 bg-white text-slate-700'
              }`}
            >
              Scoped Clearance Queue
            </button>
            <button
              type="button"
              onClick={() => setTab('readiness')}
              data-testid="hrm07-clearances-tab-readiness"
              className={`rounded-lg px-4 py-2 text-xs font-semibold ${
                tab === 'readiness' ? 'bg-indigo-600 text-white' : 'border border-slate-200 bg-white text-slate-700'
              }`}
            >
              Campus Offboarding Readiness (Tier E1 · R04)
            </button>
          </div>
        </div>

        {tab === 'queue' ? (
          <>
            <div className="flex flex-wrap gap-2" data-testid="hrm07-unit-filter-chips">
              {UNITS.map((u) => (
                <button
                  key={u.code}
                  type="button"
                  onClick={() => setUnitFilter(u.code)}
                  className={`rounded-full px-3 py-1 text-xs font-semibold ${
                    unitFilter === u.code
                      ? 'bg-slate-900 text-white'
                      : 'border border-slate-200 bg-white text-slate-600 hover:bg-slate-100'
                  }`}
                >
                  {u.label}
                </button>
              ))}
            </div>

            <div className="grid grid-cols-1 gap-6 lg:grid-cols-3">
              <div className="lg:col-span-2 rounded-xl border border-slate-200 bg-white p-5 shadow-sm">
                <table className="w-full text-left text-xs">
                  <thead className="border-b border-slate-200 text-slate-500">
                    <tr>
                      <th className="py-2">Unit</th>
                      <th className="py-2">Owning Role</th>
                      <th className="py-2">Status</th>
                      <th className="py-2">Dues</th>
                    </tr>
                  </thead>
                  <tbody className="divide-y divide-slate-100">
                    {filtered.length === 0 ? (
                      <tr>
                        <td colSpan={4} className="py-6 text-center text-slate-500">
                          No clearance items in your assigned unit/campus scope.
                        </td>
                      </tr>
                    ) : (
                      filtered.map((item) => (
                        <tr
                          key={item.id}
                          onClick={() => setSelected(item)}
                          className={`cursor-pointer hover:bg-slate-50 ${selected?.id === item.id ? 'bg-indigo-50/50' : ''}`}
                        >
                          <td className="py-2.5 font-semibold text-slate-900">{item.unitName} ({item.unitCode})</td>
                          <td className="py-2.5 font-mono text-indigo-700">{item.owningRoleCode}</td>
                          <td className="py-2.5">
                            <span className="rounded-full bg-slate-100 px-2 py-0.5 font-semibold text-slate-700">{item.status}</span>
                          </td>
                          <td className="py-2.5">{item.duesAmount ? `₹${item.duesAmount}` : '—'}</td>
                        </tr>
                      ))
                    )}
                  </tbody>
                </table>
              </div>

              <div className="rounded-xl border border-slate-200 bg-white p-5 shadow-sm" data-testid="hrm07-clearance-action-panel">
                <h2 className="text-sm font-semibold text-slate-900">Sign-Off, Fallback &amp; Dual Recovery</h2>
                {!selected ? (
                  <p className="mt-3 text-xs text-slate-500">Select a clearance item to attest, flag dues, reopen, or record fallback/recovery.</p>
                ) : (
                  <div className="mt-3 space-y-3 text-xs">
                    <div className="rounded-lg bg-slate-50 p-3">
                      <div className="font-semibold text-slate-900">{selected.unitName}</div>
                      <div>Owning Role: <strong>{selected.owningRoleCode}</strong> · Status: <strong>{selected.status}</strong></div>
                    </div>
                    <input
                      type="text"
                      placeholder="Dues amount (if DUES_FLAGGED)"
                      value={duesAmount}
                      onChange={(e) => setDuesAmount(e.target.value)}
                      className="w-full rounded-lg border border-slate-300 px-3 py-2"
                    />
                    <input
                      type="text"
                      placeholder="Dues description / receipt ref"
                      value={duesDescription || receiptRef}
                      onChange={(e) => {
                        setDuesDescription(e.target.value);
                        setReceiptRef(e.target.value);
                      }}
                      className="w-full rounded-lg border border-slate-300 px-3 py-2"
                    />
                    <input
                      type="text"
                      placeholder="Remarks / reason"
                      value={remarks}
                      onChange={(e) => setRemarks(e.target.value)}
                      className="w-full rounded-lg border border-slate-300 px-3 py-2"
                    />
                    <div className="flex flex-wrap gap-2">
                      <button
                        type="button"
                        onClick={() => runAction(`clearances/${selected.id}`, 'PATCH', { status: 'CLEARED', remarks })}
                        className="rounded-lg bg-emerald-600 px-3 py-1.5 font-semibold text-white"
                      >
                        Mark Cleared
                      </button>
                      <button
                        type="button"
                        onClick={() =>
                          runAction(`clearances/${selected.id}`, 'PATCH', {
                            status: 'DUES_FLAGGED',
                            duesAmount,
                            duesDescription,
                            remarks,
                          })
                        }
                        className="rounded-lg bg-amber-600 px-3 py-1.5 font-semibold text-white"
                      >
                        Flag Dues
                      </button>
                      <button
                        type="button"
                        onClick={() =>
                          runAction(`clearances/${selected.id}`, 'PATCH', { status: 'PENDING', reason: remarks || 'Pre-closure reopen' })
                        }
                        className="rounded-lg border border-slate-300 px-3 py-1.5 font-semibold text-slate-700"
                      >
                        Reopen
                      </button>
                      <button
                        type="button"
                        onClick={() =>
                          runAction(`clearances/${selected.id}/fallback-attest`, 'POST', {
                            reason: remarks || 'Signatory unavailable',
                            status: 'CLEARED',
                          })
                        }
                        className="rounded-lg border border-indigo-200 bg-indigo-50 px-3 py-1.5 font-semibold text-indigo-700"
                      >
                        Fallback Attest (R17/R05)
                      </button>
                      <button
                        type="button"
                        onClick={() =>
                          runAction(`clearances/${selected.id}/approve-recovery`, 'POST', {
                            remarks: remarks || 'Dual recovery approved',
                          })
                        }
                        className="rounded-lg border border-rose-200 bg-rose-50 px-3 py-1.5 font-semibold text-rose-700"
                      >
                        Approve Dual Recovery
                      </button>
                    </div>
                  </div>
                )}
              </div>
            </div>
          </>
        ) : (
          <div className="rounded-xl border border-slate-200 bg-white p-5 shadow-sm" data-testid="hrm07-r04-e1-readiness">
            <h2 className="text-sm font-semibold text-slate-900">Campus Offboarding Readiness (Tier E1 Only · US-031)</h2>
            <p className="mt-1 text-xs text-slate-500">
              Strictly tier E1 fields for College Admin (R04): case status, approved LWD, and aggregate unit counts. Zero E2/E3 data.
            </p>
            <div className="mt-4 overflow-x-auto">
              <table className="w-full text-left text-xs">
                <thead className="border-b border-slate-200 text-slate-500">
                  <tr>
                    <th className="py-2">Case #</th>
                    <th className="py-2">Status</th>
                    <th className="py-2">Approved LWD</th>
                    <th className="py-2">Cleared</th>
                    <th className="py-2">Pending</th>
                    <th className="py-2">Flagged</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-100">
                  {readiness.length === 0 ? (
                    <tr>
                      <td colSpan={6} className="py-6 text-center text-slate-500">No campus offboarding cases found.</td>
                    </tr>
                  ) : (
                    readiness.map((r) => (
                      <tr key={r.caseId}>
                        <td className="py-2 font-mono font-semibold text-indigo-700">{r.caseNumber}</td>
                        <td className="py-2">{r.status}</td>
                        <td className="py-2">{r.approvedLwd || '—'}</td>
                        <td className="py-2 text-emerald-700 font-semibold">{r.clearedUnits}</td>
                        <td className="py-2 text-amber-700 font-semibold">{r.pendingUnits}</td>
                        <td className="py-2 text-rose-700 font-semibold">{r.duesFlaggedUnits}</td>
                      </tr>
                    ))
                  )}
                </tbody>
              </table>
            </div>
          </div>
        )}
      </div>
    </div>
  );
}
