'use client';

import { useEffect, useState } from 'react';

interface ClosureCase {
  id: string;
  caseNumber: string;
  separationType: string;
  status: string;
  approvedLwd?: string | null;
}

interface CloserEligibility {
  caseId: string;
  callerEligible: boolean;
  standingCloserExhausted: boolean;
  blockedActorCount: number;
}

interface AttritionSummary {
  kAnonymityThreshold: number;
  suppressedSeparationTypeGroups: number;
  bySeparationType: Array<{ campusId: string; separationType: string; headcount: number }>;
}

export default function ExitClosureConsolePage() {
  const [cases, setCases] = useState<ClosureCase[]>([]);
  const [selected, setSelected] = useState<ClosureCase | null>(null);
  const [eligibility, setEligibility] = useState<CloserEligibility | null>(null);
  const [analytics, setAnalytics] = useState<AttritionSummary | null>(null);
  const [banner, setBanner] = useState<string | null>(null);

  const [overrideReason, setOverrideReason] = useState('');
  const [addendumUnit, setAddendumUnit] = useState('IT_ASSETS');
  const [addendumAmount, setAddendumAmount] = useState('');
  const [addendumReason, setAddendumReason] = useState('');
  const [coSignerUserId, setCoSignerUserId] = useState('');
  const [coSignRole, setCoSignRole] = useState('FINANCE_MANAGER');

  async function loadAll() {
    const [cRes, aRes] = await Promise.all([
      fetch('/api/college/exit-management/cases', { cache: 'no-store' }),
      fetch('/api/college/exit-management/integrations/analytics/attrition-summary', { cache: 'no-store' }),
    ]);
    if (cRes.ok) {
      const d = await cRes.json();
      setCases(Array.isArray(d.items) ? d.items : []);
    }
    if (aRes.ok) {
      setAnalytics(await aRes.json());
    }
  }

  useEffect(() => {
    loadAll().catch(() => setBanner('Unable to load closure console from HRM-07 Gateway.'));
  }, []);

  async function inspectEligibility(c: ClosureCase) {
    setSelected(c);
    setEligibility(null);
    const res = await fetch(`/api/college/exit-management/cases/${c.id}/closer-eligibility`, { cache: 'no-store' });
    if (res.ok) setEligibility(await res.json());
  }

  async function postAction(path: string, body: Record<string, unknown>) {
    setBanner(null);
    const res = await fetch(`/api/college/exit-management/${path}`, {
      method: 'POST',
      headers: {
        'Content-Type': 'application/json',
        'Idempotency-Key': `cls-${Date.now()}`,
      },
      body: JSON.stringify(body),
    });
    const data = await res.json();
    if (res.ok) {
      setBanner(`Success: ${data.status || data.verificationCode || data.downloadToken ? 'Completed' : 'OK'}`);
      await loadAll();
    } else {
      setBanner(data.detail || `Action failed (${res.status})`);
    }
  }

  const closureQueue = cases.filter((c) =>
    ['READY_FOR_CLOSURE', 'CLOSURE_PARTIAL_FAILED', 'CLOSED_SEPARATED'].includes(c.status)
  );

  return (
    <div className="min-h-screen bg-slate-50 p-6" data-testid="hrm07-closure-console-page">
      <div className="mx-auto max-w-7xl space-y-6">
        <div className="rounded-xl border border-slate-200 bg-white p-6 shadow-sm">
          <p className="text-xs font-semibold uppercase tracking-wider text-indigo-600">
            HRM-07 · Exit Closure, IAM Revocation &amp; Post-Exit Console (US-037)
          </p>
          <h1 className="mt-1 text-2xl font-bold text-slate-900">Exit Closure &amp; Post-Exit (/college/exit-management/closure)</h1>
          <p className="mt-1 text-sm text-slate-600">
            Unified closer SoD enforcement (closer ≠ subject, approver, fallbackAttestor), CADM-02 IAM revocation gate, raw FnF handoff (zero gratuity math in HRM-07), idempotent partial-failure retry, dual-signed post-closure addenda, and letter re-issue.
          </p>
        </div>

        {banner && (
          <div className="rounded-lg border border-indigo-200 bg-indigo-50 px-4 py-3 text-sm text-indigo-900" data-testid="hrm07-closure-banner">
            {banner}
          </div>
        )}

        <div className="grid grid-cols-1 gap-6 lg:grid-cols-3">
          {/* Closure Queue */}
          <div className="lg:col-span-2 rounded-xl border border-slate-200 bg-white p-5 shadow-sm" data-testid="hrm07-closure-queue">
            <h2 className="text-sm font-semibold text-slate-900">Ready for Closure, Partial-Failed &amp; Closed Cases</h2>
            <table className="mt-3 w-full text-left text-xs">
              <thead className="border-b border-slate-200 text-slate-500">
                <tr>
                  <th className="py-2">Case #</th>
                  <th className="py-2">Separation Type</th>
                  <th className="py-2">Status</th>
                  <th className="py-2">Approved LWD</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-100">
                {closureQueue.length === 0 ? (
                  <tr>
                    <td colSpan={4} className="py-6 text-center text-slate-500">
                      No cases currently awaiting closure or post-exit processing.
                    </td>
                  </tr>
                ) : (
                  closureQueue.map((c) => (
                    <tr
                      key={c.id}
                      onClick={() => inspectEligibility(c)}
                      className={`cursor-pointer hover:bg-slate-50 ${selected?.id === c.id ? 'bg-indigo-50/50' : ''}`}
                    >
                      <td className="py-2.5 font-mono font-semibold text-indigo-700">{c.caseNumber}</td>
                      <td className="py-2.5">{c.separationType}</td>
                      <td className="py-2.5">
                        <span className="rounded-full bg-slate-100 px-2 py-0.5 font-semibold text-slate-700">{c.status}</span>
                      </td>
                      <td className="py-2.5">{c.approvedLwd || '—'}</td>
                    </tr>
                  ))
                )}
              </tbody>
            </table>
          </div>

          {/* Atomic Closure & Post-Exit Panel */}
          <div className="space-y-4">
            <div className="rounded-xl border border-slate-200 bg-white p-5 shadow-sm" data-testid="hrm07-closure-action-panel">
              <h2 className="text-sm font-semibold text-slate-900">Closer SoD &amp; Atomic Closure</h2>
              {!selected ? (
                <p className="mt-2 text-xs text-slate-500">Select a case to inspect SoD eligibility, execute closure, retry handoff, or re-issue letters.</p>
              ) : (
                <div className="mt-3 space-y-3 text-xs">
                  <div className="rounded-lg bg-slate-50 p-3">
                    <div className="font-mono font-semibold text-indigo-700">{selected.caseNumber}</div>
                    <div>Status: <strong>{selected.status}</strong> · LWD: <strong>{selected.approvedLwd || '—'}</strong></div>
                  </div>
                  {eligibility?.standingCloserExhausted && (
                    <div className="rounded-lg border border-rose-200 bg-rose-50 p-2.5 text-rose-800">
                      CLOSER_UNAVAILABLE: Principal (R05) must issue a ONE_CASE closer delegation to R06/R31/R07.
                    </div>
                  )}
                  <input
                    type="text"
                    placeholder="Audited IAM revocation override reason (if CADM-02 ack pending)"
                    value={overrideReason}
                    onChange={(e) => setOverrideReason(e.target.value)}
                    className="w-full rounded-lg border border-slate-300 px-3 py-2"
                  />
                  <div className="flex flex-wrap gap-2">
                    <button
                      type="button"
                      onClick={() =>
                        postAction(`cases/${selected.id}/close`, {
                          revocationOverrideReason: overrideReason || undefined,
                        })
                      }
                      className="rounded-lg bg-indigo-600 px-3 py-1.5 font-semibold text-white"
                    >
                      Execute Closure
                    </button>
                    <button
                      type="button"
                      onClick={() => postAction(`cases/${selected.id}/retry-closure`, {})}
                      className="rounded-lg border border-amber-300 bg-amber-50 px-3 py-1.5 font-semibold text-amber-800"
                    >
                      Retry Partial-Failed
                    </button>
                    <button
                      type="button"
                      onClick={() => postAction(`cases/${selected.id}/letters/reissue`, {})}
                      className="rounded-lg border border-emerald-300 bg-emerald-50 px-3 py-1.5 font-semibold text-emerald-800"
                    >
                      Re-Issue Letter Token
                    </button>
                  </div>
                </div>
              )}
            </div>

            {/* Dual-Signed Post-Closure Addendum */}
            <div className="rounded-xl border border-slate-200 bg-white p-5 shadow-sm" data-testid="hrm07-addendum-panel">
              <h2 className="text-sm font-semibold text-slate-900">Append-Only Post-Closure Addendum (R17 + R15)</h2>
              <div className="mt-3 space-y-2 text-xs">
                <input
                  type="text"
                  placeholder="Unit Code (e.g. IT_ASSETS)"
                  value={addendumUnit}
                  onChange={(e) => setAddendumUnit(e.target.value)}
                  className="w-full rounded-lg border border-slate-300 px-3 py-1.5"
                />
                <input
                  type="text"
                  placeholder="Recovery Amount"
                  value={addendumAmount}
                  onChange={(e) => setAddendumAmount(e.target.value)}
                  className="w-full rounded-lg border border-slate-300 px-3 py-1.5"
                />
                <input
                  type="text"
                  placeholder="Co-Signer User UUID (distinct R15/R17/R05)"
                  value={coSignerUserId}
                  onChange={(e) => setCoSignerUserId(e.target.value)}
                  className="w-full rounded-lg border border-slate-300 px-3 py-1.5"
                />
                <select
                  value={coSignRole}
                  onChange={(e) => setCoSignRole(e.target.value)}
                  className="w-full rounded-lg border border-slate-300 px-3 py-1.5"
                >
                  <option value="FINANCE_MANAGER">Finance Manager (R15)</option>
                  <option value="HR_MANAGER">HR Manager (R17)</option>
                  <option value="PRINCIPAL">Principal (R05 Substitute)</option>
                </select>
                <input
                  type="text"
                  placeholder="Late-dues reason"
                  value={addendumReason}
                  onChange={(e) => setAddendumReason(e.target.value)}
                  className="w-full rounded-lg border border-slate-300 px-3 py-1.5"
                />
                <button
                  type="button"
                  disabled={!selected}
                  onClick={() =>
                    selected &&
                    postAction(`cases/${selected.id}/post-closure-addenda`, {
                      unitCode: addendumUnit,
                      recoveryAmount: addendumAmount,
                      reason: addendumReason,
                      coSignerUserId,
                      coSignRole,
                    })
                  }
                  className="w-full rounded-lg bg-slate-900 px-3 py-2 font-semibold text-white disabled:opacity-40"
                >
                  Append Dual-Signed Addendum
                </button>
              </div>
            </div>
          </div>
        </div>

        {/* k-Anonymized Attrition Summary (US-033) */}
        <div className="rounded-xl border border-slate-200 bg-white p-5 shadow-sm" data-testid="hrm07-attrition-analytics-card">
          <h2 className="text-sm font-semibold text-slate-900">
            HRM-08 k-Anonymized Attrition Analytics (k ≥ {analytics?.kAnonymityThreshold ?? 3}; groups &lt; 3 suppressed)
          </h2>
          <p className="mt-1 text-xs text-slate-500">
            Suppressed small groups: <strong>{analytics?.suppressedSeparationTypeGroups ?? 0}</strong> · Zero employeeRef or E3 narrative text.
          </p>
        </div>
      </div>
    </div>
  );
}
