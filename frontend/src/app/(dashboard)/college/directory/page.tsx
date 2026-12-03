'use client';

import { useEffect, useState } from 'react';
import Link from 'next/link';
import { useRouter } from 'next/navigation';
import { Search, AlertTriangle, CheckCircle2, ArrowRight, ShieldAlert } from 'lucide-react';
import { DirectoryShell } from './directory-shell';

type OverviewData = {
  service?: string;
  collegeId?: string;
  roleCode?: string;
  allowlist?: string[];
  studentSourceStatus?: string;
  hrmSourceStatus?: string;
  bulkMaintenanceEnabled?: boolean;
  exportEnabled?: boolean;
  message?: string;
  errorCode?: string;
};

export default function DirectoryOverviewPage() {
  const router = useRouter();
  const [data, setData] = useState<OverviewData | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [loading, setLoading] = useState(true);
  const [quickQuery, setQuickQuery] = useState('');

  useEffect(() => {
    void (async () => {
      setLoading(true);
      try {
        const res = await fetch('/api/college/directory?view=overview', { cache: 'no-store' });
        const body = (await res.json().catch(() => ({}))) as OverviewData;
        if (!res.ok) {
          setError(body.message || 'Unable to load directory overview.');
        } else {
          setData(body);
        }
      } catch {
        setError('Directory service is unavailable.');
      } finally {
        setLoading(false);
      }
    })();
  }, []);

  const handleQuickSearch = (e: React.FormEvent) => {
    e.preventDefault();
    if (quickQuery.trim().length < 2) return;
    router.push(`/college/directory/students?search=${encodeURIComponent(quickQuery.trim())}`);
  };

  return (
    <DirectoryShell
      title="Administrative Directory Overview"
      subtitle="College-scoped T1/T2 read-only directory backed by authoritative source modules."
    >
      {loading && (
        <div className="bg-white border border-[#CBD5E1] rounded p-6 text-sm text-[#475569]">
          Loading directory overview...
        </div>
      )}

      {!loading && error && (
        <div
          data-testid="cadm04-overview-error"
          className="bg-[#FEF2F2] border border-[#FECACA] text-[#991B1B] rounded p-4 text-sm flex items-center gap-2"
        >
          <ShieldAlert className="w-4 h-4 shrink-0" />
          <span>{error}</span>
        </div>
      )}

      {!loading && data && (
        <div className="space-y-6">
          <div className="grid grid-cols-1 md:grid-cols-4 gap-4">
            <div className="bg-white border border-[#CBD5E1] rounded p-4">
              <p className="text-xs font-medium text-[#475569] uppercase">Student Source</p>
              <p className="text-lg font-semibold text-[#0F172A] mt-1">Student Module</p>
              <span className="inline-flex items-center gap-1 text-xs text-[#166534] mt-2">
                <CheckCircle2 className="w-3.5 h-3.5" /> Active Adapter
              </span>
            </div>
            <div className="bg-white border border-[#CBD5E1] rounded p-4">
              <p className="text-xs font-medium text-[#475569] uppercase">Faculty Source</p>
              <p className="text-lg font-semibold text-[#0F172A] mt-1">HRM-01</p>
              <span className="inline-flex items-center gap-1 text-xs text-[#92400E] mt-2">
                <AlertTriangle className="w-3.5 h-3.5" /> HELD (Not Running)
              </span>
            </div>
            <div className="bg-white border border-[#CBD5E1] rounded p-4">
              <p className="text-xs font-medium text-[#475569] uppercase">Caller Role</p>
              <p className="text-lg font-semibold text-[#0F172A] mt-1" data-testid="cadm04-role-code">
                {data.roleCode || '—'}
              </p>
              <p className="text-xs text-[#475569] mt-2">College-scoped T1/T2</p>
            </div>
            <div className="bg-white border border-[#CBD5E1] rounded p-4">
              <p className="text-xs font-medium text-[#475569] uppercase">V1 Controls</p>
              <p className="text-lg font-semibold text-[#0F172A] mt-1">Read-Only</p>
              <p className="text-xs text-[#475569] mt-2">No Export · No Bulk</p>
            </div>
          </div>

          <form onSubmit={handleQuickSearch} className="bg-white border border-[#CBD5E1] rounded p-5">
            <label htmlFor="quick-search" className="block text-sm font-semibold text-[#0F172A] mb-2">
              Quick Student Directory Lookup
            </label>
            <div className="flex gap-3">
              <div className="relative flex-1">
                <Search className="w-4 h-4 text-[#64748B] absolute left-3 top-2.5" />
                <input
                  id="quick-search"
                  data-testid="cadm04-quick-search-input"
                  type="text"
                  value={quickQuery}
                  onChange={(e) => setQuickQuery(e.target.value)}
                  placeholder="Search by enrollment number, name, or institutional email (min. 2 characters)..."
                  className="w-full pl-9 pr-3 py-2 text-sm border border-[#CBD5E1] rounded focus:outline-none focus:ring-2 focus:ring-[#1F6FEB]"
                />
              </div>
              <button
                type="submit"
                disabled={quickQuery.trim().length < 2}
                className="px-4 py-2 bg-[#1F6FEB] text-white text-sm font-medium rounded disabled:opacity-50"
              >
                Search Students
              </button>
            </div>
            <p className="text-xs text-[#475569] mt-2">
              Wildcard full-directory scans are disabled. Active students only.
            </p>
          </form>

          <div className="grid grid-cols-1 md:grid-cols-2 gap-4">
            <Link
              href="/college/directory/students"
              className="bg-white border border-[#CBD5E1] rounded p-5 hover:border-[#1F6FEB] transition-colors flex items-center justify-between"
            >
              <div>
                <h3 className="text-sm font-semibold text-[#0F172A]">Student Directory</h3>
                <p className="text-xs text-[#475569] mt-1">
                  Search active students in your college (T1 basic &amp; T2 institutional contact).
                </p>
              </div>
              <ArrowRight className="w-4 h-4 text-[#1F6FEB]" />
            </Link>
            <Link
              href="/college/directory/faculty"
              className="bg-white border border-[#CBD5E1] rounded p-5 hover:border-[#1F6FEB] transition-colors flex items-center justify-between"
            >
              <div>
                <h3 className="text-sm font-semibold text-[#0F172A]">Faculty Directory (HELD)</h3>
                <p className="text-xs text-[#475569] mt-1">
                  Fail-closed until HRM-01 Employee Information service is running.
                </p>
              </div>
              <ArrowRight className="w-4 h-4 text-[#1F6FEB]" />
            </Link>
          </div>
        </div>
      )}
    </DirectoryShell>
  );
}
