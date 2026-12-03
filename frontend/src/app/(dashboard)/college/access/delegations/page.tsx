'use client';

import { useCallback, useEffect, useState } from 'react';
import { Award, ShieldCheck, Building2, UserPlus, Clock, Shield } from 'lucide-react';
import { AccessDeskChrome } from '../access-shell';
import { CADM03_STATE_COPY, Cadm03StateBanner } from '@/components/cadm/Cadm03UiStates';

type DelegationRow = {
  id?: string;
  delegateUserId?: string;
  issuerUserId?: string;
  roleSubset?: string[];
  status?: string;
  validFrom?: string | null;
  validTo?: string | null;
  revokedAt?: string | null;
};

type DelegationsPayload = {
  collegeId?: string;
  items?: DelegationRow[];
  fixedValidityDays?: number;
  viewerScope?: string;
  detail?: string;
  errorCode?: string;
};

function statusPill(status: string | undefined) {
  const s = String(status || '').toUpperCase();
  const active = s === 'ACTIVE';
  const revoked = s === 'REVOKED';
  return (
    <span
      data-testid="cadm03-delegation-status"
      data-cadm03-delegation-status={s || 'UNKNOWN'}
      className={
        active
          ? 'inline-flex items-center gap-1.5 rounded-full bg-emerald-50 px-2.5 py-0.5 text-xs font-medium text-emerald-800'
          : revoked
            ? 'inline-flex items-center gap-1.5 rounded-full bg-rose-50 px-2.5 py-0.5 text-xs font-medium text-rose-800'
            : 'inline-flex items-center rounded-full bg-slate-100 px-2.5 py-0.5 text-xs font-medium text-slate-700'
      }
    >
      {active ? <span className="h-1.5 w-1.5 rounded-full bg-emerald-500" /> : null}
      {s || '—'}
    </span>
  );
}

/** CADM-03 US-034..038 — Registrar delegations (S06 Stitch layout). */
export default function CollegeAccessDelegationsPage() {
  const [loading, setLoading] = useState(true);
  const [forbidden, setForbidden] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [payload, setPayload] = useState<DelegationsPayload | null>(null);
  const [isCollegeAdmin, setIsCollegeAdmin] = useState(false);
  const [delegateUserId, setDelegateUserId] = useState('');
  const [roleSubsetText, setRoleSubsetText] = useState('R10');
  const [busyId, setBusyId] = useState<string | null>(null);
  const [issueBusy, setIssueBusy] = useState(false);

  const load = useCallback(async () => {
    setLoading(true);
    try {
      const res = await fetch('/api/college/access?view=delegations', { cache: 'no-store' });
      const body = (await res.json().catch(() => ({}))) as DelegationsPayload;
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
      setError(null);
    } catch {
      setError(CADM03_STATE_COPY.network);
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    void load();
    void fetch('/api/college/access?view=overview', { cache: 'no-store' })
      .then((r) => r.json().catch(() => ({})))
      .then((b: { actorRole?: string }) => {
        const ar = String(b.actorRole || '').toUpperCase();
        setIsCollegeAdmin(ar === 'R04' || ar === 'COLLEGE_ADMIN' || ar.includes('COLLEGE_ADMIN'));
      })
      .catch(() => {});
  }, [load]);

  async function issueDelegation(e: React.FormEvent) {
    e.preventDefault();
    setIssueBusy(true);
    setError(null);
    const roles = roleSubsetText
      .split(/[,\s;]+/)
      .map((r) => r.trim())
      .filter(Boolean);
    try {
      const res = await fetch('/api/college/access/delegations', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ delegateUserId: delegateUserId.trim(), roleSubset: roles }),
      });
      const body = await res.json().catch(() => ({}));
      if (!res.ok) {
        setError(String(body.detail || body.message || CADM03_STATE_COPY.network));
        return;
      }
      setDelegateUserId('');
      await load();
    } catch {
      setError(CADM03_STATE_COPY.network);
    } finally {
      setIssueBusy(false);
    }
  }

  async function revokeDelegation(id: string) {
    setBusyId(id);
    setError(null);
    try {
      const res = await fetch(`/api/college/access/delegations/${encodeURIComponent(id)}/revoke`, {
        method: 'POST',
      });
      const body = await res.json().catch(() => ({}));
      if (!res.ok) {
        setError(String(body.detail || body.message || CADM03_STATE_COPY.network));
        return;
      }
      await load();
    } catch {
      setError(CADM03_STATE_COPY.network);
    } finally {
      setBusyId(null);
    }
  }

  const items = payload?.items ?? [];
  const fixedDays = payload?.fixedValidityDays ?? 90;
  const ownView = payload?.viewerScope === 'OWN_DELEGATION';
  const activeCount = items.filter((r) => String(r.status || '').toUpperCase() === 'ACTIVE').length;

  return (
    <AccessDeskChrome deskKey="access" collegeId={payload?.collegeId} eyebrow="ACCESS CONTROL & AUTHORITY">
      <section data-testid="cadm03-delegations" className="space-y-6">
        {forbidden ? (
          <Cadm03StateBanner state="forbidden" testId="cadm03-forbidden" message={error || CADM03_STATE_COPY.forbidden} />
        ) : null}
        {error && !forbidden ? (
          <Cadm03StateBanner state="unavailable" testId="cadm03-delegations-error" message={error} />
        ) : null}

        {/* Top 3 KPI cards matching Stitch S06 */}
        <div className="grid gap-4 sm:grid-cols-3">
          <div className="rounded-2xl border border-slate-200/80 bg-white p-5 shadow-sm">
            <div className="flex items-center justify-between">
              <p className="text-[11px] font-semibold uppercase tracking-wider text-slate-500">Active delegations</p>
              <Award className="h-4 w-4 text-slate-400" />
            </div>
            <p className="mt-2 text-3xl font-bold tracking-tight text-slate-900">{activeCount}</p>
            <p className="mt-1 text-xs text-slate-500">Out of {items.length} total recorded</p>
          </div>
          <div className="rounded-2xl border border-slate-200/80 bg-white p-5 shadow-sm">
            <div className="flex items-center justify-between">
              <p className="text-[11px] font-semibold uppercase tracking-wider text-slate-500">Compliance policy</p>
              <ShieldCheck className="h-4 w-4 text-amber-600" />
            </div>
            <p className="mt-2 text-lg font-bold text-slate-900">{fixedDays}-Day Fixed Limit</p>
            <p className="mt-1 text-xs text-slate-500">Strict compliance rules apply. Re-delegation is restricted.</p>
          </div>
          <div className="rounded-2xl border border-slate-200/80 bg-white p-5 shadow-sm">
            <div className="flex items-center justify-between">
              <p className="text-[11px] font-semibold uppercase tracking-wider text-slate-500">Scope assignment</p>
              <Building2 className="h-4 w-4 text-slate-400" />
            </div>
            <p className="mt-2 text-lg font-bold text-slate-900">Own College Only</p>
            <p className="mt-1 text-xs text-slate-500">{ownView ? 'Registrar own-delegation view' : 'College Admin management'}</p>
          </div>
        </div>

        {/* 2-column Stitch S06 body */}
        <div className={`grid gap-6 ${isCollegeAdmin ? 'lg:grid-cols-[360px_1fr]' : ''}`}>
          {isCollegeAdmin ? (
            <form
              data-testid="cadm03-delegation-issue-form"
              onSubmit={issueDelegation}
              className="rounded-2xl border border-slate-200/80 bg-white p-6 shadow-sm space-y-4 h-fit"
            >
              <div className="flex items-center justify-between">
                <h3 className="text-base font-bold text-slate-900">Issue New Delegation</h3>
                <UserPlus className="h-4 w-4 text-slate-400" />
              </div>
              <label className="block space-y-1.5 text-sm">
                <span className="text-[11px] font-semibold uppercase tracking-wider text-slate-500">Select Registrar (User ID)</span>
                <input
                  data-testid="cadm03-delegation-delegate-id"
                  className="w-full rounded-xl border border-slate-200 bg-slate-50/70 px-3.5 py-2 font-mono text-xs text-slate-900 focus:border-slate-400 focus:outline-none"
                  value={delegateUserId}
                  onChange={(ev) => setDelegateUserId(ev.target.value)}
                  placeholder="UUID of R31 in this college"
                  required
                />
              </label>
              <label className="block space-y-1.5 text-sm">
                <span className="text-[11px] font-semibold uppercase tracking-wider text-slate-500">Role Subset (Allowlist ∩ Ceiling)</span>
                <input
                  data-testid="cadm03-delegation-role-subset"
                  className="w-full rounded-xl border border-slate-200 bg-slate-50/70 px-3.5 py-2 font-mono text-xs text-slate-900 focus:border-slate-400 focus:outline-none"
                  value={roleSubsetText}
                  onChange={(ev) => setRoleSubsetText(ev.target.value)}
                  placeholder="R10, R33"
                  required
                />
              </label>
              <div className="grid grid-cols-2 gap-3 border-t border-slate-100 pt-3 text-xs text-slate-600">
                <div className="flex items-start gap-2">
                  <Clock className="mt-0.5 h-3.5 w-3.5 text-slate-400" />
                  <span>{fixedDays} days fixed duration</span>
                </div>
                <div className="flex items-start gap-2">
                  <Shield className="mt-0.5 h-3.5 w-3.5 text-slate-400" />
                  <span>No re-delegation</span>
                </div>
              </div>
              <button
                type="submit"
                data-testid="cadm03-delegation-issue-submit"
                disabled={issueBusy}
                className="w-full rounded-xl border border-slate-200 bg-white px-4 py-2.5 text-sm font-semibold text-slate-900 shadow-sm hover:bg-slate-50 disabled:opacity-50"
              >
                {issueBusy ? 'Issuing…' : `Issue Delegation (${fixedDays} days)`}
              </button>
            </form>
          ) : null}

          <div className="rounded-2xl border border-slate-200/80 bg-white shadow-sm overflow-hidden">
            <div className="flex items-center justify-between border-b border-slate-100 px-6 py-4">
              <div>
                <h3 className="text-base font-bold text-slate-900">Delegation Registry</h3>
                <p className="text-xs text-slate-500">Active and historical registrar delegations</p>
              </div>
              <span className="text-xs font-medium text-slate-500">Showing {items.length}</span>
            </div>

            {loading ? (
              <p data-testid="cadm03-delegations-loading" className="p-6 text-sm text-slate-600">
                Loading delegations…
              </p>
            ) : items.length === 0 ? (
              <p data-testid="cadm03-delegations-empty" className="p-6 text-sm text-slate-600">
                {ownView
                  ? 'No active delegations assigned. Contact your College Administrator to request access.'
                  : 'No delegations recorded for this college yet.'}
              </p>
            ) : (
              <ul data-testid="cadm03-delegations-list" className="divide-y divide-slate-100">
                {items.map((row) => (
                  <li key={row.id} data-testid="cadm03-delegation-row" className="flex flex-wrap items-center gap-4 px-6 py-4 text-sm hover:bg-slate-50/60">
                    <div className="min-w-[140px]">
                      <p className="font-mono text-xs text-slate-500">{row.id}</p>
                      <p className="mt-0.5 font-mono text-xs font-semibold text-slate-900">
                        Roles: {(row.roleSubset || []).join(', ') || '—'}
                      </p>
                    </div>
                    <div className="text-xs text-slate-500">
                      Valid {row.validFrom ? row.validFrom.slice(0, 10) : '—'} → {row.validTo ? row.validTo.slice(0, 10) : '—'}
                    </div>
                    {statusPill(row.status)}
                    {isCollegeAdmin && row.status === 'ACTIVE' && row.id ? (
                      <button
                        type="button"
                        data-testid="cadm03-delegation-revoke"
                        disabled={busyId === row.id}
                        onClick={() => void revokeDelegation(row.id!)}
                        className="ml-auto rounded-xl border border-rose-200 px-3 py-1.5 text-xs font-semibold text-rose-700 hover:bg-rose-50 disabled:opacity-50"
                      >
                        Revoke now
                      </button>
                    ) : null}
                  </li>
                ))}
              </ul>
            )}
          </div>
        </div>
      </section>
    </AccessDeskChrome>
  );
}
