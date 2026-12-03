'use client';

import { useEffect, useState } from 'react';
import { CheckCircle2, Clock, Ban, ShieldCheck } from 'lucide-react';
import { AccessDeskChrome } from '../access-shell';
import { CADM03_STATE_COPY, Cadm03StateBanner } from '@/components/cadm/Cadm03UiStates';

type Row = {
  id?: string;
  roleCode?: string;
  subjectUserId?: string;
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
    <AccessDeskChrome deskKey="access-review" eyebrow="COMPLIANCE & AUDIT">
      <section data-testid="cadm03-access-review" className="space-y-6">
        {/* Top 4 KPI cards matching Stitch S08 */}
        <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
          <div className="rounded-2xl border border-slate-200/80 bg-white p-5 shadow-sm">
            <div className="flex items-center justify-between">
              <p className="text-[11px] font-semibold uppercase tracking-wider text-slate-500">Active grants</p>
              <CheckCircle2 className="h-4 w-4 text-emerald-600" />
            </div>
            <p className="mt-2 text-3xl font-bold tracking-tight text-slate-900">{activeCount}</p>
            <p className="mt-1 text-xs text-slate-500">Currently in validity window</p>
          </div>
          <div className="rounded-2xl border border-slate-200/80 bg-white p-5 shadow-sm">
            <div className="flex items-center justify-between">
              <p className="text-[11px] font-semibold uppercase tracking-wider text-slate-500">Pending review</p>
              <Clock className="h-4 w-4 text-amber-600" />
            </div>
            <p className="mt-2 text-3xl font-bold tracking-tight text-slate-900">{pendingCount}</p>
            <p className="mt-1 text-xs text-amber-700">In workflow</p>
          </div>
          <div className="rounded-2xl border border-slate-200/80 bg-white p-5 shadow-sm">
            <div className="flex items-center justify-between">
              <p className="text-[11px] font-semibold uppercase tracking-wider text-slate-500">Expired / invalid</p>
              <Ban className="h-4 w-4 text-rose-600" />
            </div>
            <p className="mt-2 text-3xl font-bold tracking-tight text-slate-900">{expiredCount}</p>
            <p className="mt-1 text-xs text-slate-500">Grants no access</p>
          </div>
          <div className="rounded-2xl border border-slate-200/80 bg-white p-5 shadow-sm">
            <div className="flex items-center justify-between">
              <p className="text-[11px] font-semibold uppercase tracking-wider text-slate-500">Total in view</p>
              <ShieldCheck className="h-4 w-4 text-slate-400" />
            </div>
            <p className="mt-2 text-3xl font-bold tracking-tight text-slate-900">{items.length}</p>
            <p className="mt-1 text-xs text-slate-500">College-scoped records</p>
          </div>
        </div>

        {/* Filter bar */}
        <div className="flex flex-wrap items-center gap-4 rounded-2xl border border-slate-200/80 bg-white px-5 py-3.5 shadow-sm text-sm">
          <label className="flex items-center gap-2 text-xs font-semibold text-slate-600">
            Status
            <select
              data-testid="cadm03-review-filter-status"
              value={status}
              onChange={(e) => setStatus(e.target.value)}
              className="rounded-xl border border-slate-200 bg-slate-50/70 px-3 py-1.5 text-sm font-normal text-slate-900"
            >
              <option value="">All</option>
              <option value="ACTIVE">ACTIVE</option>
              <option value="EXPIRED">EXPIRED</option>
              <option value="REVOKED">REVOKED</option>
            </select>
          </label>
          <label className="flex items-center gap-2 text-xs font-semibold text-slate-600">
            Role
            <input
              data-testid="cadm03-review-filter-role"
              value={role}
              onChange={(e) => setRole(e.target.value)}
              placeholder="R10"
              className="w-28 rounded-xl border border-slate-200 bg-slate-50/70 px-3 py-1.5 font-mono text-xs font-normal text-slate-900"
            />
          </label>
          <label className="flex items-center gap-2 text-xs font-medium text-slate-700">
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

        {loading && <p className="text-sm text-slate-600">{CADM03_STATE_COPY.loading}</p>}
        {error && <Cadm03StateBanner state="unavailable" testId="cadm03-review-error" message={error} />}
        {!loading && !error && items.length === 0 && (
          <Cadm03StateBanner state="empty" testId="cadm03-review-empty" message="No assignments match these filters." />
        )}

        {!loading && !error && items.length > 0 && (
          <div className="rounded-2xl border border-slate-200/80 bg-white shadow-sm overflow-hidden">
            <div className="overflow-x-auto">
              <table className="w-full text-left text-sm">
                <thead>
                  <tr className="border-b border-slate-100 bg-slate-50/50 text-[11px] font-semibold uppercase tracking-wider text-slate-500">
                    <th className="px-6 py-3">Subject user</th>
                    <th className="px-6 py-3">Role</th>
                    <th className="px-6 py-3">Valid until</th>
                    <th className="px-6 py-3">Status</th>
                    <th className="px-6 py-3 text-right">Actions</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-100">
                  {items.map((row) => {
                    const s = String(row.status || '').toUpperCase();
                    const isExpired = s === 'EXPIRED';
                    const isActive = s === 'ACTIVE';
                    return (
                      <tr key={row.id} className="hover:bg-slate-50/60">
                        <td className="px-6 py-3.5 font-mono text-xs text-slate-700">{row.subjectUserId}</td>
                        <td className="px-6 py-3.5 font-mono font-semibold text-slate-900">{row.roleCode}</td>
                        <td className="px-6 py-3.5 text-xs text-slate-600">
                          {row.validTo ? (
                            <span className={isExpired ? 'font-medium text-rose-700' : ''}>
                              {isExpired ? `Expired: ${row.validTo.slice(0, 10)}` : `Valid until: ${row.validTo.slice(0, 10)}`}
                            </span>
                          ) : (
                            'No end date'
                          )}
                        </td>
                        <td className="px-6 py-3.5">
                          <span
                            className={
                              isActive
                                ? 'inline-flex items-center gap-1.5 rounded-full bg-emerald-50 px-2.5 py-0.5 text-xs font-medium text-emerald-800'
                                : isExpired
                                  ? 'inline-flex items-center gap-1.5 rounded-full bg-rose-50 px-2.5 py-0.5 text-xs font-medium text-rose-800'
                                  : 'inline-flex items-center rounded-full bg-slate-100 px-2.5 py-0.5 text-xs font-medium text-slate-700'
                            }
                          >
                            {isExpired ? 'Expired' : row.status}
                          </span>
                          {isActive ? (
                            <span className="mt-1 block text-[11px] text-slate-500">
                              takes effect at next sign-in/refresh (gateway cache up to about 15s)
                            </span>
                          ) : null}
                        </td>
                        <td className="px-6 py-3.5 text-right">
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
                            <span className="text-xs text-slate-400">—</span>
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
