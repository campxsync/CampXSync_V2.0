'use client';

import { useCallback, useEffect, useState } from 'react';
import { AccessDeskChrome } from '../access-shell';
import { collegeDeskSectionClass } from '../../college-desk-chrome';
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
          ? 'rounded bg-emerald-100 px-2 py-0.5 text-xs font-medium text-emerald-950'
          : revoked
            ? 'rounded bg-rose-100 px-2 py-0.5 text-xs font-medium text-rose-950'
            : 'rounded bg-slate-100 px-2 py-0.5 text-xs text-slate-700'
      }
    >
      {s || '—'}
    </span>
  );
}

/** CADM-03 US-034..038 — Registrar delegations (Option A). */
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

  return (
    <AccessDeskChrome deskKey="access">
      <section data-testid="cadm03-delegations" className={`${collegeDeskSectionClass} space-y-4`}>
        <header className="space-y-1">
          <h2 className="text-lg font-semibold text-slate-900">Registrar delegations</h2>
          <p className="text-sm text-slate-600">
            Option A — College Admin issues a fixed {fixedDays}-day subset; Registrar assigns only inside an active
            delegation. No re-delegation.
          </p>
        </header>

        {forbidden ? (
          <Cadm03StateBanner state="forbidden" testId="cadm03-forbidden" message={error || CADM03_STATE_COPY.forbidden} />
        ) : null}
        {error && !forbidden ? (
          <Cadm03StateBanner state="unavailable" testId="cadm03-delegations-error" message={error} />
        ) : null}

        {isCollegeAdmin ? (
          <form
            data-testid="cadm03-delegation-issue-form"
            onSubmit={issueDelegation}
            className="rounded border border-slate-200 bg-white p-4 space-y-3"
          >
            <h3 className="text-sm font-semibold text-slate-800">Issue delegation to Registrar</h3>
            <label className="block text-sm">
              <span className="text-slate-700">Registrar user id</span>
              <input
                data-testid="cadm03-delegation-delegate-id"
                className="mt-1 w-full rounded border border-slate-300 px-3 py-2 text-sm"
                value={delegateUserId}
                onChange={(ev) => setDelegateUserId(ev.target.value)}
                placeholder="UUID of R31 in this college"
                required
              />
            </label>
            <label className="block text-sm">
              <span className="text-slate-700">Role subset (allowlist ∩ ceiling)</span>
              <input
                data-testid="cadm03-delegation-role-subset"
                className="mt-1 w-full rounded border border-slate-300 px-3 py-2 text-sm"
                value={roleSubsetText}
                onChange={(ev) => setRoleSubsetText(ev.target.value)}
                placeholder="R10, R33"
                required
              />
            </label>
            <button
              type="submit"
              data-testid="cadm03-delegation-issue-submit"
              disabled={issueBusy}
              className="rounded bg-[#1F6FEB] px-4 py-2 text-sm font-medium text-white disabled:opacity-50"
            >
              {issueBusy ? 'Issuing…' : `Issue (${fixedDays} days)`}
            </button>
          </form>
        ) : null}

        {loading ? (
          <p data-testid="cadm03-delegations-loading" className="text-sm text-slate-600">
            Loading delegations…
          </p>
        ) : items.length === 0 ? (
          <p data-testid="cadm03-delegations-empty" className="rounded border border-dashed border-slate-300 bg-slate-50 px-4 py-6 text-sm text-slate-600">
            {ownView
              ? 'No active delegations assigned. Contact your College Administrator to request access.'
              : 'No delegations recorded for this college yet.'}
          </p>
        ) : (
          <ul data-testid="cadm03-delegations-list" className="divide-y divide-slate-200 rounded border border-slate-200 bg-white">
            {items.map((row) => (
              <li key={row.id} data-testid="cadm03-delegation-row" className="flex flex-wrap items-center gap-3 px-4 py-3 text-sm">
                <span className="font-mono text-xs text-slate-500">{row.id}</span>
                {statusPill(row.status)}
                <span className="text-slate-700">
                  Roles: {(row.roleSubset || []).join(', ') || '—'}
                </span>
                <span className="text-slate-500 text-xs">
                  Valid {row.validFrom ?? '—'} → {row.validTo ?? '—'}
                </span>
                {isCollegeAdmin && row.status === 'ACTIVE' && row.id ? (
                  <button
                    type="button"
                    data-testid="cadm03-delegation-revoke"
                    disabled={busyId === row.id}
                    onClick={() => void revokeDelegation(row.id!)}
                    className="ml-auto rounded border border-rose-200 px-3 py-1 text-xs font-medium text-rose-700 hover:bg-rose-50 disabled:opacity-50"
                  >
                    Revoke now
                  </button>
                ) : null}
              </li>
            ))}
          </ul>
        )}
      </section>
    </AccessDeskChrome>
  );
}