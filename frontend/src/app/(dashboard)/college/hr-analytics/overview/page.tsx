'use client';

import React, { useCallback, useEffect, useState } from 'react';
import Link from 'next/link';

interface KpiRow {
  id?: string;
  kpiCode: string;
  scopeLevel: string;
  periodKey: string;
  sensitivityTier: string;
  cohortSize: number | null;
  metricValue: number | null;
  suppressionStatus: string;
  formulaVersionChanged?: boolean;
}

interface DashboardPayload {
  dashboard?: string;
  role?: string;
  maxTier?: string;
  lastRefreshedAt?: string | null;
  isStale?: boolean;
  formulaVersionChanged?: boolean;
  sourceStatus?: Record<string, string>;
  kpis?: KpiRow[];
}

interface BreakdownCell {
  dimensionValue: string;
  cohortSize: number | null;
  metricValue: number | null;
  suppressionStatus: string;
}

export default function HrAnalyticsOverviewPage() {
  const [activeTab, setActiveTab] = useState<'executive' | 'breakdowns' | 'sensitive'>('executive');
  const [data, setData] = useState<DashboardPayload | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

  // Breakdown state
  const [metric, setMetric] = useState('HEADCOUNT_ACTIVE');
  const [groupBy, setGroupBy] = useState('departmentId');
  const [breakdownCells, setBreakdownCells] = useState<BreakdownCell[]>([]);
  const [breakdownParentStatus, setBreakdownParentStatus] = useState<string>('VISIBLE');
  const [breakdownError, setBreakdownError] = useState<string | null>(null);
  const [breakdownLoading, setBreakdownLoading] = useState(false);

  // Sensitive A3 state
  const [sensitiveView, setSensitiveView] = useState('compensation-bands');
  const [sensitiveCells, setSensitiveCells] = useState<BreakdownCell[]>([]);
  const [sensitiveParentStatus, setSensitiveParentStatus] = useState<string>('VISIBLE');
  const [sensitiveError, setSensitiveError] = useState<string | null>(null);
  const [sensitiveLoading, setSensitiveLoading] = useState(false);

  const loadExecutive = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      const res = await fetch('/api/college/hr-analytics/dashboards/executive', { cache: 'no-store' });
      const json = await res.json();
      if (!res.ok) {
        setError(`${json.code || res.status}: ${json.detail || 'Executive dashboard requires authorized role.'}`);
        setData(null);
      } else {
        setData(json);
      }
    } catch {
      setError('Unable to connect to HRM-08 analytics gateway.');
    } finally {
      setLoading(false);
    }
  }, []);

  const loadBreakdown = useCallback(async (m: string, g: string) => {
    setBreakdownLoading(true);
    setBreakdownError(null);
    try {
      const qs = new URLSearchParams({ metric: m, groupBy: g }).toString();
      const res = await fetch(`/api/college/hr-analytics/breakdowns?${qs}`, { cache: 'no-store' });
      const json = await res.json();
      if (!res.ok) {
        setBreakdownCells([]);
        setBreakdownError(`${json.code || res.status}: ${json.detail || 'Breakdown denied.'}`);
      } else {
        setBreakdownCells(Array.isArray(json.cells) ? json.cells : []);
        setBreakdownParentStatus(String(json.parentTotalStatus || 'VISIBLE'));
      }
    } catch {
      setBreakdownError('Failed to fetch metric breakdown from gateway.');
    } finally {
      setBreakdownLoading(false);
    }
  }, []);

  const loadSensitive = useCallback(async (view: string) => {
    setSensitiveView(view);
    setSensitiveLoading(true);
    setSensitiveError(null);
    try {
      const res = await fetch(`/api/college/hr-analytics/dashboards/sensitive/${view}`, { cache: 'no-store' });
      const json = await res.json();
      if (!res.ok) {
        setSensitiveCells([]);
        setSensitiveError(`${json.code || res.status}: ${json.detail || 'Access denied to Tier A3 view.'}`);
      } else {
        setSensitiveCells(Array.isArray(json.cells) ? json.cells : []);
        setSensitiveParentStatus(String(json.parentTotalStatus || 'VISIBLE'));
      }
    } catch {
      setSensitiveError('Failed to load restricted Tier A3 view.');
    } finally {
      setSensitiveLoading(false);
    }
  }, []);

  useEffect(() => {
    loadExecutive();
  }, [loadExecutive]);

  const kpis = data?.kpis || [];
  const sourceEntries = Object.entries(data?.sourceStatus || { 'HRM-09': 'UNAVAILABLE' });
  const maxBreakdownVal = breakdownCells.reduce((acc, c) => Math.max(acc, Number(c.metricValue || 0)), 1);

  return (
    <div className="min-h-screen bg-slate-50 p-6" data-testid="hrm08-overview-page">
      <div className="mx-auto max-w-7xl space-y-6">
        {/* Hero Card matching Stitch & CampXSync Shell */}
        <div className="rounded-xl border border-slate-200 bg-white p-6 shadow-sm">
          <div className="flex flex-col gap-4 md:flex-row md:items-start md:justify-between">
            <div>
              <p className="text-xs font-semibold uppercase tracking-wider text-indigo-600">
                HRM-08 · Workforce Analytics Overview (US-033)
              </p>
              <h1 className="mt-1 text-2xl font-bold text-slate-900">HR Analytics Overview (/college/hr-analytics/overview)</h1>
              <p className="mt-1 text-sm text-slate-600">
                Role-scoped A1–A3 workforce KPIs with k-anonymity suppression (k &ge; 5), freshness indicators, and graceful degraded-source status.
              </p>
            </div>
            <nav className="flex flex-wrap gap-2">
              <Link
                href="/college/hr-analytics/overview"
                className="rounded-lg bg-indigo-600 px-3.5 py-2 text-xs font-semibold text-white"
              >
                Overview
              </Link>
              <Link
                href="/college/hr-analytics/reports"
                className="rounded-lg border border-slate-200 bg-white px-3.5 py-2 text-xs font-semibold text-slate-700 hover:bg-slate-50"
              >
                Statutory &amp; Exports
              </Link>
              <Link
                href="/college/hr-analytics/admin"
                className="rounded-lg border border-slate-200 bg-white px-3.5 py-2 text-xs font-semibold text-slate-700 hover:bg-slate-50"
              >
                Governance &amp; Admin
              </Link>
            </nav>
          </div>

          {/* Freshness, Formula Change & Source Status Strip */}
          <div className="mt-4 flex flex-wrap items-center gap-2 border-t border-slate-100 pt-4">
            <span
              className={`inline-flex items-center gap-1.5 rounded-full px-3 py-1 text-xs font-semibold ring-1 ${
                data?.isStale
                  ? 'bg-amber-50 text-amber-800 ring-amber-200'
                  : 'bg-emerald-50 text-emerald-700 ring-emerald-200'
              }`}
              data-testid="hrm08-freshness-banner"
            >
              <span className={`h-1.5 w-1.5 rounded-full ${data?.isStale ? 'bg-amber-500' : 'bg-emerald-600'}`} />
              {data?.isStale ? 'Stale Snapshot Warning' : 'Fresh Snapshot'} · Last Refreshed:{' '}
              {data?.lastRefreshedAt || 'Awaiting Sync'}
            </span>

            {data?.formulaVersionChanged && (
              <span
                className="inline-flex items-center rounded-full bg-sky-50 px-3 py-1 text-xs font-semibold text-sky-800 ring-1 ring-sky-200"
                data-testid="hrm08-formula-changed-callout"
              >
                Formula Version Changed — Historical trendlines flagged
              </span>
            )}

            {sourceEntries.map(([src, st]) => (
              <span
                key={src}
                className={`inline-flex items-center rounded-full px-2.5 py-0.5 text-xs font-semibold ring-1 ${
                  st === 'UNAVAILABLE'
                    ? 'bg-slate-100 text-slate-700 ring-slate-300'
                    : 'bg-emerald-50 text-emerald-700 ring-emerald-200'
                }`}
                data-testid={`hrm08-source-${src.toLowerCase()}`}
              >
                {src}: {st === 'UNAVAILABLE' ? 'UNAVAILABLE' : st}
              </span>
            ))}
          </div>
        </div>

        {error && (
          <div
            className="rounded-xl border border-amber-200 bg-amber-50 px-4 py-3 text-sm text-amber-900"
            data-testid="hrm08-overview-error"
          >
            {error}
          </div>
        )}

        {/* Pill Tabs matching Stitch & HRM-07 */}
        <div className="flex flex-wrap gap-2">
          <button
            type="button"
            onClick={() => setActiveTab('executive')}
            data-testid="hrm08-overview-tab-executive"
            className={`rounded-lg px-4 py-2 text-xs font-semibold transition-colors ${
              activeTab === 'executive'
                ? 'bg-indigo-600 text-white shadow-sm'
                : 'border border-slate-200 bg-white text-slate-700 hover:bg-slate-50'
            }`}
          >
            Executive KPIs ({kpis.length})
          </button>
          <button
            type="button"
            onClick={() => {
              setActiveTab('breakdowns');
              loadBreakdown(metric, groupBy);
            }}
            data-testid="hrm08-overview-tab-breakdowns"
            className={`rounded-lg px-4 py-2 text-xs font-semibold transition-colors ${
              activeTab === 'breakdowns'
                ? 'bg-indigo-600 text-white shadow-sm'
                : 'border border-slate-200 bg-white text-slate-700 hover:bg-slate-50'
            }`}
          >
            Dept / College Breakdowns
          </button>
          <button
            type="button"
            onClick={() => {
              setActiveTab('sensitive');
              loadSensitive(sensitiveView);
            }}
            data-testid="hrm08-overview-tab-sensitive"
            className={`rounded-lg px-4 py-2 text-xs font-semibold transition-colors ${
              activeTab === 'sensitive'
                ? 'bg-indigo-600 text-white shadow-sm'
                : 'border border-slate-200 bg-white text-slate-700 hover:bg-slate-50'
            }`}
          >
            Restricted A3 Sensitive
          </button>
        </div>

        {/* Tab 1: Executive KPIs */}
        {activeTab === 'executive' && (
          <section className="grid grid-cols-1 gap-4 sm:grid-cols-2 lg:grid-cols-4" data-testid="hrm08-kpi-cards">
            {loading ? (
              <div className="col-span-full rounded-xl border border-slate-200 bg-white p-6 text-sm text-slate-500">
                Loading backend-computed KPI rollups...
              </div>
            ) : kpis.length === 0 ? (
              <div className="col-span-full rounded-xl border border-slate-200 bg-white p-6 text-sm text-slate-500">
                No KPI rollups available for your current scope. Trigger a manual refresh in Governance &amp; Admin.
              </div>
            ) : (
              kpis.map((kpi, idx) => {
                const suppressed = kpi.suppressionStatus !== 'VISIBLE';
                return (
                  <div
                    key={kpi.id || `${kpi.kpiCode}-${idx}`}
                    className="rounded-xl border border-slate-200 bg-white p-5 shadow-sm transition hover:border-slate-300"
                  >
                    <div className="flex items-center justify-between gap-2">
                      <span className="text-xs font-semibold uppercase tracking-wide text-slate-500">{kpi.kpiCode}</span>
                      <span className="rounded bg-indigo-50 px-2 py-0.5 text-[11px] font-semibold text-indigo-700">
                        {kpi.sensitivityTier}
                      </span>
                    </div>
                    <div className="mt-3">
                      {suppressed ? (
                        <span
                          className="inline-flex rounded-full bg-rose-50 px-2.5 py-1 text-xs font-semibold text-rose-700 ring-1 ring-rose-200"
                          data-testid="hrm08-suppressed-badge"
                        >
                          Suppressed (k &lt; 5)
                        </span>
                      ) : (
                        <p className="tabular-nums text-2xl font-bold text-slate-900">{kpi.metricValue ?? '—'}</p>
                      )}
                    </div>
                    <p className="mt-2 text-xs text-slate-500">
                      Scope: {kpi.scopeLevel} · Period: {kpi.periodKey}
                    </p>
                  </div>
                );
              })
            )}
          </section>
        )}

        {/* Tab 2: Dept / College Breakdowns */}
        {activeTab === 'breakdowns' && (
          <section className="rounded-xl border border-slate-200 bg-white p-6 shadow-sm" data-testid="hrm08-breakdowns-panel">
            <div className="flex flex-col gap-3 md:flex-row md:items-end md:justify-between">
              <div>
                <h2 className="text-base font-semibold text-slate-900">Department &amp; College Breakdowns</h2>
                <p className="text-xs text-slate-500">
                  Enforces k &ge; 5 anonymity, complementary suppression, PARENT_TOTAL_FALLBACK, and cross-query differencing guard.
                </p>
              </div>
              <div className="flex flex-wrap items-center gap-2">
                <select
                  value={metric}
                  onChange={(e) => {
                    setMetric(e.target.value);
                    loadBreakdown(e.target.value, groupBy);
                  }}
                  data-testid="hrm08-breakdown-metric-select"
                  className="rounded-lg border border-slate-200 bg-white px-3 py-1.5 text-xs font-medium text-slate-700"
                >
                  <option value="HEADCOUNT_ACTIVE">HEADCOUNT_ACTIVE</option>
                  <option value="ATTRITION_RATE_ANNUAL">ATTRITION_RATE_ANNUAL</option>
                  <option value="ATTENDANCE_COMPLIANCE_PCT">ATTENDANCE_COMPLIANCE_PCT</option>
                  <option value="GENDER_DIVERSITY_PCT">GENDER_DIVERSITY_PCT</option>
                </select>
                <select
                  value={groupBy}
                  onChange={(e) => {
                    setGroupBy(e.target.value);
                    loadBreakdown(metric, e.target.value);
                  }}
                  data-testid="hrm08-breakdown-groupby-select"
                  className="rounded-lg border border-slate-200 bg-white px-3 py-1.5 text-xs font-medium text-slate-700"
                >
                  <option value="departmentId">Group by Department</option>
                  <option value="collegeId">Group by College</option>
                  <option value="cadre">Group by Cadre</option>
                  <option value="gender">Group by Gender</option>
                </select>
                <span className="rounded-full bg-slate-100 px-2.5 py-1 text-xs font-semibold text-slate-700">
                  Parent Total: {breakdownParentStatus}
                </span>
              </div>
            </div>

            {breakdownError && (
              <div className="mt-4 rounded-lg border border-rose-200 bg-rose-50 p-3 text-xs text-rose-700" data-testid="hrm08-breakdown-error">
                {breakdownError}
              </div>
            )}

            <div className="mt-4 overflow-x-auto">
              <table className="min-w-full divide-y divide-slate-200 text-sm">
                <thead className="bg-slate-50">
                  <tr className="text-left text-xs font-semibold uppercase tracking-wider text-slate-500">
                    <th className="px-3 py-2.5">Dimension Bucket</th>
                    <th className="px-3 py-2.5">Cohort Size</th>
                    <th className="px-3 py-2.5">Metric Value</th>
                    <th className="px-3 py-2.5">Distribution</th>
                    <th className="px-3 py-2.5">Privacy Status</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-100">
                  {breakdownLoading ? (
                    <tr>
                      <td colSpan={5} className="px-3 py-6 text-center text-slate-500">
                        Evaluating k-anonymized breakdown...
                      </td>
                    </tr>
                  ) : breakdownCells.length === 0 ? (
                    <tr>
                      <td colSpan={5} className="px-3 py-6 text-center text-slate-500">
                        No breakdown rows available for {metric} grouped by {groupBy}.
                      </td>
                    </tr>
                  ) : (
                    breakdownCells.map((cell, i) => {
                      const suppressed = cell.suppressionStatus !== 'VISIBLE';
                      const pct = suppressed ? 0 : Math.min(100, Math.round((Number(cell.metricValue || 0) / maxBreakdownVal) * 100));
                      return (
                        <tr key={`${cell.dimensionValue}-${i}`} className="hover:bg-slate-50/70">
                          <td className="px-3 py-3 font-medium text-slate-900">{cell.dimensionValue}</td>
                          <td className="px-3 py-3 tabular-nums text-slate-700">{suppressed ? 'SUPPRESSED' : cell.cohortSize ?? '—'}</td>
                          <td className="px-3 py-3 tabular-nums font-semibold text-slate-900">
                            {suppressed ? 'SUPPRESSED' : cell.metricValue ?? '—'}
                          </td>
                          <td className="px-3 py-3">
                            <div className="h-1.5 w-32 overflow-hidden rounded-full bg-slate-100">
                              <div className="h-full rounded-full bg-indigo-600" style={{ width: `${pct}%` }} />
                            </div>
                          </td>
                          <td className="px-3 py-3">
                            <span
                              className={`inline-flex rounded-full px-2.5 py-0.5 text-xs font-semibold ring-1 ${
                                suppressed
                                  ? 'bg-rose-50 text-rose-700 ring-rose-200'
                                  : 'bg-emerald-50 text-emerald-700 ring-emerald-200'
                              }`}
                            >
                              {suppressed ? `Suppressed (${cell.suppressionStatus})` : 'VISIBLE'}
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
        )}

        {/* Tab 3: Restricted A3 Sensitive Panel */}
        {activeTab === 'sensitive' && (
          <section className="rounded-xl border border-slate-200 bg-white p-6 shadow-sm" data-testid="hrm08-sensitive-a3-panel">
            <div className="flex flex-col gap-3 md:flex-row md:items-center md:justify-between">
              <div>
                <h2 className="text-base font-semibold text-slate-900">Restricted Tier A3 Sensitive Distributions</h2>
                <p className="text-xs text-slate-500">
                  Strictly gated to HR Manager (R17), HR Officer (R18), and Principal (R05). Enforces k &ge; 5, l-diversity (&ge; 2 reasons, &lt; 90% max share), and complementary suppression.
                </p>
              </div>
              <div className="flex flex-wrap gap-2">
                {['compensation-bands', 'institution-appraisal-distributions', 'attrition-reasons', 'department-attrition'].map((v) => (
                  <button
                    key={v}
                    type="button"
                    onClick={() => loadSensitive(v)}
                    data-testid={`hrm08-sensitive-btn-${v}`}
                    className={`rounded-lg px-3 py-1.5 text-xs font-semibold ${
                      sensitiveView === v
                        ? 'bg-slate-900 text-white'
                        : 'border border-slate-200 bg-white text-slate-700 hover:bg-slate-50'
                    }`}
                  >
                    {v}
                  </button>
                ))}
              </div>
            </div>

            {sensitiveError && (
              <div className="mt-4 rounded-lg border border-rose-200 bg-rose-50 p-3 text-xs text-rose-700" data-testid="hrm08-sensitive-error">
                {sensitiveError}
              </div>
            )}

            <div className="mt-4 overflow-x-auto">
              <table className="min-w-full divide-y divide-slate-200 text-sm">
                <thead className="bg-slate-50">
                  <tr className="text-left text-xs font-semibold uppercase tracking-wider text-slate-500">
                    <th className="px-3 py-2.5">Bucket</th>
                    <th className="px-3 py-2.5">Cohort</th>
                    <th className="px-3 py-2.5">Value</th>
                    <th className="px-3 py-2.5">Suppression ({sensitiveParentStatus})</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-100">
                  {sensitiveLoading ? (
                    <tr>
                      <td colSpan={4} className="px-3 py-6 text-center text-slate-500">
                        Loading Tier A3 distribution...
                      </td>
                    </tr>
                  ) : sensitiveCells.length === 0 ? (
                    <tr>
                      <td colSpan={4} className="px-3 py-6 text-center text-slate-500">
                        No Tier A3 distribution buckets available for {sensitiveView}.
                      </td>
                    </tr>
                  ) : (
                    sensitiveCells.map((c, i) => {
                      const suppressed = c.suppressionStatus !== 'VISIBLE';
                      return (
                        <tr key={`${c.dimensionValue}-${i}`}>
                          <td className="px-3 py-3 font-medium text-slate-900">{c.dimensionValue}</td>
                          <td className="px-3 py-3 tabular-nums text-slate-700">{suppressed ? 'SUPPRESSED' : c.cohortSize ?? '—'}</td>
                          <td className="px-3 py-3 tabular-nums text-slate-700">{suppressed ? 'SUPPRESSED' : c.metricValue ?? '—'}</td>
                          <td className="px-3 py-3">
                            <span
                              className={`inline-flex rounded-full px-2.5 py-0.5 text-xs font-semibold ring-1 ${
                                suppressed
                                  ? 'bg-rose-50 text-rose-700 ring-rose-200'
                                  : 'bg-emerald-50 text-emerald-700 ring-emerald-200'
                              }`}
                            >
                              {c.suppressionStatus}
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
        )}
      </div>
    </div>
  );
}
