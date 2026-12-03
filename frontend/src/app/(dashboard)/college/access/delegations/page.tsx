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
          ? 'inline-flex items-center gap-1.5 rounded-full bg-emerald-50 px-2.5 py-0.5 text-xs font-semibold text-emerald-700'
          : revoked
            ? 'inline-flex items-center gap-1.5 rounded-full bg-rose-50 px-2.5 py-0.5 text-xs font-semibold text-rose-700'
            : 'inline-flex items-center rounded-full bg-slate-100 px-2.5 py-0.5 text-xs font-semibold text-slate-700'
      }
    >
      {active ? <span className="h-1.5 w-1.5 rounded-full bg-emerald-600" /> : null}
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
    <AccessDeskChrome
      deskKey="access"
      collegeId={payload?.collegeId}
      eyebrow="ACCESS CONTROL & AUTHORITY"
      titleOverride="Delegations"
      subtitleOverride="Registrar delegation management and oversight."
    >
      <section data-testid="cadm03-delegations" className="space-y-6">
        {forbidden ? (
          <Cadm03StateBanner state="forbidden" testId="cadm03-forbidden" message={error || CADM03_STATE_COPY.forbidden} />
        ) : null}
        {error && !forbidden ? (
          <Cadm03StateBanner state="unavailable" testId="cadm03-delegations-error" message={error} />
        ) : null}

        {/* Top 3 KPI cards matching Stitch S06 */}
        <div className="grid gap-6 sm:grid-cols-3">
          <div className="rounded-2xl bg-white p-6 shadow-[0_1px_4px_rgba(0,0,0,0.02)]">
            <div className="flex items-center justify-between">
              <p className="text-xs font-semibold uppercase tracking-wider text-[#4A5568]">Active delegations</p>
              <Award className="h-5 w-5 text-[#4A5568]" />
            </div>
            <p className="mt-2 text-3xl font-bold tracking-tight text-[#1A202C]">{activeCount}</p>
            <p className="mt-1 text-xs text-[#4A5568]">Out of {items.length} total recorded</p>
          </div>
          <div className="rounded-2xl bg-white p-6 shadow-[0_1px_4px_rgba(0,0,0,0.02)]">
            <div className="flex items-center justify-between">
              <p className="text-xs font-semibold uppercase tracking-wider text-[#4A5568]">Compliance policy</p>
              <ShieldCheck className="h-5 w-5 text-amber-600" />
            </div>
            <p className="mt-2 text-lg font-bold text-[#1A202C]">{fixedDays}-Day Fixed Limit</p>
            <p className="mt-1 text-xs text-[#4A5568]">Strict compliance rules apply. Re-delegation is restricted.</p>
          </div>
          <div className="rounded-2xl bg-white p-6 shadow-[0_1px_4px_rgba(0,0,0,0.02)]">
            <div className="flex items-center justify-between">
              <p className="text-xs font-semibold uppercase tracking-wider text-[#4A5568]">Scope assignment</p>
              <Building2 className="h-5 w-5 text-[#1F6FEB]" />
            </div>
            <p className="mt-2 text-lg font-bold text-[#1A202C]">Own College Only</p>
            <p className="mt-1 text-xs text-[#4A5568]">{ownView ? 'Registrar own-delegation view' : 'College Admin management'}</p>
          </div>
        </div>

        {/* 2-column Stitch S06 body */}
        <div className={`grid gap-6 ${isCollegeAdmin ? 'lg:grid-cols-[360px_1fr]' : ''}`}>
          {isCollegeAdmin ? (
            <form
              data-testid="cadm03-delegation-issue-form"
              onSubmit={issueDelegation}
              className="rounded-2xl bg-white p-6 shadow-[0_1px_4px_rgba(0,0,0,0.02)] space-y-4 h-fit"
            >
              <div className="flex items-center justify-between">
                <h2 className="text-lg font-bold text-[#1A202C]">Issue New Delegation</h2>
                <UserPlus className="h-5 w-5 text-[#1F6FEB]" />
              </div>
              <label className="block space-y-1.5 text-sm">
                <span className="text-xs font-semibold uppercase tracking-wider text-[#4A5568]">Select Registrar (User ID)</span>
                <input
                  data-testid="cadm03-delegation-delegate-id"
                  className="w-full rounded-xl bg-[#F4F7FB] px-3.5 py-2.5 font-mono text-xs text-[#1A202C] focus:outline-none"
                  value={delegateUserId}
                  onChange={(ev) => setDelegateUserId(ev.target.value)}
                  placeholder="UUID of R31 in this college"
                  required
                />
              </label>
              <label className="block space-y-1.5 text-sm">
                <span className="text-xs font-semibold uppercase tracking-wider text-[#4A5568]">Role Subset (Allowlist ∩ Ceiling)</span>
                <input
                  data-testid="cadm03-delegation-role-subset"
                  className="w-full rounded-xl bg-[#F4F7FB] px-3.5 py-2.5 font-mono text-xs text-[#1A202C] focus:outline-none"
                  value={roleSubsetText}
                  onChange={(ev) => setRoleSubsetText(ev.target.value)}
                  placeholder="R10, R33"
                  required
                />
              </label>
              <div className="grid grid-cols-2 gap-3 border-t border-[#E2E8F0]/60 pt-3 text-xs text-[#4A5568]">
                <div className="flex items-start gap-2">
                  <Clock className="mt-0.5 h-3.5 w-3.5 text-[#4A5568]" />
                  <span>{fixedDays} days fixed duration</span>
                </div>
                <div className="flex items-start gap-2">
                  <Shield className="mt-0.5 h-3.5 w-3.5 text-[#4A5568]" />
                  <span>No re-delegation</span>
                </div>
              </div>
              <button
                type="submit"
                data-testid="cadm03-delegation-issue-submit"
                disabled={issueBusy}
                className="w-full rounded-xl bg-[#1F6FEB] px-5 py-2.5 text-sm font-semibold text-white shadow-[0_2px_8px_rgba(31,111,235,0.25)] hover:bg-[#1F6FEB]/90 disabled:opacity-50"
              >
                {issueBusy ? 'Issuing…' : `Issue Delegation (${fixedDays} days)`}
              </button>
            </form>
          ) : null}

          <div className="rounded-2xl bg-white shadow-[0_1px_4px_rgba(0,0,0,0.02)] overflow-hidden">
            <div className="flex items-center justify-between border-b border-[#E2E8F0]/60 px-6 py-4">
              <div>
                <h2 className="text-lg font-bold text-[#1A202C]">Delegation Registry</h2>
                <p className="text-xs text-[#4A5568]">Active and historical registrar delegations</p>
              </div>
              <span className="text-xs font-medium text-[#4A5568]">Showing {items.length}</span>
            </div>

            {loading ? (
              <p data-testid="cadm03-delegations-loading" className="p-6 text-sm text-[#4A5568]">
                Loading delegations…
              </p>
            ) : items.length === 0 ? (
              <p data-testid="cadm03-delegations-empty" className="p-6 text-sm text-[#4A5568]">
                {ownView
                  ? 'No active delegations assigned. Contact your College Administrator to request access.'
                  : 'No delegations recorded for this college yet.'}
              </p>
            ) : (
              <div className="overflow-x-auto">
                <table data-testid="cadm03-delegations-list" className="w-full text-left text-sm">
                  <thead>
                    <tr className="border-b border-[#E2E8F0] text-xs font-semibold uppercase tracking-wider text-[#4A5568]">
                      <th className="px-6 py-3.5">Registrar</th>
                      <th className="px-6 py-3.5">Assigned Roles</th>
                      <th className="px-6 py-3.5">Scope</th>
                      <th className="px-6 py-3.5">Validity Period</th>
                      <th className="px-6 py-3.5">Status</th>
                      <th className="px-6 py-3.5 text-right">Actions</th>
                    </tr>
                  </thead>
                  <tbody className="divide-y divide-[#E2E8F0]/40">
                    {items.map((row) => (
                      <tr key={row.id} data-testid="cadm03-delegation-row" className="hover:bg-[#F4F7FB]/60">
                        <td className="px-6 py-4 font-mono text-xs text-[#1A202C]">{row.delegateUserId || row.id}</td>
                        <td className="px-6 py-4 font-mono text-xs font-semibold text-[#1A202C]">
                          {(row.roleSubset || []).join(', ') || '—'}
                        </td>
                        <td className="px-6 py-4 text-xs text-[#4A5568]">College</td>
                        <td className="px-6 py-4 text-xs text-[#4A5568]">
                          {row.validFrom ? row.validFrom.slice(0, 10) : '—'} → {row.validTo ? row.validTo.slice(0, 10) : '—'}
                        </td>
                        <td className="px-6 py-4">{statusPill(row.status)}</td>
                        <td className="px-6 py-4 text-right">
                          {isCollegeAdmin && row.status === 'ACTIVE' && row.id ? (
                            <button
                              type="button"
                              data-testid="cadm03-delegation-revoke"
                              disabled={busyId === row.id}
                              onClick={() => void revokeDelegation(row.id!)}
                              className="rounded-xl border border-rose-200 px-3 py-1.5 text-xs font-semibold text-rose-700 hover:bg-rose-50 disabled:opacity-50"
                            >
                              Revoke
                            </button>
                          ) : (
                            <span className="text-xs text-[#4A5568]">—</span>
                          )}
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            )}
          </div>
        </div>
      </section>
    </AccessDeskChrome>
  );
}
