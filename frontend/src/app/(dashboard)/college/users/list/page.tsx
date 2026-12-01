'use client';

import { useEffect, useMemo, useState } from 'react';
import Link from 'next/link';
import { UsersDeskChrome } from '../users-shell';
import { collegeDeskSectionClass } from '../../college-desk-chrome';

type UserRow = {
  id?: string;
  email?: string | null;
  fullName?: string | null;
  username?: string | null;
  status?: string | null;
  accountCategory?: string | null;
  accountCategoryStatus?: string | null;
};

type ListPayload = {
  collegeName?: string | null;
  collegeId?: string;
  viewerPosture?: string;
  viewerReadOnly?: boolean;
  itemCount?: number;
  items?: UserRow[];
  filterableFields?: string[];
  excludedRoles?: string[];
  emptyReason?: string;
  emptyDetail?: string;
  contactMask?: string;
  viewerLimitedScope?: boolean;
  detail?: string;
  errorCode?: string;
};

/**
 * CADM-02 S02 — College user list (US-016).
 * Staff/faculty DEFAULT via service filter; client search only on returned fields.
 */
export default function CollegeUsersListPage() {
  const [error, setError] = useState<string | null>(null);
  const [errorCode, setErrorCode] = useState<string | null>(null);
  const [loading, setLoading] = useState(true);
  const [payload, setPayload] = useState<ListPayload | null>(null);
  const [query, setQuery] = useState('');
  const [statusFilter, setStatusFilter] = useState('ALL');

  useEffect(() => {
    void (async () => {
      setLoading(true);
      try {
        const res = await fetch('/api/college/users?view=list', { cache: 'no-store' });
        const body = (await res.json().catch(() => ({}))) as ListPayload;
        if (!res.ok) {
          setError(String(body.detail || 'User administration service is not ready yet'));
          setErrorCode(String(body.errorCode || ''));
          setPayload(body);
          return;
        }
        setPayload(body);
        setError(null);
        setErrorCode(null);
      } catch {
        setError('User administration service is not ready yet');
        setErrorCode('UNAVAILABLE');
        setPayload(null);
      } finally {
        setLoading(false);
      }
    })();
  }, []);

  const items = Array.isArray(payload?.items) ? payload!.items! : [];
  const filtered = useMemo(() => {
    const q = query.trim().toLowerCase();
    return items.filter((row) => {
      if (statusFilter !== 'ALL' && String(row.status || '').toUpperCase() !== statusFilter) {
        return false;
      }
      if (!q) return true;
      const hay = [row.fullName, row.email, row.username, row.status]
        .map((v) => String(v || '').toLowerCase())
        .join(' ');
      return hay.includes(q);
    });
  }, [items, query, statusFilter]);

  const handoverBlocked = errorCode === 'CADM02_HANDOVER_REQUIRED' || /handover/i.test(error || '');

  return (
    <UsersDeskChrome
      deskKey="users-list"
      collegeName={payload?.collegeName}
      collegeId={payload?.collegeId}
      viewerPosture={payload?.viewerPosture}
      administrationAvailable={!handoverBlocked}
      showAdminLinks={!payload?.viewerReadOnly && !handoverBlocked}
      readOnly={payload?.viewerReadOnly === true}
    >
      <section data-testid="cadm02-user-list" className={`${collegeDeskSectionClass} space-y-3 p-4`}>
        {loading && <p data-testid="cadm02-state-loading">Loading…</p>}

        {!loading && handoverBlocked && (
          <p data-testid="cadm02-user-list-handover-blocked" className="text-sm text-amber-950">
            {error}
          </p>
        )}

        {!loading && error && !handoverBlocked && (
          <p data-testid="cadm02-state-unavailable">{error}</p>
        )}

        {!loading && !error && (
          <>
            <div className="flex flex-col gap-2 sm:flex-row sm:items-center sm:justify-between">
              <label className="flex-1 text-sm text-slate-600">
                <span className="sr-only">Search users</span>
                <input
                  data-testid="cadm02-user-list-search"
                  type="search"
                  value={query}
                  onChange={(e) => setQuery(e.target.value)}
                  placeholder="Search name, email, username, or status"
                  className="w-full rounded border border-slate-200 bg-white px-3 py-2 text-sm"
                />
              </label>
              <label className="text-sm text-slate-600">
                Status
                <select
                  data-testid="cadm02-user-list-status-filter"
                  value={statusFilter}
                  onChange={(e) => setStatusFilter(e.target.value)}
                  className="ml-2 rounded border border-slate-200 bg-white px-2 py-2 text-sm"
                >
                  <option value="ALL">All returned</option>
                  <option value="ACTIVE">ACTIVE</option>
                  <option value="INACTIVE">INACTIVE</option>
                  <option value="PENDING">PENDING</option>
                </select>
              </label>
            </div>

            <p data-testid="cadm02-user-list-scope" className="text-xs text-slate-500">
              Staff and faculty accounts for this college (students and guardians excluded).
              Account category column remains owner-open.
            </p>

            {items.length === 0 && (
              <p data-testid="cadm02-user-list-empty" className="text-sm text-slate-700">
                {payload?.emptyReason === 'NO_AUTHORISED_DEPARTMENT_SCOPE'
                  ? payload.emptyDetail ||
                    'No authorised department scope is available for this limited view.'
                  : 'No authorised staff or faculty accounts are in scope yet.'}
              </p>
            )}
            {payload?.viewerLimitedScope ? (
              <p data-testid="cadm02-user-list-limited" className="text-xs text-slate-500">
                Limited department view — contacts masked ({payload.contactMask || 'DEFAULT'}).
              </p>
            ) : null}

            {items.length > 0 && filtered.length === 0 && (
              <p data-testid="cadm02-user-list-no-match" className="text-sm text-slate-700">
                No matching results for the current search or filter.
              </p>
            )}

            {filtered.length > 0 && (
              <div className="overflow-x-auto rounded border border-slate-200 bg-white">
                <table className="w-full text-left text-sm" data-testid="cadm02-user-list-table">
                  <thead className="bg-slate-50 text-xs uppercase tracking-wide text-slate-500">
                    <tr>
                      <th className="px-3 py-2 font-medium">Name</th>
                      <th className="px-3 py-2 font-medium">Email</th>
                      <th className="px-3 py-2 font-medium">Status</th>
                      <th className="px-3 py-2 font-medium text-right">Open</th>
                    </tr>
                  </thead>
                  <tbody>
                    {filtered.map((row) => (
                      <tr
                        key={row.id}
                        data-testid={`cadm02-user-row-${row.id}`}
                        className="border-t border-slate-100"
                      >
                        <td className="px-3 py-2 font-medium text-slate-900">
                          {row.fullName || '—'}
                        </td>
                        <td className="px-3 py-2 text-slate-600">{row.email || '—'}</td>
                        <td className="px-3 py-2 text-slate-600">{row.status || '—'}</td>
                        <td className="px-3 py-2 text-right">
                          {row.id ? (
                            <Link
                              href={`/college/users/${encodeURIComponent(row.id)}`}
                              className="text-[#1F6FEB] hover:underline"
                              data-testid={`cadm02-user-open-${row.id}`}
                            >
                              View
                            </Link>
                          ) : null}
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            )}

            <p data-testid="cadm02-user-list-count" className="text-xs text-slate-500">
              Showing {filtered.length} of {items.length} returned accounts
            </p>
          </>
        )}
      </section>
    </UsersDeskChrome>
  );
}
