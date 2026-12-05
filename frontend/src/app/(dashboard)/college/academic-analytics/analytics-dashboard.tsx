'use client';

import React, { useState, useTransition } from 'react';
import { AlertCircle, BarChart3, CalendarRange, Users } from 'lucide-react';

export type AnalyticsDashboardPayload = Record<string, unknown>;

function asNumber(value: unknown, fallback = 0): number {
  if (typeof value === 'number' && Number.isFinite(value)) return value;
  if (typeof value === 'string' && value.trim() !== '' && !Number.isNaN(Number(value))) {
    return Number(value);
  }
  return fallback;
}

function asString(value: unknown, fallback = '—'): string {
  if (value == null) return fallback;
  return String(value);
}

export function AnalyticsDashboard({
  initialDashboard,
  serviceUnavailable,
  serviceErrorMessage,
  initialPeriod,
}: {
  initialDashboard: AnalyticsDashboardPayload | null;
  serviceUnavailable?: boolean;
  serviceErrorMessage?: string;
  initialPeriod?: string;
}) {
  const [dashboard, setDashboard] = useState(initialDashboard);
  const [period, setPeriod] = useState(initialPeriod || '2026-27');
  const [from, setFrom] = useState('');
  const [to, setTo] = useState('');
  const [error, setError] = useState<string | null>(null);
  const [denied, setDenied] = useState(false);
  const [exportDenied, setExportDenied] = useState(false);
  const [pending, startTransition] = useTransition();

  const kpis = (dashboard?.kpis as Record<string, unknown>) || dashboard || {};
  const studentCount = asNumber(kpis.studentCount ?? dashboard?.studentCount);
  const facultyCount = asNumber(kpis.facultyCount ?? dashboard?.facultyCount);
  const sessionCount = asNumber(kpis.sessionCount ?? dashboard?.sessionCount);
  const attendancePct = asNumber(
    kpis.overallAttendancePercentage ??
      kpis.attendancePercentage ??
      dashboard?.attendancePercentage ??
      dashboard?.overallAttendancePercentage
  );
  const shortage = Array.isArray(dashboard?.shortageStudents)
    ? (dashboard?.shortageStudents as Record<string, unknown>[])
    : Array.isArray(dashboard?.shortage)
      ? (dashboard?.shortage as Record<string, unknown>[])
      : [];
  const trend = Array.isArray(dashboard?.attendanceTrend)
    ? (dashboard?.attendanceTrend as Record<string, unknown>[])
    : Array.isArray(dashboard?.trend)
      ? (dashboard?.trend as Record<string, unknown>[])
      : [];
  const empty = !dashboard || (studentCount === 0 && sessionCount === 0 && shortage.length === 0);

  function refresh() {
    startTransition(async () => {
      setError(null);
      setDenied(false);
      const qs = new URLSearchParams({ period });
      if (from) qs.set('from', from);
      if (to) qs.set('to', to);
      const res = await fetch(`/api/college/academic-analytics?${qs.toString()}`, { cache: 'no-store' });
      if (res.status === 403) {
        setDenied(true);
        return;
      }
      if (!res.ok) {
        setError('Unable to refresh academic analytics from ACD-10.');
        return;
      }
      const data = await res.json();
      setDashboard(data.data && typeof data.data === 'object' ? data.data : data);
    });
  }

  function attemptExport() {
    startTransition(async () => {
      setExportDenied(false);
      setError(null);
      const res = await fetch('/api/college/academic-analytics', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ reportType: 'ATTENDANCE_SUMMARY', format: 'CSV' }),
      });
      if (res.status === 403) {
        setExportDenied(true);
        return;
      }
      setError('Unexpected export response; export must remain fail-closed.');
    });
  }

  return (
    <div className="space-y-4" data-testid="college-academic-analytics-manager">
      {serviceUnavailable && (
        <div className="flex items-center gap-3 rounded-md border border-amber-300 bg-amber-50 p-4 text-xs text-amber-900">
          <AlertCircle className="h-5 w-5 shrink-0 text-amber-600" />
          <span>{serviceErrorMessage || 'Academic Analytics service unavailable.'}</span>
        </div>
      )}
      {denied && (
        <div
          className="rounded-md border border-red-200 bg-red-50 p-3 text-sm text-red-800"
          data-testid="college-academic-analytics-denied"
        >
          You do not have permission to view academic analytics (acd10.view).
        </div>
      )}
      {exportDenied && (
        <div
          className="rounded-md border border-slate-300 bg-slate-50 p-3 text-sm text-slate-800"
          data-testid="college-academic-analytics-export-denied"
        >
          Export is unavailable. Analytics export remains fail-closed for all roles (G-EXP-01).
        </div>
      )}
      {error && (
        <div className="rounded-md border border-red-200 bg-red-50 p-3 text-sm text-red-800" role="alert">
          {error}
        </div>
      )}

      <div className="flex flex-wrap items-end gap-3">
        <label className="text-xs text-slate-600">
          Period
          <input
            data-testid="college-academic-analytics-period"
            className="mt-1 block w-40 rounded-md border border-slate-200 px-3 py-2 text-sm"
            value={period}
            onChange={(e) => setPeriod(e.target.value)}
          />
        </label>
        <label className="text-xs text-slate-600">
          From
          <input
            data-testid="college-academic-analytics-from"
            type="date"
            className="mt-1 block rounded-md border border-slate-200 px-3 py-2 text-sm"
            value={from}
            onChange={(e) => setFrom(e.target.value)}
          />
        </label>
        <label className="text-xs text-slate-600">
          To
          <input
            data-testid="college-academic-analytics-to"
            type="date"
            className="mt-1 block rounded-md border border-slate-200 px-3 py-2 text-sm"
            value={to}
            onChange={(e) => setTo(e.target.value)}
          />
        </label>
        <button
          type="button"
          data-testid="college-academic-analytics-refresh"
          disabled={pending}
          onClick={refresh}
          className="rounded-md bg-[#0057c3] px-3 py-2 text-sm font-medium text-white disabled:opacity-50"
        >
          Apply filters
        </button>
        <button
          type="button"
          data-testid="college-academic-analytics-export"
          disabled={pending}
          onClick={attemptExport}
          className="rounded-md border border-slate-300 bg-white px-3 py-2 text-sm text-slate-700 disabled:opacity-50"
          title="Export is fail-closed (G-EXP-01)"
        >
          Request export (denied)
        </button>
      </div>

      <div
        className="grid gap-3 sm:grid-cols-2 lg:grid-cols-4"
        data-testid="college-academic-analytics-kpi-row"
      >
        <KpiCard icon={<Users className="h-4 w-4" />} label="Students" value={String(studentCount)} />
        <KpiCard icon={<Users className="h-4 w-4" />} label="Faculty" value={String(facultyCount)} />
        <KpiCard
          icon={<CalendarRange className="h-4 w-4" />}
          label="Sessions"
          value={String(sessionCount)}
        />
        <KpiCard
          icon={<BarChart3 className="h-4 w-4" />}
          label="Attendance %"
          value={`${attendancePct.toFixed(1)}%`}
        />
      </div>

      <div
        className="rounded-xl border border-slate-200 bg-white"
        data-testid="college-academic-analytics-table"
      >
        <div className="border-b border-slate-100 px-4 py-3 text-sm font-semibold text-slate-900">
          Attendance shortage (&lt; 75%)
        </div>
        {empty && !serviceUnavailable ? (
          <div
            className="px-4 py-8 text-center text-sm text-slate-500"
            data-testid="college-academic-analytics-empty"
          >
            No analytics facts for this college/period yet. Upstream attendance and timetable data
            populate these KPIs.
          </div>
        ) : (
          <div className="overflow-x-auto">
            <table className="min-w-full text-left text-sm">
              <thead className="bg-slate-50 text-xs uppercase text-slate-500">
                <tr>
                  <th className="px-4 py-2">Student</th>
                  <th className="px-4 py-2">Batch / Subject</th>
                  <th className="px-4 py-2">%</th>
                </tr>
              </thead>
              <tbody>
                {shortage.length === 0 ? (
                  <tr>
                    <td className="px-4 py-3 text-slate-500" colSpan={3}>
                      No shortage rows in range.
                    </td>
                  </tr>
                ) : (
                  shortage.slice(0, 25).map((row, idx) => (
                    <tr key={idx} className="border-t border-slate-100">
                      <td className="px-4 py-2">
                        {asString(row.studentName ?? row.name ?? row.studentId)}
                      </td>
                      <td className="px-4 py-2">
                        {asString(row.batchCode ?? row.subjectName ?? row.subjectId)}
                      </td>
                      <td className="px-4 py-2">
                        {asNumber(row.attendancePercentage ?? row.percentage).toFixed(1)}%
                      </td>
                    </tr>
                  ))
                )}
              </tbody>
            </table>
          </div>
        )}
      </div>

      <div
        className="rounded-xl border border-slate-200 bg-white p-4"
        data-testid="college-academic-analytics-trend"
      >
        <div className="mb-2 text-sm font-semibold text-slate-900">Recent attendance trend</div>
        {trend.length === 0 ? (
          <p className="text-sm text-slate-500">No trend points available.</p>
        ) : (
          <ul className="space-y-1 text-sm text-slate-700">
            {trend.slice(0, 14).map((point, idx) => (
              <li key={idx}>
                {asString(point.day ?? point.period ?? point.date)} —{' '}
                {asNumber(point.percentage ?? point.attendancePercentage ?? point.completion).toFixed(1)}
                %
              </li>
            ))}
          </ul>
        )}
      </div>
    </div>
  );
}

function KpiCard({
  icon,
  label,
  value,
}: {
  icon: React.ReactNode;
  label: string;
  value: string;
}) {
  return (
    <div className="rounded-xl border border-slate-200 bg-white p-4">
      <div className="mb-2 flex items-center gap-2 text-xs font-medium uppercase tracking-wide text-slate-500">
        {icon}
        {label}
      </div>
      <div className="text-2xl font-semibold text-slate-900">{value}</div>
    </div>
  );
}
