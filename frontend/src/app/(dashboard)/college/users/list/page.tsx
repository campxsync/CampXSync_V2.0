'use client';

import { useEffect, useMemo, useState } from 'react';
import Link from 'next/link';
import { UsersDeskChrome } from '../users-shell';
import { collegeDeskSectionClass } from '../../college-desk-chrome';
import {
  CADM02_STATE_COPY,
  Cadm02FaultSwitch,
  Cadm02StateBanner,
  useCadm02DevFault,
  withCadm02Fault,
} from '@/components/cadm/Cadm02UiStates';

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
  const [fault, setFault] = useCadm02DevFault();
  const [error, setError] = useState<string | null>(null);
  const [errorCode, setErrorCode] = useState<string | null>(null);
  const [loading, setLoading] = useState(true);
  const [payload, setPayload] = useState<ListPayload | null>(null);
  const [query, setQuery] = useState('');
  const [statusFilter, setStatusFilter] = useState('ALL');

  useEffect(() => {
    if (fault === 'loading' || fault === 'action-in-progress') {
      setLoading(true);
      setError(null);
      setPayload(null);
      return;
    }
    void (async () => {
      setLoading(true);
      try {
        const res = await fetch(withCadm02Fault('/api/college/users?view=list', fault), {
          cache: 'no-store',
        });
        const body = (await res.json().catch(() => ({}))) as ListPayload;
        if (!res.ok) {
          setError(String(body.detail || CADM02_STATE_COPY.network));
          setErrorCode(String(body.errorCode || ''));
          setPayload(body);
          return;
        }
        setPayload(body);
        setError(null);
        setErrorCode(null);
      } catch {
        setError(CADM02_STATE_COPY.network);
        setErrorCode('UNAVAILABLE');
        setPayload(null);
      } finally {
        setLoading(false);
      }
    })();
  }, [fault]);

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

  const handoverBlocked =
    errorCode === 'CADM02_HANDOVER_REQUIRED' ||
    /handover/i.test(error || '') ||
    fault === 'handover-absent';
  const wrongCollege =
    errorCode === 'CADM02_SCOPE_VIOLATION' ||
    /outside your college scope/i.test(error || '') ||
    fault === 'wrong-college';
  const revoked =
    errorCode === 'CADM02_AUTHORITY_REVOKED' ||
    /authority for this action was withdrawn/i.test(error || '') ||
    fault === 'revoked';

  return (
    <UsersDeskChrome
      deskKey="users-list"
      collegeName={payload?.collegeName}
      collegeId={payload?.collegeId}
      viewerPosture={payload?.viewerPosture}
      administrationAvailable={!handoverBlocked}
      showAdminLinks={!payload?.viewerReadOnly && !handoverBlocked}
      readOnly={payload?.viewerReadOnly === true}
      banner={<Cadm02FaultSwitch fault={fault} onChange={setFault} />}
    >
      <section data-testid="cadm02-user-list" className={`${collegeDeskSectionClass} space-y-3 p-4`}>
        {loading && (
          <p data-testid="cadm02-state-loading">
            {fault === 'action-in-progress'
              ? CADM02_STATE_COPY.actionInProgress
              : CADM02_STATE_COPY.loading}
          </p>
        )}

        {!loading && handoverBlocked && (
          <p data-testid="cadm02-user-list-handover-blocked" className="text-sm text-amber-950">
            {error || CADM02_STATE_COPY.handoverAbsent}
          </p>
        )}

        {!loading && wrongCollege && (
          <Cadm02StateBanner
            state="wrong-college"
            testId="cadm02-state-wrong-college"
            message={CADM02_STATE_COPY.wrongCollege}
          />
        )}
        {!loading && revoked && (
          <Cadm02StateBanner
            state="revoked"
            testId="cadm02-state-revoked"
            message={CADM02_STATE_COPY.revoked}
          />
        )}

        {!loading && error && !handoverBlocked && !wrongCollege && !revoked && (
          <p
            data-testid={
              fault === 'auth-unavailable'
                ? 'cadm02-state-auth-unavailable'
                : fault === 'audit-unavailable'
                  ? 'cadm02-state-audit-unavailable'
                  : 'cadm02-state-unavailable'
            }
          >
            {error}
          </p>
        )}

        {payload?.viewerReadOnly ? (
          <Cadm02StateBanner
            state="read-only"
            testId="cadm02-state-readonly"
            message={CADM02_STATE_COPY.readOnly}
          />
        ) : null}
        {payload?.viewerLimitedScope ? (
          <Cadm02StateBanner
            state="limited"
            testId="cadm02-state-limited"
            message={CADM02_STATE_COPY.limited}
          />
        ) : null}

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
              <p
                data-testid={
                  payload?.emptyReason === 'NO_AUTHORISED_CATEGORIES' ||
                  payload?.emptyReason === 'NO_AUTHORISED_DEPARTMENT_SCOPE'
                    ? 'cadm02-user-list-no-categories'
                    : 'cadm02-user-list-empty'
                }
                className="text-sm text-slate-700"
              >
                {payload?.emptyReason === 'NO_AUTHORISED_CATEGORIES'
                  ? payload.emptyDetail || CADM02_STATE_COPY.noCategories
                  : payload?.emptyReason === 'NO_AUTHORISED_DEPARTMENT_SCOPE'
                    ? payload.emptyDetail ||
                      'No authorised department scope is available for this limited view.'
                    : payload?.emptyDetail || CADM02_STATE_COPY.validEmpty}
              </p>
            )}
            {payload?.viewerLimitedScope ? (
              <p data-testid="cadm02-user-list-limited" className="text-xs text-slate-500">
                Limited department view — contacts masked ({payload.contactMask || 'DEFAULT'}).
              </p>
            ) : null}

            {items.length > 0 && filtered.length === 0 && (
              <p data-testid="cadm02-user-list-no-match" className="text-sm text-slate-700">
                {CADM02_STATE_COPY.noSearchResults}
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
