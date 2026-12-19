'use client';

import React, { useCallback, useEffect, useState } from 'react';

interface SelfSummaryItem {
  id: string;
  periodKey: string;
  asOfDate: string | null;
  attendancePct: number | null;
  leaveEntitledDays: number | null;
  leaveUtilizedDays: number | null;
  leaveRemainingDays: number | null;
  appraisalCycleStatus: string | null;
  appraisalLastRatingBand: string | null;
  tenureYears: number | null;
}

export default function MyAnalyticsPage() {
  const [items, setItems] = useState<SelfSummaryItem[]>([]);
  const [periodFilter, setPeriodFilter] = useState<string>('ALL');
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

  const loadSummary = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      const res = await fetch('/api/my/analytics/summary', { cache: 'no-store' });
      const json = await res.json();
      if (!res.ok) {
        setError(json.detail || `Unable to load personal summary (${res.status}).`);
        setItems([]);
      } else {
        setItems(Array.isArray(json.items) ? json.items : []);
      }
    } catch {
      setError('Unable to reach HRM-08 analytics gateway.');
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    loadSummary();
  }, [loadSummary]);

  const periods = Array.from(new Set(items.map((i) => i.periodKey)));
  const visibleItems = periodFilter === 'ALL' ? items : items.filter((i) => i.periodKey === periodFilter);
  const latest = visibleItems[0] || null;
  const attendancePct = latest?.attendancePct != null ? Math.min(100, Math.max(0, Number(latest.attendancePct))) : null;

  return (
    <div className="min-h-screen bg-slate-50 p-6" data-testid="hrm08-my-analytics-page">
      <div className="mx-auto max-w-7xl space-y-6">
        {/* Hero Card matching CampXSync Stitch Shell */}
        <div className="rounded-xl border border-slate-200 bg-white p-6 shadow-sm">
          <div className="flex flex-col gap-4 md:flex-row md:items-start md:justify-between">
            <div>
              <p className="text-xs font-semibold uppercase tracking-wider text-indigo-600">
                HRM-08 · Personal Workforce Summary (US-032)
              </p>
              <h1 className="mt-1 text-2xl font-bold text-slate-900">My Analytics (/my/analytics)</h1>
              <p className="mt-1 text-sm text-slate-600">
                Strictly self-scoped attendance compliance, accruing leave balance, appraisal cycle status, and training readiness from{' '}
                <code className="rounded bg-slate-100 px-1.5 py-0.5 text-xs text-slate-700">hrm.analytics_self_summaries</code>.
              </p>
            </div>
            <div className="flex flex-wrap items-center gap-2">
              <span
                className="inline-flex items-center gap-1.5 rounded-full bg-emerald-50 px-3 py-1 text-xs font-semibold text-emerald-700 ring-1 ring-emerald-200"
                data-testid="hrm08-self-scope-badge"
              >
                <span className="h-1.5 w-1.5 rounded-full bg-emerald-600" />
                Self-Scoped Only (FORCE RLS)
              </span>
              <span
                className="inline-flex items-center rounded-full bg-slate-100 px-3 py-1 text-xs font-medium text-slate-700 ring-1 ring-slate-200"
                data-testid="hrm08-self-freshness"
              >
                As Of: {latest?.asOfDate || 'Awaiting Sync'}
              </span>
              <button
                type="button"
                onClick={loadSummary}
                disabled={loading}
                data-testid="hrm08-self-refresh-btn"
                className="rounded-lg border border-slate-200 bg-white px-3 py-1.5 text-xs font-semibold text-slate-700 hover:bg-slate-50 disabled:opacity-50"
              >
                {loading ? 'Refreshing...' : 'Refresh'}
              </button>
            </div>
          </div>
        </div>

        {error && (
          <div
            className="rounded-xl border border-amber-200 bg-amber-50 px-4 py-3 text-sm text-amber-900"
            data-testid="hrm08-my-analytics-error"
          >
            {error}
          </div>
        )}

        {/* 4-Column Personal KPI Strip */}
        <section className="grid grid-cols-1 gap-4 sm:grid-cols-2 lg:grid-cols-4" data-testid="hrm08-self-kpi-grid">
          <div className="rounded-xl border border-slate-200 bg-white p-5 shadow-sm">
            <div className="flex items-center justify-between">
              <span className="text-xs font-semibold uppercase tracking-wide text-slate-500">Attendance Rate</span>
              <span className="rounded bg-indigo-50 px-2 py-0.5 text-[11px] font-semibold text-indigo-700">HRM-03</span>
            </div>
            <p className="mt-2 tabular-nums text-2xl font-bold text-slate-900" data-testid="hrm08-self-attendance">
              {loading ? '—' : attendancePct != null ? `${attendancePct.toFixed(1)}%` : 'No data'}
            </p>
            <div className="mt-3 h-1.5 w-full overflow-hidden rounded-full bg-slate-100">
              <div
                className="h-full rounded-full bg-indigo-600 transition-all"
                style={{ width: `${attendancePct ?? 0}%` }}
              />
            </div>
            <p className="mt-2 text-xs text-slate-500">Period: {latest?.periodKey || 'Current AY'}</p>
          </div>

          <div className="rounded-xl border border-slate-200 bg-white p-5 shadow-sm">
            <div className="flex items-center justify-between">
              <span className="text-xs font-semibold uppercase tracking-wide text-slate-500">Leave Balance</span>
              <span className="rounded bg-indigo-50 px-2 py-0.5 text-[11px] font-semibold text-indigo-700">HRM-02</span>
            </div>
            <p className="mt-2 tabular-nums text-2xl font-bold text-slate-900" data-testid="hrm08-self-leave">
              {loading
                ? '—'
                : latest?.leaveUtilizedDays != null
                  ? `${latest.leaveUtilizedDays} / ${latest.leaveEntitledDays ?? '—'} d`
                  : 'No data'}
            </p>
            <p className="mt-3 text-xs font-medium text-emerald-700">
              Remaining: {latest?.leaveRemainingDays != null ? `${latest.leaveRemainingDays} days` : '—'}
            </p>
            <p className="mt-0.5 text-xs text-slate-500">Excludes non-accruing leave types</p>
          </div>

          <div className="rounded-xl border border-slate-200 bg-white p-5 shadow-sm">
            <div className="flex items-center justify-between">
              <span className="text-xs font-semibold uppercase tracking-wide text-slate-500">Appraisal Cycle</span>
              <span className="rounded bg-indigo-50 px-2 py-0.5 text-[11px] font-semibold text-indigo-700">HRM-04</span>
            </div>
            <p className="mt-2 text-2xl font-bold text-slate-900" data-testid="hrm08-self-appraisal">
              {loading ? '—' : latest?.appraisalCycleStatus || 'Pending'}
            </p>
            <p className="mt-3 text-xs text-slate-600">
              Rating Band:{' '}
              <span className="font-semibold text-slate-900">{latest?.appraisalLastRatingBand || 'Awaiting Calibration'}</span>
            </p>
            <p className="mt-0.5 text-xs text-slate-500">Zero comment text stored in HRM-08</p>
          </div>

          <div className="rounded-xl border border-slate-200 bg-white p-5 shadow-sm">
            <div className="flex items-center justify-between">
              <span className="text-xs font-semibold uppercase tracking-wide text-slate-500">Training Readiness</span>
              <span className="rounded bg-slate-100 px-2 py-0.5 text-[11px] font-semibold text-slate-700">HRM-09</span>
            </div>
            <div className="mt-3">
              <span
                className="inline-flex items-center rounded-full bg-slate-100 px-3 py-1 text-xs font-semibold text-slate-700 ring-1 ring-slate-300"
                data-testid="hrm08-self-training"
              >
                HRM-09: UNAVAILABLE
              </span>
            </div>
            <p className="mt-3 text-xs text-slate-500">
              Graceful degraded status — Training &amp; Development service pending deployment.
            </p>
          </div>
        </section>

        {/* Historical Personal Periods Table */}
        <section className="rounded-xl border border-slate-200 bg-white p-6 shadow-sm">
          <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
            <div>
              <h2 className="text-base font-semibold text-slate-900">Historical Personal Periods</h2>
              <p className="text-xs text-slate-500">Personal trendline isolated to your verified employee record.</p>
            </div>
            <div className="flex items-center gap-2">
              <label htmlFor="self-period-filter" className="text-xs font-medium text-slate-600">
                Period:
              </label>
              <select
                id="self-period-filter"
                value={periodFilter}
                onChange={(e) => setPeriodFilter(e.target.value)}
                data-testid="hrm08-self-period-filter"
                className="rounded-lg border border-slate-200 bg-white px-3 py-1.5 text-xs font-medium text-slate-700"
              >
                <option value="ALL">All Periods ({items.length})</option>
                {periods.map((p) => (
                  <option key={p} value={p}>
                    {p}
                  </option>
                ))}
              </select>
            </div>
          </div>

          <div className="mt-4 overflow-x-auto">
            <table className="min-w-full divide-y divide-slate-200 text-sm" data-testid="hrm08-self-history-table">
              <thead className="bg-slate-50">
                <tr className="text-left text-xs font-semibold uppercase tracking-wider text-slate-500">
                  <th className="px-3 py-2.5">Period</th>
                  <th className="px-3 py-2.5">As Of</th>
                  <th className="px-3 py-2.5">Attendance %</th>
                  <th className="px-3 py-2.5">Leave Used</th>
                  <th className="px-3 py-2.5">Leave Remaining</th>
                  <th className="px-3 py-2.5">Appraisal</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-100">
                {visibleItems.length === 0 ? (
                  <tr>
                    <td colSpan={6} className="px-3 py-6 text-center text-sm text-slate-500">
                      {loading ? 'Loading personal workforce summary...' : 'No personal summary periods synced yet.'}
                    </td>
                  </tr>
                ) : (
                  visibleItems.map((row) => {
                    const pct = row.attendancePct != null ? Math.min(100, Math.max(0, Number(row.attendancePct))) : 0;
                    return (
                      <tr key={row.id} className="hover:bg-slate-50/70">
                        <td className="px-3 py-3 font-semibold text-slate-900">{row.periodKey}</td>
                        <td className="px-3 py-3 tabular-nums text-slate-600">{row.asOfDate || '—'}</td>
                        <td className="px-3 py-3">
                          <div className="flex items-center gap-2">
                            <span className="w-12 tabular-nums font-medium text-slate-900">
                              {row.attendancePct != null ? `${row.attendancePct}%` : '—'}
                            </span>
                            <div className="h-1.5 w-24 overflow-hidden rounded-full bg-slate-100">
                              <div className="h-full rounded-full bg-indigo-600" style={{ width: `${pct}%` }} />
                            </div>
                          </div>
                        </td>
                        <td className="px-3 py-3 tabular-nums text-slate-700">{row.leaveUtilizedDays ?? '—'}</td>
                        <td className="px-3 py-3 tabular-nums text-slate-700">{row.leaveRemainingDays ?? '—'}</td>
                        <td className="px-3 py-3">
                          <span className="inline-flex rounded-full bg-indigo-50 px-2.5 py-0.5 text-xs font-semibold text-indigo-700">
                            {row.appraisalCycleStatus || 'PENDING'}
                          </span>
                        </td>
                      </tr>
                    );
                  })
                )}
              </tbody>
            </table>
          </div>
        </section>
      </div>
    </div>
  );
}
