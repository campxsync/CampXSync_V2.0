'use client';

import { Suspense, useEffect, useState } from 'react';
import Link from 'next/link';
import { useSearchParams } from 'next/navigation';
import { Search, AlertCircle } from 'lucide-react';
import { DirectoryShell } from '../directory-shell';

type StudentRow = {
  id: string;
  enrollmentNo?: string;
  admissionNo?: string;
  displayName?: string;
  firstName?: string;
  lastName?: string;
  status?: string;
  programName?: string;
  batchName?: string;
  institutionalEmail?: string;
  linkStatus?: string;
  sourceLabel?: string;
  lastRefreshedAt?: string;
};

type SearchResponse = {
  items?: StudentRow[];
  hasMore?: boolean;
  nextCursor?: string | null;
  limit?: number;
  sourceLabel?: string;
  lastRefreshedAt?: string;
  scopeNotice?: string;
  message?: string;
  errorCode?: string;
};

function StudentDirectoryContent() {
  const searchParams = useSearchParams();
  const initialQuery = searchParams?.get('search') || '';
  const [search, setSearch] = useState(initialQuery);
  const [limit, setLimit] = useState(25);
  const [items, setItems] = useState<StudentRow[]>([]);
  const [meta, setMeta] = useState<{ sourceLabel?: string; lastRefreshedAt?: string; scopeNotice?: string }>({});
  const [error, setError] = useState<string | null>(null);
  const [loading, setLoading] = useState(false);
  const [hasSearched, setHasSearched] = useState(false);

  const runSearch = async (queryText: string, pageLimit: number, cursor?: string) => {
    const q = queryText.trim();
    if (q.length < 2) {
      setError('Enter at least 2 characters to search students.');
      setItems([]);
      return;
    }
    setLoading(true);
    setError(null);
    setHasSearched(true);
    try {
      const qs = new URLSearchParams({
        view: 'students',
        search: q,
        limit: String(pageLimit),
      });
      if (cursor) qs.set('cursor', cursor);
      const res = await fetch(`/api/college/directory?${qs.toString()}`, { cache: 'no-store' });
      const body = (await res.json().catch(() => ({}))) as SearchResponse;
      if (!res.ok) {
        setError(body.message || 'Student directory search failed.');
        setItems([]);
      } else {
        setItems(body.items || []);
        setMeta({
          sourceLabel: body.sourceLabel || 'Student Module',
          lastRefreshedAt: body.lastRefreshedAt,
          scopeNotice: body.scopeNotice,
        });
      }
    } catch {
      setError('Unable to reach directory service.');
      setItems([]);
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    if (initialQuery.trim().length >= 2) {
      void runSearch(initialQuery, limit);
    }
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  const handleSubmit = (e: React.FormEvent) => {
    e.preventDefault();
    void runSearch(search, limit);
  };

  return (
    <DirectoryShell
      title="Student Directory"
      subtitle="Active students only · T1 Basic & T2 Institutional Contact · Read-only view."
    >
      <div className="space-y-4">
        <div className="flex flex-wrap items-center gap-2 text-xs">
          <span className="px-2.5 py-1 rounded-full bg-[#EFF6FF] text-[#1D4ED8] font-medium border border-[#BFDBFE]">
            Source: {meta.sourceLabel || 'Student Module'} (read-only)
          </span>
          {meta.lastRefreshedAt && (
            <span className="px-2.5 py-1 rounded-full bg-white text-[#475569] border border-[#CBD5E1]">
              Last Refreshed: {new Date(meta.lastRefreshedAt).toLocaleString()}
            </span>
          )}
          <span className="px-2.5 py-1 rounded-full bg-[#DCFCE7] text-[#166534] font-medium">
            Active Students Only
          </span>
        </div>

        <form onSubmit={handleSubmit} className="bg-white border border-[#CBD5E1] rounded p-4 flex flex-wrap gap-3 items-center">
          <div className="relative flex-1 min-w-[260px]">
            <Search className="w-4 h-4 text-[#64748B] absolute left-3 top-2.5" />
            <input
              data-testid="cadm04-student-search-input"
              type="text"
              value={search}
              onChange={(e) => setSearch(e.target.value)}
              placeholder="Search enrollment no, display name, or institutional email (min. 2 chars)..."
              className="w-full pl-9 pr-3 py-2 text-sm border border-[#CBD5E1] rounded focus:outline-none focus:ring-2 focus:ring-[#1F6FEB]"
            />
          </div>
          <select
            aria-label="Page size"
            data-testid="cadm04-page-size"
            value={limit}
            onChange={(e) => setLimit(Number(e.target.value))}
            className="px-3 py-2 text-sm border border-[#CBD5E1] rounded bg-white"
          >
            <option value={25}>25 rows</option>
            <option value={50}>50 rows</option>
            <option value={100}>100 max</option>
          </select>
          <button
            type="submit"
            data-testid="cadm04-student-search-btn"
            disabled={loading}
            className="px-4 py-2 bg-[#1F6FEB] text-white text-sm font-medium rounded disabled:opacity-50"
          >
            {loading ? 'Searching...' : 'Search'}
          </button>
        </form>

        {meta.scopeNotice && (
          <div className="bg-[#FEF3C7] border border-[#FDE68A] text-[#92400E] rounded p-3 text-sm">
            {meta.scopeNotice}
          </div>
        )}

        {error && (
          <div
            data-testid="cadm04-student-search-error"
            className="bg-[#FEF2F2] border border-[#FECACA] text-[#991B1B] rounded p-4 text-sm flex items-center gap-2"
          >
            <AlertCircle className="w-4 h-4 shrink-0" />
            <span>{error}</span>
          </div>
        )}

        <div className="bg-white border border-[#CBD5E1] rounded overflow-hidden">
          <table className="w-full text-left border-collapse text-sm" data-testid="cadm04-student-table">
            <thead>
              <tr className="bg-[#F8FAFC] border-b border-[#E2E8F0] text-xs font-semibold text-[#475569] uppercase">
                <th className="py-3 px-4">Enrollment No</th>
                <th className="py-3 px-4">Display Name</th>
                <th className="py-3 px-4">Status</th>
                <th className="py-3 px-4">Program / Batch</th>
                <th className="py-3 px-4">Institutional Email</th>
                <th className="py-3 px-4">Link Status</th>
                <th className="py-3 px-4 text-right">Action</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-[#E2E8F0]">
              {items.length === 0 ? (
                <tr>
                  <td colSpan={7} className="py-8 px-4 text-center text-[#64748B]">
                    {hasSearched
                      ? 'No active students matched your search in this scope.'
                      : 'Enter at least 2 characters above to search active students.'}
                  </td>
                </tr>
              ) : (
                items.map((row) => (
                  <tr key={row.id} className="hover:bg-[#F8FAFC]">
                    <td className="py-3 px-4 font-mono text-xs text-[#0F172A]">
                      {row.enrollmentNo || row.admissionNo || '—'}
                    </td>
                    <td className="py-3 px-4 font-medium text-[#0F172A]">
                      {row.displayName || `${row.firstName || ''} ${row.lastName || ''}`.trim() || '—'}
                    </td>
                    <td className="py-3 px-4">
                      <span className="px-2 py-0.5 rounded-full text-xs font-medium bg-[#DCFCE7] text-[#166534]">
                        {row.status || 'ACTIVE'}
                      </span>
                    </td>
                    <td className="py-3 px-4 text-[#475569]">
                      {[row.programName, row.batchName].filter(Boolean).join(' · ') || '—'}
                    </td>
                    <td className="py-3 px-4 text-[#475569]">{row.institutionalEmail || '—'}</td>
                    <td className="py-3 px-4 text-xs font-medium text-[#475569]">{row.linkStatus || 'UNLINKED'}</td>
                    <td className="py-3 px-4 text-right">
                      <Link
                        href={`/college/directory/students/${row.id}`}
                        className="text-[#1F6FEB] hover:underline font-medium text-xs"
                      >
                        View Detail
                      </Link>
                    </td>
                  </tr>
                ))
              )}
            </tbody>
          </table>
        </div>
      </div>
    </DirectoryShell>
  );
}

export default function StudentDirectoryPage() {
  return (
    <Suspense fallback={<div className="p-8 text-sm text-[#475569]">Loading student directory...</div>}>
      <StudentDirectoryContent />
    </Suspense>
  );
}
