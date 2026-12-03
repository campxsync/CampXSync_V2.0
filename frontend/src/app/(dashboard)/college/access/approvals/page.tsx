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
    <AccessDeskChrome
      deskKey="access-approvals"
      eyebrow="PRINCIPAL R05 · LIMITED APPROVALS"
      titleOverride="Approval queue"
      subtitleOverride="Only roles marked approval required by the ceiling."
    >
      <section data-testid="cadm03-approvals" className="space-y-6">
        {loading && <p className="text-sm text-[#4A5568]">{CADM03_STATE_COPY.loading}</p>}
        {forbidden && <Cadm03StateBanner state="forbidden" testId="cadm03-approvals-forbidden" message={error || ''} />}
        {!loading && !forbidden && error && (
          <Cadm03StateBanner state="unavailable" testId="cadm03-approvals-error" message={error} />
        )}
        {actionError && (
          <Cadm03StateBanner state="error" testId="cadm03-approvals-action-error" message={actionError} />
        )}

        {!loading && !forbidden && !error && (
          <div className="grid gap-6 sm:grid-cols-3">
            <div className="rounded-2xl bg-white p-6 shadow-[0_2px_8px_rgba(0,0,0,0.02)]">
              <div className="flex items-center justify-between">
                <p className="text-xs font-semibold uppercase tracking-wider text-[#4A5568]">Pending review</p>
                <CheckSquare className="h-5 w-5 text-[#4A5568]" />
              </div>
              <p className="mt-2 text-3xl font-bold tracking-tight text-[#1A202C]">{items.length}</p>
              <p className="mt-1 text-xs text-[#4A5568]">Requires R05 sign-off</p>
            </div>
            <div className="rounded-2xl bg-white p-6 shadow-[0_2px_8px_rgba(0,0,0,0.02)]">
              <div className="flex items-center justify-between">
                <p className="text-xs font-semibold uppercase tracking-wider text-[#4A5568]">Ceiling guard</p>
                <ShieldAlert className="h-5 w-5 text-amber-600" />
              </div>
              <p className="mt-2 text-2xl font-bold tracking-tight text-[#1A202C]">Enforced</p>
              <p className="mt-1 text-xs text-[#4A5568]">Requester, approver &amp; target distinct</p>
            </div>
            <div className="rounded-2xl bg-white p-6 shadow-[0_2px_8px_rgba(0,0,0,0.02)]">
              <div className="flex items-center justify-between">
                <p className="text-xs font-semibold uppercase tracking-wider text-[#4A5568]">Rejection policy</p>
                <Clock className="h-5 w-5 text-[#1F6FEB]" />
              </div>
              <p className="mt-2 text-2xl font-bold tracking-tight text-[#1A202C]">3–500 chars</p>
              <p className="mt-1 text-xs text-[#4A5568]">Mandatory reason on reject</p>
            </div>
          </div>
        )}

        {!loading && !forbidden && !error && items.length === 0 && (
          <Cadm03StateBanner state="empty" testId="cadm03-approvals-empty" message="No requests awaiting approval." />
        )}

        {!loading && !forbidden && items.length > 0 && (
          <div className="rounded-2xl bg-white shadow-[0_2px_8px_rgba(0,0,0,0.02)] overflow-hidden">
            <div className="overflow-x-auto">
              <table className="w-full text-left text-sm">
                <thead>
                  <tr className="border-b border-[#E2E8F0] text-xs font-semibold uppercase tracking-wider text-[#4A5568]">
                    <th className="px-6 py-3.5">Person</th>
                    <th className="px-6 py-3.5">Role &amp; ceiling</th>
                    <th className="px-6 py-3.5">Rejection reason (required for Reject)</th>
                    <th className="px-6 py-3.5 text-right">Actions</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-[#E2E8F0]/40">
                  {items.map((row) => (
                    <tr key={row.id} className="hover:bg-[#F4F7FB]/60">
                      <td className="px-6 py-4 font-mono text-xs text-[#1A202C]">{row.subjectUserId}</td>
                      <td className="px-6 py-4">
                        <div className="font-mono font-semibold text-[#1A202C]">{row.roleCode}</div>
                        <span className="mt-1 inline-block rounded-md bg-amber-100 px-2 py-0.5 text-[11px] font-semibold text-amber-800">
                          Ceiling R05 Limit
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
                          className="w-full min-w-[14rem] rounded-xl bg-[#F4F7FB] px-3 py-2 text-xs text-[#1A202C] focus:outline-none"
                        />
                      </td>
                      <td className="px-6 py-4 text-right space-x-2">
                        <button
                          type="button"
                          data-testid={`cadm03-approve-${row.id}`}
                          disabled={busyId === row.id}
                          onClick={() => row.id && void decide(row.id, 'approve')}
                          className="rounded-xl bg-[#1F6FEB] px-4 py-1.5 text-xs font-semibold text-white shadow-[0_2px_6px_rgba(31,111,235,0.2)] hover:bg-[#1F6FEB]/90 disabled:opacity-50"
                        >
                          Approve
                        </button>
                        <button
                          type="button"
                          data-testid={`cadm03-reject-${row.id}`}
                          disabled={busyId === row.id}
                          onClick={() => row.id && void decide(row.id, 'reject')}
                          className="rounded-xl border border-rose-200 bg-white px-4 py-1.5 text-xs font-semibold text-rose-700 hover:bg-rose-50 disabled:opacity-50"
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
