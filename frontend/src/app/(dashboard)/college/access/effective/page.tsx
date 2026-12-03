'use client';

import { useEffect, useState } from 'react';
import { useSearchParams } from 'next/navigation';
import { Info, Shield, Clock } from 'lucide-react';
import { AccessDeskChrome } from '../access-shell';
import { CADM03_STATE_COPY, Cadm03StateBanner } from '@/components/cadm/Cadm03UiStates';

type EffectiveRole = {
  id?: string;
  roleCode?: string;
  status?: string;
  scopeType?: string;
  validFrom?: string | null;
  validTo?: string | null;
  wording?: string | null;
};

type EffectivePayload = {
  collegeId?: string;
  subjectUserId?: string;
  roles?: EffectiveRole[];
  activeAssignments?: EffectiveRole[];
  pendingRequests?: EffectiveRole[];
  targetAccountActive?: boolean;
  schemaReady?: boolean;
  detail?: string;
  errorCode?: string;
};

/** CADM-03 US-014 — Effective access for a subject user (S07 Stitch layout). */
export default function CollegeAccessEffectivePage() {
  const searchParams = useSearchParams();
  const subjectUserId = searchParams.get('subjectUserId') || '';
  const [inputId, setInputId] = useState(subjectUserId);
  const [loading, setLoading] = useState(false);
  const [forbidden, setForbidden] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [payload, setPayload] = useState<EffectivePayload | null>(null);

  useEffect(() => {
    if (!subjectUserId) return;
    setInputId(subjectUserId);
    void load(subjectUserId);
  }, [subjectUserId]);

  async function load(id: string) {
    if (!id.trim()) {
      setError('Enter a subject user ID to load effective access.');
      setPayload(null);
      return;
    }
    setLoading(true);
    setForbidden(false);
    setError(null);
    try {
      const res = await fetch(
        `/api/college/access?view=effective&subjectUserId=${encodeURIComponent(id.trim())}`,
        { cache: 'no-store' }
      );
      const body = (await res.json().catch(() => ({}))) as EffectivePayload;
      if (res.status === 403) {
        setForbidden(true);
        setError(String(body.detail || CADM03_STATE_COPY.forbidden));
        return;
      }
      if (!res.ok) {
        setError(String(body.detail || CADM03_STATE_COPY.network));
        setPayload(body);
        return;
      }
      setPayload(body);
    } catch {
      setError(CADM03_STATE_COPY.network);
      setPayload(null);
    } finally {
      setLoading(false);
    }
  }

  const activeList = Array.isArray(payload?.activeAssignments) ? payload.activeAssignments : [];
  const pendingList = Array.isArray(payload?.pendingRequests) ? payload.pendingRequests : [];
  const roles = Array.isArray(payload?.roles) ? payload.roles : [...activeList, ...pendingList];
  const schemaReady = payload?.schemaReady !== false;

  return (
    <AccessDeskChrome deskKey="access-effective" collegeId={payload?.collegeId} eyebrow="EFFECTIVE EVALUATION">
      <section data-testid="cadm03-effective-access" className="space-y-6">
        {/* Subject selector bar */}
        <form
          className="flex flex-wrap items-end justify-between gap-4 rounded-2xl border border-slate-200/80 bg-white p-5 shadow-sm"
          onSubmit={(e) => {
            e.preventDefault();
            void load(inputId);
          }}
        >
          <label className="flex flex-1 flex-col text-xs font-semibold uppercase tracking-wider text-slate-500">
            Subject user ID
            <input
              data-testid="cadm03-effective-subject-input"
              value={inputId}
              onChange={(e) => setInputId(e.target.value)}
              className="mt-1.5 w-full rounded-xl border border-slate-200 bg-slate-50/70 px-3.5 py-2 font-mono text-sm font-normal text-slate-900 focus:border-slate-400 focus:outline-none"
              placeholder="UUID"
            />
          </label>
          <button
            type="submit"
            data-testid="cadm03-effective-load"
            className="rounded-xl border border-slate-200 bg-white px-4 py-2 text-sm font-semibold text-slate-900 shadow-sm hover:bg-slate-50"
          >
            Load effective access
          </button>
        </form>

        {/* Authorization Evaluation Engine Notice */}
        <div className="flex items-start gap-3 rounded-2xl border border-slate-200/80 bg-white px-5 py-4 shadow-sm">
          <Info className="mt-0.5 h-4 w-4 shrink-0 text-slate-500" />
          <div>
            <p className="text-sm font-semibold text-slate-900">Authorization Evaluation Notice</p>
            <p className="text-xs text-slate-600">
              This view explains but never decides authorization; shared IAM remains authoritative. Expired or not-yet-valid assignments grant no access.
            </p>
          </div>
        </div>

        {loading && <p className="text-sm text-slate-600">{CADM03_STATE_COPY.loading}</p>}
        {forbidden && <Cadm03StateBanner state="forbidden" testId="cadm03-forbidden" message={error || ''} />}
        {!loading && !forbidden && error && (
          <Cadm03StateBanner state="unavailable" testId="cadm03-state-unavailable" message={error} />
        )}
        {!loading && !forbidden && !error && payload && !schemaReady && (
          <Cadm03StateBanner
            state="unavailable"
            testId="cadm03-state-unavailable"
            message={CADM03_STATE_COPY.schemaNotReady}
          />
        )}
        {!loading && !forbidden && !error && payload && payload.targetAccountActive === false && (
          <Cadm03StateBanner
            state="pending-activation"
            testId="cadm03-pending-activation-note"
            message="Account not yet active — recorded assignments wait for account activation and grant no effective access yet."
          />
        )}

        {!loading && !forbidden && !error && payload && (
          <div className="grid gap-6 lg:grid-cols-[1fr_340px]">
            {/* Left: Active assignments */}
            <div className="rounded-2xl border border-slate-200/80 bg-white shadow-sm overflow-hidden">
              <div className="flex items-center justify-between border-b border-slate-100 px-6 py-4">
                <div className="flex items-center gap-2">
                  <Shield className="h-4 w-4 text-slate-700" />
                  <h2 className="text-base font-bold text-slate-900">Active assignments</h2>
                </div>
                <span className="text-[11px] font-semibold uppercase tracking-wider text-slate-500">
                  {activeList.length} grants evaluated
                </span>
              </div>
              {roles.length === 0 ? (
                <p className="p-6 text-sm text-slate-600">No active roles for this subject in college scope.</p>
              ) : (
                <div className="overflow-x-auto">
                  <table className="w-full text-left text-sm">
                    <thead>
                      <tr className="border-b border-slate-100 bg-slate-50/50 text-[11px] font-semibold uppercase tracking-wider text-slate-500">
                        <th className="px-6 py-3">Role</th>
                        <th className="px-6 py-3">Scope</th>
                        <th className="px-6 py-3">Status</th>
                        <th className="px-6 py-3">Valid from</th>
                        <th className="px-6 py-3">Valid to</th>
                      </tr>
                    </thead>
                    <tbody className="divide-y divide-slate-100">
                      {roles.map((row, idx) => {
                        const s = String(row.status || '').toUpperCase();
                        const isActive = s === 'ACTIVE';
                        return (
                          <tr key={`${row.roleCode}-${idx}`} className="hover:bg-slate-50/60">
                            <td className="px-6 py-3.5 font-mono font-semibold text-slate-900">{row.roleCode || '—'}</td>
                            <td className="px-6 py-3.5 text-xs text-slate-600">{row.scopeType || 'COLLEGE'}</td>
                            <td className="px-6 py-3.5">
                              <span
                                data-testid="cadm03-pending-vs-active"
                                className={
                                  isActive
                                    ? 'inline-flex items-center gap-1.5 rounded-full bg-emerald-50 px-2.5 py-0.5 text-xs font-medium text-emerald-800'
                                    : 'inline-flex items-center gap-1.5 rounded-full bg-amber-50 px-2.5 py-0.5 text-xs font-medium text-amber-800'
                                }
                              >
                                <span className={`h-1.5 w-1.5 rounded-full ${isActive ? 'bg-emerald-500' : 'bg-amber-500'}`} />
                                {s || '—'}
                              </span>
                            </td>
                            <td className="px-6 py-3.5 text-xs text-slate-600">{row.validFrom ? row.validFrom.slice(0, 10) : '—'}</td>
                            <td className="px-6 py-3.5 text-xs text-slate-600">{row.validTo ? row.validTo.slice(0, 10) : 'No end'}</td>
                          </tr>
                        );
                      })}
                    </tbody>
                  </table>
                </div>
              )}
            </div>

            {/* Right: Pending requests */}
            <aside className="space-y-5">
              <div className="rounded-2xl border border-slate-200/80 bg-white p-6 shadow-sm space-y-4">
                <div className="flex items-center justify-between">
                  <div className="flex items-center gap-2">
                    <Clock className="h-4 w-4 text-amber-600" />
                    <h3 className="text-sm font-bold text-slate-900">Pending requests</h3>
                  </div>
                  <span className="rounded-full bg-amber-50 px-2.5 py-0.5 text-xs font-medium text-amber-800">
                    {pendingList.length} pending
                  </span>
                </div>
                {pendingList.length === 0 ? (
                  <p className="text-xs text-slate-500">No pending or scheduled requests for this subject.</p>
                ) : (
                  <ul className="space-y-3">
                    {pendingList.map((p, idx) => (
                      <li key={p.id || idx} className="rounded-xl border border-slate-100 bg-slate-50/70 p-3 text-xs space-y-1">
                        <div className="flex items-center justify-between">
                          <span className="font-mono font-semibold text-slate-900">{p.roleCode}</span>
                          <span className="rounded-full bg-amber-100 px-2 py-0.5 text-[10px] font-semibold text-amber-900">
                            {p.status}
                          </span>
                        </div>
                        {p.wording ? <p className="text-slate-600">{p.wording}</p> : null}
                      </li>
                    ))}
                  </ul>
                )}
              </div>
            </aside>
          </div>
        )}
      </section>
    </AccessDeskChrome>
  );
}
