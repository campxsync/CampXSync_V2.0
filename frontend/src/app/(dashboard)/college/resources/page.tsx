'use client';

import { useCallback, useEffect, useState } from 'react';
import Link from 'next/link';
import { useSearchParams } from 'next/navigation';
import { Search, AlertTriangle, CheckCircle2, ArrowRight, ShieldAlert, Ban } from 'lucide-react';
import { ResourcesShell } from './resources-shell';

type CampusItem = {
  id: string;
  collegeId: string;
  code: string;
  name: string;
  isPrimary?: boolean;
  status: string;
  operationalAvailability?: string;
  freshness?: string;
  readOnly?: boolean;
};

type OverviewData = {
  service?: string;
  mode?: string;
  collegeId?: string;
  role?: string;
  campusDependencyStatus?: string;
  campusDependencyMessage?: string;
  roomDependencyStatus?: string;
  roomDependencyMessage?: string;
  decommissionedViewHeld?: boolean;
  activeCampusCount?: number;
  campuses?: CampusItem[];
  message?: string;
};

export default function CampusResourcesPage() {
  const searchParams = useSearchParams();
  const tab = searchParams.get('tab') || 'campuses';

  const [overview, setOverview] = useState<OverviewData | null>(null);
  const [campuses, setCampuses] = useState<CampusItem[]>([]);
  const [roomError, setRoomError] = useState<string | null>(null);
  const [decommError, setDecommError] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [loading, setLoading] = useState(true);
  const [search, setSearch] = useState('');
  const [limit, setLimit] = useState('25');

  const loadOverviewAndCampuses = useCallback(async (q: string, pageLimit: string) => {
    setLoading(true);
    setError(null);
    try {
      const ovRes = await fetch('/api/college/resources?view=overview', { cache: 'no-store' });
      const ovBody = (await ovRes.json().catch(() => ({}))) as OverviewData;
      if (!ovRes.ok) {
        setError(ovBody.message || 'Unable to load Campus Resources.');
        setLoading(false);
        return;
      }
      setOverview(ovBody);

      const qs = new URLSearchParams({ view: 'campuses', limit: pageLimit, offset: '0' });
      if (q.trim()) qs.set('search', q.trim());
      const listRes = await fetch(`/api/college/resources?${qs.toString()}`, { cache: 'no-store' });
      const listBody = (await listRes.json().catch(() => ({}))) as { items?: CampusItem[]; message?: string };
      if (!listRes.ok) {
        setError(listBody.message || 'Unable to load active campuses.');
      } else {
        setCampuses(listBody.items || []);
      }
    } catch {
      setError('Campus Resources service is unavailable.');
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    void loadOverviewAndCampuses('', '25');
  }, [loadOverviewAndCampuses]);

  useEffect(() => {
    if (tab === 'rooms') {
      void (async () => {
        const res = await fetch('/api/college/resources?view=rooms&limit=25', { cache: 'no-store' });
        const body = (await res.json().catch(() => ({}))) as { message?: string };
        setRoomError(body.message || 'Dependency not available: no verified room-owning service contract exists.');
      })();
    } else if (tab === 'decommissioned') {
      void (async () => {
        const res = await fetch('/api/college/resources?view=decommissioned', { cache: 'no-store' });
        const body = (await res.json().catch(() => ({}))) as { message?: string };
        setDecommError(body.message || 'Separate decommissioned view is HELD: source schemas do not provide a decommissioned status.');
      })();
    }
  }, [tab]);

  const handleSearch = (e: React.FormEvent) => {
    e.preventDefault();
    void loadOverviewAndCampuses(search, limit);
  };

  return (
    <ResourcesShell
      title="Campus Resources & Operations"
      subtitle="College-scoped read-only window over active campuses and resource availability."
    >
      {loading && (
        <div className="bg-white border border-[#CBD5E1] rounded p-6 text-sm text-[#475569]">
          Loading campus resources...
        </div>
      )}

      {!loading && error && (
        <div
          data-testid="cadm05-overview-error"
          className="bg-[#FEF2F2] border border-[#FECACA] text-[#991B1B] rounded p-4 text-sm flex items-center gap-2"
        >
          <ShieldAlert className="w-4 h-4 shrink-0" />
          <span>{error}</span>
        </div>
      )}

      {!loading && !error && overview && (
        <div className="space-y-6">
          <div className="grid grid-cols-1 md:grid-cols-4 gap-4">
            <div className="bg-white border border-[#CBD5E1] rounded p-4">
              <p className="text-xs font-medium text-[#475569] uppercase">Active Campuses</p>
              <p data-testid="cadm05-active-campus-count" className="text-2xl font-semibold text-[#0F172A] mt-1">
                {overview.activeCampusCount ?? campuses.length}
              </p>
              <span className="inline-flex items-center gap-1 text-xs text-[#15803D] mt-2">
                <CheckCircle2 className="w-3.5 h-3.5" />
                IADM-01 Contract ({overview.campusDependencyStatus || 'AVAILABLE'})
              </span>
            </div>

            <div className="bg-white border border-[#CBD5E1] rounded p-4">
              <p className="text-xs font-medium text-[#475569] uppercase">Campus Scope</p>
              <p className="text-lg font-semibold text-[#0F172A] mt-1">College-Level</p>
              <p className="text-xs text-[#475569] mt-2">Verified identity scope; no department filter</p>
            </div>

            <div className="bg-white border border-[#CBD5E1] rounded p-4">
              <p className="text-xs font-medium text-[#475569] uppercase">Room Directory</p>
              <p className="text-lg font-semibold text-[#92400E] mt-1">Unavailable</p>
              <span className="inline-flex items-center gap-1 text-xs text-[#B45309] mt-2">
                <AlertTriangle className="w-3.5 h-3.5" />
                No room-owning contract (Step 0 D-3)
              </span>
            </div>

            <div className="bg-white border border-[#CBD5E1] rounded p-4">
              <p className="text-xs font-medium text-[#475569] uppercase">Decommissioned View</p>
              <p className="text-lg font-semibold text-[#475569] mt-1">HELD</p>
              <span className="inline-flex items-center gap-1 text-xs text-[#475569] mt-2">
                <Ban className="w-3.5 h-3.5" />
                No source decommissioned status
              </span>
            </div>
          </div>

          <div
            data-testid="cadm05-room-dependency-banner"
            className="bg-[#FFFBEB] border border-[#FCD34D] text-[#92400E] rounded p-4 text-sm flex items-start gap-2.5"
          >
            <AlertTriangle className="w-4 h-4 shrink-0 mt-0.5" />
            <div>
              <p className="font-medium">Room Directory Unavailable (Dependency Not Available)</p>
              <p className="text-xs mt-0.5">
                {roomError ||
                  overview.roomDependencyMessage ||
                  'No verified room-owning service contract exists. No direct database bypass or fabricated rooms are shown.'}
              </p>
            </div>
          </div>

          {tab === 'decommissioned' && (
            <div
              data-testid="cadm05-decommissioned-held-banner"
              className="bg-[#F1F5F9] border border-[#CBD5E1] text-[#334155] rounded p-4 text-sm flex items-start gap-2.5"
            >
              <Ban className="w-4 h-4 shrink-0 mt-0.5" />
              <div>
                <p className="font-medium">Decommissioned Resources View is HELD (US-020)</p>
                <p className="text-xs mt-0.5">
                  {decommError ||
                    'Source schemas (core.campuses and core.rooms) do not supply a DECOMMISSIONED status. Active resources are shown by default.'}
                </p>
              </div>
            </div>
          )}

          <div className="bg-white border border-[#CBD5E1] rounded">
            <div className="p-4 border-b border-[#E2E8F0] flex flex-wrap items-center justify-between gap-3">
              <form onSubmit={handleSearch} className="flex flex-wrap items-center gap-2">
                <div className="relative">
                  <Search className="w-4 h-4 text-[#64748B] absolute left-3 top-2.5" />
                  <input
                    type="text"
                    value={search}
                    onChange={(e) => setSearch(e.target.value)}
                    placeholder="Search active campuses by code or name..."
                    data-testid="cadm05-search-input"
                    className="pl-9 pr-3 py-2 text-sm border border-[#CBD5E1] rounded w-72 focus:outline-none focus:border-[#1F6FEB]"
                  />
                </div>
                <select
                  value={limit}
                  onChange={(e) => {
                    setLimit(e.target.value);
                    void loadOverviewAndCampuses(search, e.target.value);
                  }}
                  data-testid="cadm05-limit-select"
                  className="px-3 py-2 text-sm border border-[#CBD5E1] rounded bg-white"
                  aria-label="Page size"
                >
                  <option value="25">25 / page</option>
                  <option value="50">50 / page</option>
                  <option value="100">100 / page (max)</option>
                </select>
                <button
                  type="submit"
                  data-testid="cadm05-search-submit"
                  className="px-4 py-2 text-sm font-medium bg-[#1F6FEB] text-white rounded hover:bg-[#1D4ED8]"
                >
                  Search
                </button>
              </form>
              <span className="text-xs text-[#64748B]">
                No export, import, checklist, or write controls in V1
              </span>
            </div>

            <div className="overflow-x-auto">
              <table className="w-full text-left border-collapse text-sm" data-testid="cadm05-campuses-table">
                <thead>
                  <tr className="bg-[#F8FAFC] border-b border-[#E2E8F0] text-xs uppercase text-[#475569]">
                    <th className="py-3 px-4 font-semibold">Code</th>
                    <th className="py-3 px-4 font-semibold">Campus Name</th>
                    <th className="py-3 px-4 font-semibold">Primary</th>
                    <th className="py-3 px-4 font-semibold">Source Status</th>
                    <th className="py-3 px-4 font-semibold">Operational Availability</th>
                    <th className="py-3 px-4 font-semibold">Freshness</th>
                    <th className="py-3 px-4 font-semibold text-right">Detail</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-[#E2E8F0]">
                  {campuses.length === 0 ? (
                    <tr>
                      <td colSpan={7} className="py-6 px-4 text-center text-[#64748B]">
                        No active campuses found in your college scope.
                      </td>
                    </tr>
                  ) : (
                    campuses.map((c) => (
                      <tr key={c.id} className="hover:bg-[#F8FAFC]">
                        <td className="py-3 px-4 font-mono text-xs font-medium text-[#0F172A]">{c.code}</td>
                        <td className="py-3 px-4 font-medium text-[#0F172A]">{c.name}</td>
                        <td className="py-3 px-4">
                          {c.isPrimary ? (
                            <span className="px-2 py-0.5 rounded text-xs font-medium bg-[#EFF6FF] text-[#1F6FEB]">
                              Primary
                            </span>
                          ) : (
                            <span className="text-xs text-[#64748B]">Secondary</span>
                          )}
                        </td>
                        <td className="py-3 px-4">
                          <span className="px-2 py-0.5 rounded text-xs font-medium bg-[#DCFCE7] text-[#166534]">
                            {c.status}
                          </span>
                        </td>
                        <td className="py-3 px-4 text-xs text-[#64748B]">
                          {c.operationalAvailability || 'unknown'}
                        </td>
                        <td className="py-3 px-4 text-xs text-[#64748B] font-mono">
                          {c.freshness ? c.freshness.slice(0, 19).replace('T', ' ') : 'not supplied'}
                        </td>
                        <td className="py-3 px-4 text-right">
                          <Link
                            href={`/college/resources/campuses/${c.id}`}
                            data-testid={`cadm05-campus-detail-${c.code}`}
                            className="inline-flex items-center gap-1 text-xs font-medium text-[#1F6FEB] hover:underline"
                          >
                            View
                            <ArrowRight className="w-3.5 h-3.5" />
                          </Link>
                        </td>
                      </tr>
                    ))
                  )}
                </tbody>
              </table>
            </div>
          </div>
        </div>
      )}
    </ResourcesShell>
  );
}
