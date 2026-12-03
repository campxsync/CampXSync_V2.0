'use client';

import { useEffect, useState } from 'react';
import { CheckCircle2, Clock, Ban, ShieldCheck } from 'lucide-react';
import { AccessDeskChrome } from '../access-shell';
import { CADM03_STATE_COPY, Cadm03StateBanner } from '@/components/cadm/Cadm03UiStates';

type Row = {
  id?: string;
  roleCode?: string;
  subjectUserId?: string;
  scopeType?: string;
  status?: string;
  validFrom?: string | null;
  validTo?: string | null;
};

/** CADM-03 — Access review (S08 Stitch layout + US-033 Expired display). */
export default function CollegeAccessReviewPage() {
  const [loading, setLoading] = useState(true);
  const [items, setItems] = useState<Row[]>([]);
  const [error, setError] = useState<string | null>(null);
  const [status, setStatus] = useState('');
  const [role, setRole] = useState('');
  const [expiredOnly, setExpiredOnly] = useState(false);
  const [busyId, setBusyId] = useState<string | null>(null);

  async function load() {
    setLoading(true);
    try {
      const q = new URLSearchParams({ view: 'review' });
      if (status) q.set('status', status);
      if (role) q.set('role', role);
      if (expiredOnly) q.set('expiredOnly', 'true');
      const res = await fetch(`/api/college/access?${q}`, { cache: 'no-store' });
      const body = await res.json().catch(() => ({}));
      if (res.status === 403) {
        setError(String(body.detail || CADM03_STATE_COPY.forbidden));
        return;
      }
      if (!res.ok) {
        setError(String(body.detail || CADM03_STATE_COPY.network));
        return;
      }
      setItems(Array.isArray(body.items) ? body.items : []);
      setError(null);
    } catch {
      setError(CADM03_STATE_COPY.network);
    } finally {
      setLoading(false);
    }
  }

  useEffect(() => {
    void load();
  }, [status, role, expiredOnly]);

  async function revoke(id: string) {
    setBusyId(id);
    try {
      await fetch(`/api/college/access/assignments/${encodeURIComponent(id)}/revoke`, { method: 'POST' });
      await load();
    } finally {
      setBusyId(null);
    }
  }

  const activeCount = items.filter((r) => String(r.status || '').toUpperCase() === 'ACTIVE').length;
  const expiredCount = items.filter((r) => String(r.status || '').toUpperCase() === 'EXPIRED').length;
  const pendingCount = items.filter((r) =>
    ['SUBMITTED', 'VALIDATED', 'AWAITING_APPROVAL', 'APPROVED', 'APPLYING'].includes(
      String(r.status || '').toUpperCase()
    )
  ).length;

  return (
    <AccessDeskChrome
      deskKey="access-review"
      eyebrow="COMPLIANCE & AUDIT"
      titleOverride="Access review"
      subtitleOverride="Review and manage active, expired, or invalidated college access grants."
    >
      <section data-testid="cadm03-access-review" className="space-y-6">
        {/* Top 4 KPI cards matching Stitch S08 */}
        <div className="grid gap-6 sm:grid-cols-2 lg:grid-cols-4">
          <div className="rounded-2xl bg-white p-6 shadow-[0_1px_4px_rgba(0,0,0,0.02)]">
            <div className="flex items-center justify-between">
              <p className="text-xs font-semibold uppercase tracking-wider text-[#4A5568]">Active grants</p>
              <CheckCircle2 className="h-5 w-5 text-emerald-600" />
            </div>
            <h2 className="mt-2 text-2xl font-bold text-[#1A202C]">{activeCount}</h2>
            <p className="mt-1 text-xs text-[#4A5568]">Currently in validity window</p>
          </div>
          <div className="rounded-2xl bg-white p-6 shadow-[0_1px_4px_rgba(0,0,0,0.02)]">
            <div className="flex items-center justify-between">
              <p className="text-xs font-semibold uppercase tracking-wider text-[#4A5568]">Pending review</p>
              <Clock className="h-5 w-5 text-amber-600" />
            </div>
            <h2 className="mt-2 text-2xl font-bold text-[#1A202C]">{pendingCount}</h2>
            <p className="mt-1 text-xs text-amber-700">In workflow</p>
          </div>
          <div className="rounded-2xl bg-white p-6 shadow-[0_1px_4px_rgba(0,0,0,0.02)]">
            <div className="flex items-center justify-between">
              <p className="text-xs font-semibold uppercase tracking-wider text-[#4A5568]">Expired / invalid</p>
              <Ban className="h-5 w-5 text-rose-600" />
            </div>
            <h2 className="mt-2 text-2xl font-bold text-[#1A202C]">{expiredCount}</h2>
            <p className="mt-1 text-xs text-[#4A5568]">Grants no access</p>
          </div>
          <div className="rounded-2xl bg-white p-6 shadow-[0_1px_4px_rgba(0,0,0,0.02)]">
            <div className="flex items-center justify-between">
              <p className="text-xs font-semibold uppercase tracking-wider text-[#4A5568]">Total in view</p>
              <ShieldCheck className="h-5 w-5 text-[#1F6FEB]" />
            </div>
            <h2 className="mt-2 text-2xl font-bold text-[#1A202C]">{items.length}</h2>
            <p className="mt-1 text-xs text-[#4A5568]">College-scoped records</p>
          </div>
        </div>

        {/* Filter bar */}
        <div className="flex flex-wrap items-center gap-4 rounded-2xl bg-white px-6 py-4 shadow-[0_1px_4px_rgba(0,0,0,0.02)] text-sm">
          <label className="flex items-center gap-2 text-xs font-semibold text-[#4A5568]">
            Status
            <select
              data-testid="cadm03-review-filter-status"
              value={status}
              onChange={(e) => setStatus(e.target.value)}
              className="rounded-xl bg-[#F4F7FB] px-3 py-1.5 text-sm font-normal text-[#1A202C]"
            >
              <option value="">All</option>
              <option value="ACTIVE">ACTIVE</option>
              <option value="EXPIRED">EXPIRED</option>
              <option value="REVOKED">REVOKED</option>
            </select>
          </label>
          <label className="flex items-center gap-2 text-xs font-semibold text-[#4A5568]">
            Role
            <input
              data-testid="cadm03-review-filter-role"
              value={role}
              onChange={(e) => setRole(e.target.value)}
              placeholder="R10"
              className="w-28 rounded-xl bg-[#F4F7FB] px-3 py-1.5 font-mono text-xs font-normal text-[#1A202C]"
            />
          </label>
          <label className="flex items-center gap-2 text-xs font-medium text-[#1A202C]">
            <input
              type="checkbox"
              data-testid="cadm03-review-filter-expired"
              checked={expiredOnly}
              onChange={(e) => setExpiredOnly(e.target.checked)}
              className="rounded border-slate-300"
            />
            Expired validity only
          </label>
        </div>

        {loading && <p className="text-sm text-[#4A5568]">{CADM03_STATE_COPY.loading}</p>}
        {error && <Cadm03StateBanner state="unavailable" testId="cadm03-review-error" message={error} />}
        {!loading && !error && items.length === 0 && (
          <Cadm03StateBanner state="empty" testId="cadm03-review-empty" message="No assignments match these filters." />
        )}

        {!loading && !error && items.length > 0 && (
          <div className="rounded-2xl bg-white shadow-[0_1px_4px_rgba(0,0,0,0.02)] overflow-hidden">
            <div className="overflow-x-auto">
              <table className="w-full text-left text-sm">
                <thead>
                  <tr className="border-b border-[#E2E8F0] text-xs font-semibold uppercase tracking-wider text-[#4A5568]">
                    <th className="px-6 py-3.5">Person</th>
                    <th className="px-6 py-3.5">Role</th>
                    <th className="px-6 py-3.5">Department / Scope</th>
                    <th className="px-6 py-3.5">Valid Until / Assigned Date</th>
                    <th className="px-6 py-3.5">Status</th>
                    <th className="px-6 py-3.5 text-right">Actions</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-[#E2E8F0]/40">
                  {items.map((row) => {
                    const s = String(row.status || '').toUpperCase();
                    const isExpired = s === 'EXPIRED';
                    const isActive = s === 'ACTIVE';
                    return (
                      <tr key={row.id} className="hover:bg-[#F4F7FB]/60">
                        <td className="px-6 py-4 font-mono text-xs text-[#1A202C]">{row.subjectUserId}</td>
                        <td className="px-6 py-4 font-mono font-semibold text-[#1A202C]">{row.roleCode}</td>
                        <td className="px-6 py-4 text-xs text-[#4A5568]">{row.scopeType || 'COLLEGE'}</td>
                        <td className="px-6 py-4 text-xs text-[#4A5568]">
                          {row.validTo ? (
                            <span className={isExpired ? 'font-medium text-rose-700' : ''}>
                              {isExpired ? `Expired: ${row.validTo.slice(0, 10)}` : `Valid until: ${row.validTo.slice(0, 10)}`}
                            </span>
                          ) : (
                            'No end date'
                          )}
                        </td>
                        <td className="px-6 py-4">
                          <span
                            className={
                              isActive
                                ? 'inline-flex items-center gap-1.5 rounded-full bg-emerald-50 px-2.5 py-0.5 text-xs font-semibold text-emerald-700'
                                : isExpired
                                  ? 'inline-flex items-center gap-1.5 rounded-full bg-rose-50 px-2.5 py-0.5 text-xs font-semibold text-rose-700'
                                  : 'inline-flex items-center rounded-full bg-slate-100 px-2.5 py-0.5 text-xs font-semibold text-slate-700'
                            }
                          >
                            {isExpired ? 'Expired' : row.status}
                          </span>
                          {isActive ? (
                            <span className="mt-1 block text-[11px] text-[#4A5568]">
                              takes effect at next sign-in/refresh (gateway cache up to about 15s)
                            </span>
                          ) : null}
                        </td>
                        <td className="px-6 py-4 text-right">
                          {isActive && row.id ? (
                            <button
                              type="button"
                              data-testid={`cadm03-review-revoke-${row.id}`}
                              disabled={busyId === row.id}
                              onClick={() => void revoke(row.id!)}
                              className="rounded-xl border border-slate-200 bg-white px-3 py-1.5 text-xs font-semibold text-rose-700 hover:bg-rose-50"
                            >
                              Manual revoke
                            </button>
                          ) : (
                            <span className="text-xs text-[#4A5568]">—</span>
                          )}
                        </td>
                      </tr>
                    );
                  })}
                </tbody>
              </table>
            </div>
          </div>
        )}
      </section>
    </AccessDeskChrome>
  );
}
