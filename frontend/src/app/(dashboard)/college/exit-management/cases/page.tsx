'use client';

import { useEffect, useState } from 'react';

interface ExitCaseRow {
  id: string;
  caseNumber: string;
  employeeId: string;
  employeeNo?: string | null;
  separationType: string;
  status: string;
  proposedLwd?: string | null;
  approvedLwd?: string | null;
  rowVersion: number;
}

interface UpcomingRow {
  employeeId: string;
  employeeNo?: string;
  type: string;
  expectedDate?: string;
}

interface DelegationRow {
  id: string;
  delegateUserId: string;
  delegateRole: string;
  delegationType: string;
  status: string;
  endsAt: string;
}

export default function ExitCasesConsolePage() {
  const [tab, setTab] = useState<'cases' | 'upcoming' | 'delegations'>('cases');
  const [cases, setCases] = useState<ExitCaseRow[]>([]);
  const [upcoming, setUpcoming] = useState<UpcomingRow[]>([]);
  const [delegations, setDelegations] = useState<DelegationRow[]>([]);
  const [statusFilter, setStatusFilter] = useState('ALL');
  const [selected, setSelected] = useState<ExitCaseRow | null>(null);
  const [banner, setBanner] = useState<string | null>(null);

  // Action inputs
  const [newLwd, setNewLwd] = useState('');
  const [actionReason, setActionReason] = useState('');
  const [delegateUserId, setDelegateUserId] = useState('');
  const [delegateRole, setDelegateRole] = useState('VICE_PRINCIPAL');
  const [delegationType, setDelegationType] = useState('TIME_BOUND');

  async function loadAll() {
    const [cRes, uRes, dRes] = await Promise.all([
      fetch('/api/college/exit-management/cases', { cache: 'no-store' }),
      fetch('/api/college/exit-management/worklist/upcoming-separations?days=90', { cache: 'no-store' }),
      fetch('/api/college/exit-management/delegations', { cache: 'no-store' }),
    ]);
    if (cRes.ok) {
      const d = await cRes.json();
      setCases(Array.isArray(d.items) ? d.items : []);
    }
    if (uRes.ok) {
      const d = await uRes.json();
      setUpcoming(Array.isArray(d.items) ? d.items : []);
    }
    if (dRes.ok) {
      const d = await dRes.json();
      setDelegations(Array.isArray(d.items) ? d.items : []);
    }
  }

  useEffect(() => {
    loadAll().catch(() => setBanner('Unable to load separation cases from HRM-07 Gateway.'));
  }, []);

  async function runCaseAction(path: string, method: string, payload: Record<string, unknown>, ifMatch?: number) {
    setBanner(null);
    const headers: Record<string, string> = {
      'Content-Type': 'application/json',
      'Idempotency-Key': `act-${Date.now()}`,
    };
    if (ifMatch !== undefined) headers['If-Match'] = String(ifMatch);
    const res = await fetch(`/api/college/exit-management/${path}`, {
      method,
      headers,
      body: JSON.stringify(payload),
    });
    const data = await res.json();
    if (res.ok) {
      setBanner(`Action succeeded: ${data.status || 'OK'}`);
      await loadAll();
    } else {
      setBanner(data.detail || `Action failed (${res.status})`);
    }
  }

  async function handleCreateDelegation() {
    await runCaseAction('delegations', 'POST', {
      delegateUserId,
      delegateRole,
      delegationType,
      reason: actionReason || 'Principal delegation',
    });
  }

  const filteredCases = statusFilter === 'ALL' ? cases : cases.filter((c) => c.status === statusFilter);

  return (
    <div className="min-h-screen bg-slate-50 p-6" data-testid="hrm07-cases-console-page">
      <div className="mx-auto max-w-7xl space-y-6">
        <div className="rounded-xl border border-slate-200 bg-white p-6 shadow-sm">
          <p className="text-xs font-semibold uppercase tracking-wider text-indigo-600">
            HRM-07 · Separation Cases &amp; Approvals Console (US-035)
          </p>
          <h1 className="mt-1 text-2xl font-bold text-slate-900">Separation Cases (/college/exit-management/cases)</h1>
          <p className="mt-1 text-sm text-slate-600">
            Manage all 10 separation types, HOD review, R05/Delegate/R17 approvals (TERMINATION &amp; ABSCONDING strictly R05 or active delegate ONLY), IST LWD edits, and R05 delegations.
          </p>
        </div>

        {/* KPI Strip */}
        <div className="grid grid-cols-2 gap-4 sm:grid-cols-4" data-testid="hrm07-cases-kpi-strip">
          <div className="rounded-xl border border-slate-200 bg-white p-4 shadow-sm">
            <div className="text-xs text-slate-500">Total Cases</div>
            <div className="mt-1 text-2xl font-bold text-slate-900">{cases.length}</div>
          </div>
          <div className="rounded-xl border border-slate-200 bg-white p-4 shadow-sm">
            <div className="text-xs text-slate-500">Pending HOD / Approval</div>
            <div className="mt-1 text-2xl font-bold text-indigo-600">
              {cases.filter((c) => c.status === 'SUBMITTED' || c.status === 'PENDING_PRINCIPAL_APPROVAL').length}
            </div>
          </div>
          <div className="rounded-xl border border-slate-200 bg-white p-4 shadow-sm">
            <div className="text-xs text-slate-500">Upcoming 90d Worklist</div>
            <div className="mt-1 text-2xl font-bold text-amber-600">{upcoming.length}</div>
          </div>
          <div className="rounded-xl border border-slate-200 bg-white p-4 shadow-sm">
            <div className="text-xs text-slate-500">Active R05 Delegations</div>
            <div className="mt-1 text-2xl font-bold text-emerald-600">
              {delegations.filter((d) => d.status === 'ACTIVE').length}
            </div>
          </div>
        </div>

        {banner && (
          <div className="rounded-lg border border-indigo-200 bg-indigo-50 px-4 py-3 text-sm text-indigo-900" data-testid="hrm07-cases-banner">
            {banner}
          </div>
        )}

        {/* Tabs */}
        <div className="flex gap-2">
          {(['cases', 'upcoming', 'delegations'] as const).map((t) => (
            <button
              key={t}
              type="button"
              onClick={() => setTab(t)}
              data-testid={`hrm07-cases-tab-${t}`}
              className={`rounded-lg px-4 py-2 text-xs font-semibold ${
                tab === t ? 'bg-indigo-600 text-white' : 'border border-slate-200 bg-white text-slate-700'
              }`}
            >
              {t === 'cases' ? 'Active Cases' : t === 'upcoming' ? 'Upcoming Separations (90d)' : 'R05 Delegations'}
            </button>
          ))}
        </div>

        {tab === 'cases' && (
          <div className="grid grid-cols-1 gap-6 lg:grid-cols-3">
            <div className="lg:col-span-2 rounded-xl border border-slate-200 bg-white p-5 shadow-sm">
              <div className="mb-4 flex items-center justify-between">
                <h2 className="text-sm font-semibold text-slate-900">Separation Case Queue</h2>
                <select
                  value={statusFilter}
                  onChange={(e) => setStatusFilter(e.target.value)}
                  className="rounded-lg border border-slate-300 px-3 py-1.5 text-xs"
                >
                  <option value="ALL">All Statuses</option>
                  <option value="SUBMITTED">SUBMITTED</option>
                  <option value="PENDING_PRINCIPAL_APPROVAL">PENDING_PRINCIPAL_APPROVAL</option>
                  <option value="CLEARANCE_IN_PROGRESS">CLEARANCE_IN_PROGRESS</option>
                  <option value="READY_FOR_CLOSURE">READY_FOR_CLOSURE</option>
                  <option value="CLOSED_SEPARATED">CLOSED_SEPARATED</option>
                </select>
              </div>
              <div className="overflow-x-auto">
                <table className="w-full text-left text-xs">
                  <thead className="border-b border-slate-200 text-slate-500">
                    <tr>
                      <th className="py-2">Case #</th>
                      <th className="py-2">Type</th>
                      <th className="py-2">Status</th>
                      <th className="py-2">Approved LWD</th>
                      <th className="py-2">v</th>
                    </tr>
                  </thead>
                  <tbody className="divide-y divide-slate-100">
                    {filteredCases.length === 0 ? (
                      <tr>
                        <td colSpan={5} className="py-6 text-center text-slate-500">
                          No separation cases in current scope.
                        </td>
                      </tr>
                    ) : (
                      filteredCases.map((c) => (
                        <tr
                          key={c.id}
                          onClick={() => setSelected(c)}
                          className={`cursor-pointer hover:bg-slate-50 ${selected?.id === c.id ? 'bg-indigo-50/50' : ''}`}
                        >
                          <td className="py-2.5 font-mono font-semibold text-indigo-700">{c.caseNumber}</td>
                          <td className="py-2.5">{c.separationType}</td>
                          <td className="py-2.5">
                            <span className="rounded-full bg-slate-100 px-2 py-0.5 font-medium text-slate-700">{c.status}</span>
                          </td>
                          <td className="py-2.5">{c.approvedLwd || c.proposedLwd || '—'}</td>
                          <td className="py-2.5 font-mono text-slate-400">v{c.rowVersion}</td>
                        </tr>
                      ))
                    )}
                  </tbody>
                </table>
              </div>
            </div>

            {/* Action Drawer */}
            <div className="rounded-xl border border-slate-200 bg-white p-5 shadow-sm" data-testid="hrm07-case-action-drawer">
              <h2 className="text-sm font-semibold text-slate-900">Approval &amp; LWD Governance Drawer</h2>
              {!selected ? (
                <p className="mt-3 text-xs text-slate-500">Select a separation case to review, approve, edit LWD, or reverse.</p>
              ) : (
                <div className="mt-3 space-y-3 text-xs">
                  <div className="rounded-lg bg-slate-50 p-3">
                    <div className="font-mono font-semibold text-indigo-700">{selected.caseNumber}</div>
                    <div>Type: <strong>{selected.separationType}</strong></div>
                    <div>Status: <strong>{selected.status}</strong> (rowVersion={selected.rowVersion})</div>
                  </div>
                  {(selected.separationType === 'TERMINATION' || selected.separationType === 'ABSCONDING') && (
                    <div className="rounded-lg border border-rose-200 bg-rose-50 p-2.5 text-rose-800">
                      Governance Guard: Approval &amp; reversal of {selected.separationType} are restricted to Principal (R05) or active R05 delegate ONLY.
                    </div>
                  )}
                  <input
                    type="date"
                    value={newLwd}
                    onChange={(e) => setNewLwd(e.target.value)}
                    className="w-full rounded-lg border border-slate-300 px-3 py-2"
                  />
                  <input
                    type="text"
                    placeholder="Reason / remarks"
                    value={actionReason}
                    onChange={(e) => setActionReason(e.target.value)}
                    className="w-full rounded-lg border border-slate-300 px-3 py-2"
                  />
                  <div className="flex flex-wrap gap-2">
                    <button
                      type="button"
                      onClick={() =>
                        runCaseAction(`cases/${selected.id}/hod-review`, 'POST', { remarks: actionReason || 'HOD reviewed' })
                      }
                      className="rounded-lg border border-slate-300 px-3 py-1.5 font-semibold text-slate-700"
                    >
                      HOD Review
                    </button>
                    <button
                      type="button"
                      onClick={() =>
                        runCaseAction(
                          `cases/${selected.id}/approve`,
                          'POST',
                          { decision: 'APPROVED', approvedLwd: newLwd || selected.proposedLwd, remarks: actionReason },
                          selected.rowVersion
                        )
                      }
                      className="rounded-lg bg-indigo-600 px-3 py-1.5 font-semibold text-white"
                    >
                      Approve
                    </button>
                    <button
                      type="button"
                      onClick={() =>
                        runCaseAction(
                          `cases/${selected.id}/lwd`,
                          'PATCH',
                          { approvedLwd: newLwd, reason: actionReason || 'LWD adjusted' },
                          selected.rowVersion
                        )
                      }
                      className="rounded-lg border border-indigo-200 bg-indigo-50 px-3 py-1.5 font-semibold text-indigo-700"
                    >
                      Update LWD
                    </button>
                    <button
                      type="button"
                      onClick={() =>
                        runCaseAction(`cases/${selected.id}/reverse`, 'POST', { reason: actionReason || 'Appeal upheld' })
                      }
                      className="rounded-lg border border-rose-200 bg-rose-50 px-3 py-1.5 font-semibold text-rose-700"
                    >
                      Reverse
                    </button>
                  </div>
                </div>
              )}
            </div>
          </div>
        )}

        {tab === 'upcoming' && (
          <div className="rounded-xl border border-slate-200 bg-white p-5 shadow-sm" data-testid="hrm07-upcoming-worklist">
            <h2 className="text-sm font-semibold text-slate-900">Upcoming Retirements &amp; Contract Expiries (US-009)</h2>
            <p className="mt-1 text-xs text-slate-500">Sourced live from HRM-01 excluding employees with an active ExitCase.</p>
            <div className="mt-4 space-y-2 text-xs">
              {upcoming.length === 0 ? (
                <div className="text-slate-500">No upcoming separations within the next 90 days.</div>
              ) : (
                upcoming.map((u) => (
                  <div key={u.employeeId} className="flex items-center justify-between rounded-lg border border-slate-200 p-3">
                    <span>{u.employeeNo || u.employeeId} · <strong>{u.type}</strong></span>
                    <span className="text-slate-500">{u.expectedDate || 'Within 90d'}</span>
                  </div>
                ))
              )}
            </div>
          </div>
        )}

        {tab === 'delegations' && (
          <div className="rounded-xl border border-slate-200 bg-white p-5 shadow-sm" data-testid="hrm07-delegations-panel">
            <h2 className="text-sm font-semibold text-slate-900">Principal (R05) Approval &amp; Closer Delegations (US-018)</h2>
            <p className="mt-1 text-xs text-slate-500">
              Valid targets strictly R06 (Vice Principal), R31 (Registrar), or R07 (Dean). R17/R18/R04/R08 are prohibited.
            </p>
            <div className="mt-4 grid grid-cols-1 gap-3 sm:grid-cols-4">
              <input
                type="text"
                placeholder="Delegate User UUID"
                value={delegateUserId}
                onChange={(e) => setDelegateUserId(e.target.value)}
                className="rounded-lg border border-slate-300 px-3 py-2 text-xs"
              />
              <select
                value={delegateRole}
                onChange={(e) => setDelegateRole(e.target.value)}
                className="rounded-lg border border-slate-300 px-3 py-2 text-xs"
              >
                <option value="VICE_PRINCIPAL">Vice Principal (R06)</option>
                <option value="REGISTRAR">Registrar (R31)</option>
                <option value="DEAN">Dean (R07)</option>
              </select>
              <select
                value={delegationType}
                onChange={(e) => setDelegationType(e.target.value)}
                className="rounded-lg border border-slate-300 px-3 py-2 text-xs"
              >
                <option value="TIME_BOUND">TIME_BOUND</option>
                <option value="ONE_CASE">ONE_CASE</option>
              </select>
              <button
                type="button"
                onClick={handleCreateDelegation}
                className="rounded-lg bg-indigo-600 px-4 py-2 text-xs font-semibold text-white"
              >
                Grant Delegation
              </button>
            </div>
          </div>
        )}
      </div>
    </div>
  );
}
