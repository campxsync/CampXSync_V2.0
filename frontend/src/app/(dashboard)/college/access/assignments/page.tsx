'use client';

import { useEffect, useMemo, useState } from 'react';
import Link from 'next/link';
import { Plus, Search, ChevronRight } from 'lucide-react';
import { AccessDeskChrome } from '../access-shell';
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
  const pending =
    s === 'PENDING' ||
    s === 'SUBMITTED' ||
    s === 'VALIDATED' ||
    s === 'AWAITING_APPROVAL' ||
    s === 'APPROVED' ||
    s === 'APPLYING';
  const active = s === 'ACTIVE';
  const expired = s === 'EXPIRED';
  return (
    <span
      data-testid="cadm03-pending-vs-active"
      data-cadm03-assignment-status={s || 'UNKNOWN'}
      className={
        pending
          ? 'inline-flex items-center gap-1.5 rounded-full bg-amber-50 px-2.5 py-0.5 text-xs font-medium text-amber-800'
          : active
            ? 'inline-flex items-center gap-1.5 rounded-full bg-emerald-50 px-2.5 py-0.5 text-xs font-medium text-emerald-800'
            : expired
              ? 'inline-flex items-center gap-1.5 rounded-full bg-rose-50 px-2.5 py-0.5 text-xs font-medium text-rose-800'
              : 'inline-flex items-center rounded-full bg-slate-100 px-2.5 py-0.5 text-xs font-medium text-slate-700'
      }
    >
      {(pending || active || expired) && (
        <span
          className={
            pending
              ? 'h-1.5 w-1.5 rounded-full bg-amber-500'
              : active
                ? 'h-1.5 w-1.5 rounded-full bg-emerald-500'
                : 'h-1.5 w-1.5 rounded-full bg-rose-500'
          }
        />
      )}
      {expired ? 'Expired' : s || '—'}
    </span>
  );
}

/** CADM-03 US-012 — Assignments list (S03 Stitch layout). */
export default function CollegeAccessAssignmentsPage() {
  const [loading, setLoading] = useState(true);
  const [forbidden, setForbidden] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [payload, setPayload] = useState<AssignmentsPayload | null>(null);
  const [busyId, setBusyId] = useState<string | null>(null);
  const [searchTerm, setSearchTerm] = useState('');
  const [statusFilter, setStatusFilter] = useState('');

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
  const filtered = useMemo(() => {
    return items.filter((row) => {
      if (statusFilter && String(row.status || '').toUpperCase() !== statusFilter) return false;
      if (searchTerm.trim()) {
        const q = searchTerm.trim().toLowerCase();
        const role = String(row.roleCode || '').toLowerCase();
        const subj = String(row.subjectUserId || '').toLowerCase();
        if (!role.includes(q) && !subj.includes(q)) return false;
      }
      return true;
    });
  }, [items, statusFilter, searchTerm]);

  return (
    <AccessDeskChrome
      deskKey="access-assignments"
      collegeId={payload?.collegeId}
      eyebrow="CADM-03 / ACCESS ADMIN"
      actions={
        <Link
          href="/college/access/request"
          className="inline-flex items-center gap-2 rounded-full border border-slate-200 bg-white px-4 py-2 text-sm font-semibold text-slate-900 shadow-sm hover:bg-slate-50"
        >
          <Plus className="h-4 w-4" />
          New assignment
        </Link>
      }
    >
      <section data-testid="cadm03-assignments" className="space-y-4">
        {loading && <p className="text-sm text-slate-600">{CADM03_STATE_COPY.loading}</p>}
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
          <>
            <div className="flex flex-wrap items-center justify-between gap-3 rounded-2xl border border-slate-200/80 bg-white px-4 py-3 shadow-sm">
              <div className="flex flex-wrap items-center gap-3">
                <div className="relative">
                  <Search className="pointer-events-none absolute left-3 top-2.5 h-4 w-4 text-slate-400" />
                  <input
                    value={searchTerm}
                    onChange={(e) => setSearchTerm(e.target.value)}
                    placeholder="Filter assignments..."
                    className="w-60 rounded-xl border border-slate-200 bg-slate-50/60 py-1.5 pl-9 pr-3 text-sm text-slate-800 focus:border-slate-400 focus:outline-none"
                  />
                </div>
                <select
                  value={statusFilter}
                  onChange={(e) => setStatusFilter(e.target.value)}
                  className="rounded-xl border border-slate-200 bg-white px-3 py-1.5 text-sm text-slate-700"
                >
                  <option value="">All Statuses</option>
                  <option value="ACTIVE">Active</option>
                  <option value="EXPIRED">Expired</option>
                  <option value="AWAITING_APPROVAL">Awaiting approval</option>
                  <option value="APPROVED">Approved</option>
                  <option value="REVOKED">Revoked</option>
                </select>
              </div>
              <span className="text-xs text-slate-500">Showing {filtered.length} entries</span>
            </div>

            <div className="rounded-2xl border border-slate-200/80 bg-white shadow-sm overflow-hidden">
              <div className="overflow-x-auto">
                <table className="w-full text-left text-sm">
                  <thead>
                    <tr className="border-b border-slate-100 bg-slate-50/50 text-[11px] font-semibold uppercase tracking-wider text-slate-500">
                      <th className="px-6 py-3">Subject user</th>
                      <th className="px-6 py-3">Role</th>
                      <th className="px-6 py-3">Status</th>
                      <th className="px-6 py-3">Validity</th>
                      <th className="px-6 py-3">Detail</th>
                      <th className="px-6 py-3 text-right">Actions</th>
                    </tr>
                  </thead>
                  <tbody className="divide-y divide-slate-100">
                    {filtered.map((row) => (
                      <tr key={row.id} className="hover:bg-slate-50/60">
                        <td className="px-6 py-3.5 break-all font-mono text-xs text-slate-700">{row.subjectUserId || '—'}</td>
                        <td className="px-6 py-3.5 font-mono font-semibold text-slate-900">{row.roleCode || '—'}</td>
                        <td className="px-6 py-3.5">{statusBadge(row.status)}</td>
                        <td className="px-6 py-3.5 text-xs text-slate-600">
                          {row.validFrom ? row.validFrom.slice(0, 10) : '—'} → {row.validTo ? row.validTo.slice(0, 10) : 'No end'}
                        </td>
                        <td className="px-6 py-3.5">
                          {row.id ? (
                            <Link
                              href={`/college/access/assignments/${encodeURIComponent(row.id)}`}
                              className="inline-flex items-center gap-1 text-xs font-semibold text-[#1F6FEB] hover:underline"
                              data-testid={`cadm03-assignment-link-${row.id}`}
                            >
                              Open
                              <ChevronRight className="h-3.5 w-3.5" />
                            </Link>
                          ) : (
                            '—'
                          )}
                        </td>
                        <td className="px-6 py-3.5 text-right space-x-2">
                          {row.status === 'APPROVED' && row.id ? (
                            <button
                              type="button"
                              data-testid={`cadm03-apply-${row.id}`}
                              disabled={busyId === row.id}
                              onClick={() => void mutate(row.id!, 'apply')}
                              className="rounded-lg bg-[#1F6FEB] px-3 py-1 text-xs font-medium text-white hover:bg-blue-700"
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
                              className="rounded-lg bg-rose-700 px-3 py-1 text-xs font-medium text-white hover:bg-rose-800"
                            >
                              Revoke
                            </button>
                          ) : null}
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            </div>
          </>
        )}
      </section>
    </AccessDeskChrome>
  );
}
