'use client';

import { useEffect, useState } from 'react';
import Link from 'next/link';
import { AccessDeskChrome } from '../access-shell';
import { collegeDeskSectionClass } from '../../college-desk-chrome';
import { CADM03_STATE_COPY, Cadm03StateBanner } from '@/components/cadm/Cadm03UiStates';

type AssignmentRow = {
  id?: string;
  subjectUserId?: string;
  roleCode?: string;
  status?: string;
  validFrom?: string | null;
  validTo?: string | null;
};

type AssignmentsPayload = {
  collegeId?: string;
  items?: AssignmentRow[];
  detail?: string;
};

function statusBadge(status: string | undefined) {
  const s = String(status || '').toUpperCase();
  const pending = s === 'PENDING';
  const active = s === 'ACTIVE';
  return (
    <span
      data-testid="cadm03-pending-vs-active"
      data-cadm03-assignment-status={s || 'UNKNOWN'}
      className={
        pending
          ? 'rounded bg-amber-100 px-2 py-0.5 text-xs font-medium text-amber-950'
          : active
            ? 'rounded bg-emerald-100 px-2 py-0.5 text-xs font-medium text-emerald-950'
            : 'rounded bg-slate-100 px-2 py-0.5 text-xs text-slate-700'
      }
    >
      {s || '—'}
    </span>
  );
}

/** CADM-03 US-012 — Assignments list. */
export default function CollegeAccessAssignmentsPage() {
  const [loading, setLoading] = useState(true);
  const [forbidden, setForbidden] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [payload, setPayload] = useState<AssignmentsPayload | null>(null);
  const [busyId, setBusyId] = useState<string | null>(null);

  async function loadAssignments() {
    setLoading(true);
    try {
      const res = await fetch('/api/college/access?view=assignments', { cache: 'no-store' });
      const body = (await res.json().catch(() => ({}))) as AssignmentsPayload;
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
  }

  useEffect(() => {
    void loadAssignments();
  }, []);

  async function mutate(id: string, action: 'apply' | 'revoke') {
    setBusyId(id);
    try {
      const path =
        action === 'apply'
          ? `/api/college/access/requests/${encodeURIComponent(id)}/apply`
          : `/api/college/access/assignments/${encodeURIComponent(id)}/revoke`;
      await fetch(path, { method: 'POST' });
      await loadAssignments();
    } finally {
      setBusyId(null);
    }
  }

  const items = Array.isArray(payload?.items) ? payload.items : [];

  return (
    <AccessDeskChrome deskKey="access-assignments" collegeId={payload?.collegeId}>
      <section data-testid="cadm03-assignments" className={`${collegeDeskSectionClass} space-y-4 p-4`}>
        {loading && <p>{CADM03_STATE_COPY.loading}</p>}
        {forbidden && <Cadm03StateBanner state="forbidden" testId="cadm03-forbidden" message={error || ''} />}
        {!loading && !forbidden && error && (
          <Cadm03StateBanner state="unavailable" testId="cadm03-state-unavailable" message={error} />
        )}
        {!loading && !forbidden && !error && items.length === 0 && (
          <Cadm03StateBanner
            state="empty"
            testId="cadm03-state-unavailable"
            message={CADM03_STATE_COPY.validEmptyAssignments}
          />
        )}
        {!loading && !forbidden && !error && items.length > 0 && (
          <table className="w-full text-left text-sm">
            <thead>
              <tr className="border-b border-slate-200 text-xs uppercase text-slate-500">
                <th className="py-2 pr-4">Role</th>
                <th className="py-2 pr-4">Subject user</th>
                <th className="py-2 pr-4">Status</th>
                <th className="py-2 pr-4">Detail</th>
                <th className="py-2">Actions</th>
              </tr>
            </thead>
            <tbody>
              {items.map((row) => (
                <tr key={row.id} className="border-b border-slate-100">
                  <td className="py-2 pr-4 font-mono">{row.roleCode || '—'}</td>
                  <td className="py-2 pr-4 break-all font-mono text-xs">{row.subjectUserId || '—'}</td>
                  <td className="py-2 pr-4">{statusBadge(row.status)}</td>
                  <td className="py-2 pr-4">
                    {row.id ? (
                      <Link
                        href={`/college/access/assignments/${encodeURIComponent(row.id)}`}
                        className="text-[#1F6FEB] hover:underline"
                        data-testid={`cadm03-assignment-link-${row.id}`}
                      >
                        Open
                      </Link>
                    ) : (
                      '—'
                    )}
                  </td>
                  <td className="py-2 space-x-2">
                    {row.status === 'APPROVED' && row.id ? (
                      <button
                        type="button"
                        data-testid={`cadm03-apply-${row.id}`}
                        disabled={busyId === row.id}
                        onClick={() => void mutate(row.id!, 'apply')}
                        className="rounded bg-[#1F6FEB] px-2 py-1 text-xs text-white"
                      >
                        Apply
                      </button>
                    ) : null}
                    {row.status === 'ACTIVE' && row.id ? (
                      <button
                        type="button"
                        data-testid={`cadm03-revoke-${row.id}`}
                        disabled={busyId === row.id}
                        onClick={() => void mutate(row.id!, 'revoke')}
                        className="rounded bg-rose-800 px-2 py-1 text-xs text-white"
                      >
                        Revoke
                      </button>
                    ) : null}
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