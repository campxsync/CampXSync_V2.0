'use client';

import { useEffect, useState } from 'react';
import { AccessDeskChrome } from '../access-shell';
import { collegeDeskSectionClass } from '../../college-desk-chrome';
import { CADM03_STATE_COPY, Cadm03StateBanner, cadm03ErrorMessage } from '@/components/cadm/Cadm03UiStates';

type Row = { id?: string; subjectUserId?: string; roleCode?: string; status?: string };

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
    <AccessDeskChrome deskKey="access-approvals">
      <section data-testid="cadm03-approvals" className={`${collegeDeskSectionClass} space-y-4 p-4`}>
        {loading && <p>{CADM03_STATE_COPY.loading}</p>}
        {forbidden && <Cadm03StateBanner state="forbidden" testId="cadm03-approvals-forbidden" message={error || ''} />}
        {!loading && !forbidden && error && (
          <Cadm03StateBanner state="unavailable" testId="cadm03-approvals-error" message={error} />
        )}
        {actionError && (
          <Cadm03StateBanner state="error" testId="cadm03-approvals-action-error" message={actionError} />
        )}
        {!loading && !forbidden && !error && items.length === 0 && (
          <Cadm03StateBanner state="empty" testId="cadm03-approvals-empty" message="No requests awaiting approval." />
        )}
        {!loading && !forbidden && items.length > 0 && (
          <table className="w-full text-left text-sm">
            <thead>
              <tr className="border-b text-xs uppercase text-slate-500">
                <th className="py-2 pr-4">Role</th>
                <th className="py-2 pr-4">Subject</th>
                <th className="py-2 pr-4">Rejection reason (required for Reject)</th>
                <th className="py-2">Actions</th>
              </tr>
            </thead>
            <tbody>
              {items.map((row) => (
                <tr key={row.id} className="border-b border-slate-100">
                  <td className="py-2 pr-4 font-mono">{row.roleCode}</td>
                  <td className="py-2 pr-4 font-mono text-xs">{row.subjectUserId}</td>
                  <td className="py-2 pr-4">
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
                      className="w-full min-w-[14rem] rounded border border-slate-200 px-2 py-1 text-xs"
                    />
                  </td>
                  <td className="py-2 space-x-2">
                    <button
                      type="button"
                      data-testid={`cadm03-approve-${row.id}`}
                      disabled={busyId === row.id}
                      onClick={() => row.id && void decide(row.id, 'approve')}
                      className="rounded bg-emerald-700 px-2 py-1 text-xs text-white"
                    >
                      Approve
                    </button>
                    <button
                      type="button"
                      data-testid={`cadm03-reject-${row.id}`}
                      disabled={busyId === row.id}
                      onClick={() => row.id && void decide(row.id, 'reject')}
                      className="rounded bg-rose-700 px-2 py-1 text-xs text-white"
                    >
                      Reject
                    </button>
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