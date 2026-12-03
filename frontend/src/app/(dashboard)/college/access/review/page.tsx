'use client';

import { useEffect, useState } from 'react';
import { AccessDeskChrome } from '../access-shell';
import { collegeDeskSectionClass } from '../../college-desk-chrome';
import { CADM03_STATE_COPY, Cadm03StateBanner } from '@/components/cadm/Cadm03UiStates';

type Row = { id?: string; roleCode?: string; subjectUserId?: string; status?: string; validTo?: string | null };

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

  return (
    <AccessDeskChrome deskKey="access-review">
      <section data-testid="cadm03-access-review" className={`${collegeDeskSectionClass} space-y-4 p-4`}>
        <h2 className="text-lg font-medium text-slate-900">Access review</h2>
        <div className="flex flex-wrap gap-3 text-sm">
          <label>
            Status
            <select
              data-testid="cadm03-review-filter-status"
              value={status}
              onChange={(e) => setStatus(e.target.value)}
              className="ml-2 rounded border border-slate-200 px-2 py-1"
            >
              <option value="">All</option>
              <option value="ACTIVE">ACTIVE</option>
              <option value="EXPIRED">EXPIRED</option>
              <option value="REVOKED">REVOKED</option>
            </select>
          </label>
          <label>
            Role
            <input
              data-testid="cadm03-review-filter-role"
              value={role}
              onChange={(e) => setRole(e.target.value)}
              placeholder="R10"
              className="ml-2 rounded border border-slate-200 px-2 py-1 font-mono text-xs"
            />
          </label>
          <label className="flex items-center gap-2">
            <input
              type="checkbox"
              data-testid="cadm03-review-filter-expired"
              checked={expiredOnly}
              onChange={(e) => setExpiredOnly(e.target.checked)}
            />
            Expired validity only
          </label>
        </div>
        {loading && <p>{CADM03_STATE_COPY.loading}</p>}
        {error && <Cadm03StateBanner state="unavailable" testId="cadm03-review-error" message={error} />}
        {!loading && !error && items.length === 0 && (
          <Cadm03StateBanner state="empty" testId="cadm03-review-empty" message="No assignments match these filters." />
        )}
        {!loading && !error && items.length > 0 && (
          <table className="w-full text-left text-sm">
            <thead>
              <tr className="border-b text-xs uppercase text-slate-500">
                <th className="py-2 pr-4">Role</th>
                <th className="py-2 pr-4">Subject</th>
                <th className="py-2 pr-4">Status</th>
                <th className="py-2">Revoke</th>
              </tr>
            </thead>
            <tbody>
              {items.map((row) => (
                <tr key={row.id} className="border-b border-slate-100">
                  <td className="py-2 pr-4 font-mono">{row.roleCode}</td>
                  <td className="py-2 pr-4 font-mono text-xs">{row.subjectUserId}</td>
                  <td className="py-2 pr-4">
                    {row.status}
                    {row.status === 'ACTIVE' ? (
                      <span className="ml-2 block text-xs text-slate-500">
                        takes effect at next sign-in/refresh (web pages; gateway cache up to about 15s)
                      </span>
                    ) : null}
                  </td>
                  <td className="py-2">
                    {row.status === 'ACTIVE' && row.id ? (
                      <button
                        type="button"
                        data-testid={`cadm03-review-revoke-${row.id}`}
                        disabled={busyId === row.id}
                        onClick={() => void revoke(row.id!)}
                        className="rounded bg-rose-800 px-2 py-1 text-xs text-white"
                      >
                        Revoke
                      </button>
                    ) : (
                      '—'
                    )}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        )}
      </section>
    </AccessDeskChrome>
  );
}