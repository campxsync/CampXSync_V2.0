'use client';

import { useEffect, useState } from 'react';
import { CheckSquare, ShieldAlert, Clock } from 'lucide-react';
import { AccessDeskChrome } from '../access-shell';
import { CADM03_STATE_COPY, Cadm03StateBanner, cadm03ErrorMessage } from '@/components/cadm/Cadm03UiStates';

type Row = { id?: string; subjectUserId?: string; roleCode?: string; status?: string };

/** CADM-03 — Approval queue (S05 Stitch layout). */
export default function CollegeAccessApprovalsPage() {
  const [loading, setLoading] = useState(true);
  const [forbidden, setForbidden] = useState(false);
  const [items, setItems] = useState<Row[]>([]);
  const [error, setError] = useState<string | null>(null);
  const [actionError, setActionError] = useState<string | null>(null);
  const [rejectReasons, setRejectReasons] = useState<Record<string, string>>({});
  const [busyId, setBusyId] = useState<string | null>(null);

  async function load() {
    setLoading(true);
    try {
      const res = await fetch('/api/college/access?view=assignments', { cache: 'no-store' });
      const body = await res.json().catch(() => ({}));
      if (res.status === 403) {
        setForbidden(true);
        setError(String(body.detail || CADM03_STATE_COPY.forbidden));
        return;
      }
      if (!res.ok) {
        setError(String(body.detail || CADM03_STATE_COPY.network));
        return;
      }
      const all = Array.isArray(body.items) ? body.items : [];
      setItems(all.filter((r: Row) => String(r.status || '').toUpperCase() === 'AWAITING_APPROVAL'));
      setError(null);
    } catch {
      setError(CADM03_STATE_COPY.network);
    } finally {
      setLoading(false);
    }
  }

  useEffect(() => {
    void load();
  }, []);

  async function decide(id: string, action: 'approve' | 'reject') {
    setActionError(null);
    let reason = 'Approved';
    if (action === 'reject') {
      reason = String(rejectReasons[id] || '').trim();
      if (reason.length < 3 || reason.length > 500) {
        setActionError('Enter a rejection reason (3–500 characters) before rejecting.');
        return;
      }
    }
    setBusyId(id);
    try {
      const res = await fetch(`/api/college/access/requests/${encodeURIComponent(id)}/${action}`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ reason }),
      });
      const body = await res.json().catch(() => ({}));
      if (!res.ok) {
        setActionError(cadm03ErrorMessage(body));
        return;
      }
      await load();
    } catch {
      setActionError(CADM03_STATE_COPY.network);
    } finally {
      setBusyId(null);
    }
  }

  return (
    <AccessDeskChrome deskKey="access-approvals" eyebrow="PRINCIPAL R05 · LIMITED APPROVALS">
      <section data-testid="cadm03-approvals" className="space-y-6">
        {loading && <p className="text-sm text-slate-600">{CADM03_STATE_COPY.loading}</p>}
        {forbidden && <Cadm03StateBanner state="forbidden" testId="cadm03-approvals-forbidden" message={error || ''} />}
        {!loading && !forbidden && error && (
          <Cadm03StateBanner state="unavailable" testId="cadm03-approvals-error" message={error} />
        )}
        {actionError && (
          <Cadm03StateBanner state="error" testId="cadm03-approvals-action-error" message={actionError} />
        )}

        {!loading && !forbidden && !error && (
          <div className="grid gap-4 sm:grid-cols-3">
            <div className="rounded-2xl border border-slate-200/80 bg-white p-5 shadow-sm">
              <div className="flex items-center justify-between">
                <p className="text-[11px] font-semibold uppercase tracking-wider text-slate-500">Pending review</p>
                <CheckSquare className="h-4 w-4 text-slate-400" />
              </div>
              <p className="mt-2 text-3xl font-bold tracking-tight text-slate-900">{items.length}</p>
              <p className="mt-1 text-xs text-slate-500">Requires R05 sign-off</p>
            </div>
            <div className="rounded-2xl border border-slate-200/80 bg-white p-5 shadow-sm">
              <div className="flex items-center justify-between">
                <p className="text-[11px] font-semibold uppercase tracking-wider text-slate-500">Ceiling guard</p>
                <ShieldAlert className="h-4 w-4 text-amber-600" />
              </div>
              <p className="mt-2 text-2xl font-bold tracking-tight text-slate-900">Enforced</p>
              <p className="mt-1 text-xs text-slate-500">Requester, approver &amp; target distinct</p>
            </div>
            <div className="rounded-2xl border border-slate-200/80 bg-white p-5 shadow-sm">
              <div className="flex items-center justify-between">
                <p className="text-[11px] font-semibold uppercase tracking-wider text-slate-500">Rejection policy</p>
                <Clock className="h-4 w-4 text-slate-400" />
              </div>
              <p className="mt-2 text-2xl font-bold tracking-tight text-slate-900">3–500 chars</p>
              <p className="mt-1 text-xs text-slate-500">Mandatory reason on reject</p>
            </div>
          </div>
        )}

        {!loading && !forbidden && !error && items.length === 0 && (
          <Cadm03StateBanner state="empty" testId="cadm03-approvals-empty" message="No requests awaiting approval." />
        )}

        {!loading && !forbidden && items.length > 0 && (
          <div className="rounded-2xl border border-slate-200/80 bg-white shadow-sm overflow-hidden">
            <div className="overflow-x-auto">
              <table className="w-full text-left text-sm">
                <thead>
                  <tr className="border-b border-slate-100 bg-slate-50/50 text-[11px] font-semibold uppercase tracking-wider text-slate-500">
                    <th className="px-6 py-3">Subject user</th>
                    <th className="px-6 py-3">Role &amp; ceiling</th>
                    <th className="px-6 py-3">Rejection reason (required for Reject)</th>
                    <th className="px-6 py-3 text-right">Actions</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-100">
                  {items.map((row) => (
                    <tr key={row.id} className="hover:bg-slate-50/60">
                      <td className="px-6 py-4 font-mono text-xs text-slate-700">{row.subjectUserId}</td>
                      <td className="px-6 py-4">
                        <div className="font-mono font-semibold text-slate-900">{row.roleCode}</div>
                        <span className="mt-1 inline-block rounded-md bg-amber-50 px-2 py-0.5 text-[11px] font-medium text-amber-800">
                          Awaiting R05 approval
                        </span>
                      </td>
                      <td className="px-6 py-4">
                        <input
                          type="text"
                          maxLength={500}
                          aria-label={`Rejection reason for ${row.id}`}
                          data-testid={`cadm03-reject-reason-${row.id}`}
                          value={row.id ? rejectReasons[row.id] || '' : ''}
                          onChange={(e) => {
                            const val = e.target.value;
                            if (row.id) {
                              setRejectReasons((prev) => ({ ...prev, [row.id!]: val }));
                            }
                          }}
                          placeholder="Required when rejecting (3–500 chars)"
                          className="w-full min-w-[14rem] rounded-xl border border-slate-200 bg-slate-50/70 px-3 py-1.5 text-xs focus:border-slate-400 focus:outline-none"
                        />
                      </td>
                      <td className="px-6 py-4 text-right space-x-2">
                        <button
                          type="button"
                          data-testid={`cadm03-approve-${row.id}`}
                          disabled={busyId === row.id}
                          onClick={() => row.id && void decide(row.id, 'approve')}
                          className="rounded-xl border border-slate-200 bg-white px-3.5 py-1.5 text-xs font-semibold text-slate-900 shadow-sm hover:bg-emerald-50 hover:border-emerald-300 hover:text-emerald-900 disabled:opacity-50"
                        >
                          Approve
                        </button>
                        <button
                          type="button"
                          data-testid={`cadm03-reject-${row.id}`}
                          disabled={busyId === row.id}
                          onClick={() => row.id && void decide(row.id, 'reject')}
                          className="rounded-xl bg-rose-700 px-3.5 py-1.5 text-xs font-semibold text-white hover:bg-rose-800 disabled:opacity-50"
                        >
                          Reject
                        </button>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          </div>
        )}
      </section>
    </AccessDeskChrome>
  );
}
