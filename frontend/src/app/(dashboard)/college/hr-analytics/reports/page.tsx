'use client';

import React, { useCallback, useEffect, useState } from 'react';
import Link from 'next/link';

interface PurposeCode {
  code: string;
  label: string;
  category: string;
}

interface ExportJob {
  exportId: string;
  templateCode: string;
  asOfDate: string;
  sensitivityTier: string;
  outputFormat: string;
  purposeCode: string | null;
  status: string;
  approvalScope: string;
  fileSha256Hash: string | null;
  rowCount: number | null;
}

interface ScheduleItem {
  scheduleId: string;
  name: string;
  reportCode: string;
  sensitivityTier: string;
  cronExpression: string;
  outputFormat: string;
  lastStatus: string | null;
}

const STATUTORY_CARDS = [
  {
    code: 'AISHE',
    title: 'AISHE Faculty Roster',
    badge: 'A4 · Dual-Approved',
    description: 'Annual Higher Education Survey faculty qualifications, designation & cadre roster.',
    defaultPurpose: 'STATUTORY_AISHE',
  },
  {
    code: 'NIRF',
    title: 'NIRF Faculty Profile',
    badge: 'A4 · Dual-Approved',
    description: 'National ranking faculty profile, PhD counts, experience & joining dates.',
    defaultPurpose: 'STATUTORY_NIRF',
  },
  {
    code: 'NAAC',
    title: 'NAAC Criterion 2 & 6',
    badge: 'A4 · Dual-Approved',
    description: 'Accreditation staffing adequacy, qualification & sanctioned post coverage.',
    defaultPurpose: 'STATUTORY_NAAC',
  },
  {
    code: 'PF-ESI-PT',
    title: 'PF / ESI / PT Statutory',
    badge: 'R17 ONLY · Dual-Approved A4',
    description: 'Financial-year statutory wage slab & contribution summary (strictly HR Manager R17).',
    defaultPurpose: 'STATUTORY_PF_ESI_PT',
  },
];

export default function HrAnalyticsReportsPage() {
  const [activeTab, setActiveTab] = useState<'statutory' | 'custom' | 'schedules' | 'exports'>('statutory');
  const [purposeCodes, setPurposeCodes] = useState<PurposeCode[]>([]);
  const [exportsList, setExportsList] = useState<ExportJob[]>([]);
  const [schedules, setSchedules] = useState<ScheduleItem[]>([]);
  const [statusFilter, setStatusFilter] = useState('ALL');

  // Statutory form state
  const [selectedTemplate, setSelectedTemplate] = useState('AISHE');
  const [asOfDate, setAsOfDate] = useState(new Date().toISOString().slice(0, 10));
  const [purposeCode, setPurposeCode] = useState('STATUTORY_AISHE');
  const [outputFormat, setOutputFormat] = useState('CSV');

  // Custom query builder state
  const [customMetric, setCustomMetric] = useState('HEADCOUNT_ACTIVE');
  const [customDimension, setCustomDimension] = useState('departmentId');
  const [customLimit, setCustomLimit] = useState('25');
  const [customSeries, setCustomSeries] = useState<Array<Record<string, unknown>>>([]);

  // Schedule form state
  const [schedName, setSchedName] = useState('');
  const [schedReportCode, setSchedReportCode] = useState('OPERATIONAL_WORKFORCE_KPI');
  const [schedCron, setSchedCron] = useState('0 7 * * 1');
  const [schedFormat, setSchedFormat] = useState('PDF');

  const [busy, setBusy] = useState(false);
  const [statusMessage, setStatusMessage] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);

  const refreshAll = useCallback(async () => {
    try {
      const [pRes, eRes, sRes] = await Promise.all([
        fetch('/api/college/hr-analytics/purpose-codes', { cache: 'no-store' }),
        fetch('/api/college/hr-analytics/exports', { cache: 'no-store' }),
        fetch('/api/college/hr-analytics/schedules', { cache: 'no-store' }),
      ]);
      if (pRes.ok) {
        const pJson = await pRes.json();
        setPurposeCodes(Array.isArray(pJson.items) ? pJson.items : []);
      }
      if (eRes.ok) {
        const eJson = await eRes.json();
        setExportsList(Array.isArray(eJson.items) ? eJson.items : []);
      }
      if (sRes.ok) {
        const sJson = await sRes.json();
        setSchedules(Array.isArray(sJson.items) ? sJson.items : []);
      }
    } catch {
      setError('Unable to reach HRM-08 reports gateway.');
    }
  }, []);

  useEffect(() => {
    refreshAll();
  }, [refreshAll]);

  async function handleRunStatutory(e: React.FormEvent) {
    e.preventDefault();
    setBusy(true);
    setError(null);
    setStatusMessage(null);
    try {
      const res = await fetch(`/api/college/hr-analytics/reports/statutory/${selectedTemplate}/run`, {
        method: 'POST',
        headers: {
          'Content-Type': 'application/json',
          'Idempotency-Key': `ui-stat-${selectedTemplate}-${asOfDate}-${purposeCode}`,
        },
        body: JSON.stringify({ asOfDate, purposeCode, outputFormat }),
      });
      const json = await res.json();
      if (!res.ok) {
        setError(`${json.code || res.status}: ${json.detail || 'Statutory pack denied.'}`);
      } else {
        setStatusMessage(`Statutory pack ${json.templateCode} queued (${json.status}) — awaiting distinct second approver.`);
        await refreshAll();
      }
    } catch {
      setError('Network error submitting statutory pack.');
    } finally {
      setBusy(false);
    }
  }

  async function handleRunCustomQuery(e: React.FormEvent) {
    e.preventDefault();
    setBusy(true);
    setError(null);
    setStatusMessage(null);
    try {
      const res = await fetch('/api/college/hr-analytics/reports/custom/query', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({
          metrics: [customMetric],
          dimensions: customDimension ? [customDimension] : [],
          limit: Number(customLimit) || 25,
        }),
      });
      const json = await res.json();
      if (!res.ok) {
        setCustomSeries([]);
        setError(`${json.code || res.status}: ${json.detail || 'Custom query denied.'}`);
      } else {
        setCustomSeries(Array.isArray(json.series) ? json.series : []);
        setStatusMessage(`Bounded custom query executed (${json.series?.length || 0} series returned).`);
      }
    } catch {
      setError('Network error executing bounded custom query.');
    } finally {
      setBusy(false);
    }
  }

  async function handleCreateSchedule(e: React.FormEvent) {
    e.preventDefault();
    setBusy(true);
    setError(null);
    setStatusMessage(null);
    try {
      const res = await fetch('/api/college/hr-analytics/schedules', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({
          name: schedName || `Weekly ${schedReportCode}`,
          reportCode: schedReportCode,
          cronExpression: schedCron,
          outputFormat: schedFormat,
          recipientUserIds: [],
        }),
      });
      const json = await res.json();
      if (!res.ok) {
        setError(`${json.code || res.status}: ${json.detail || 'Schedule creation failed.'}`);
      } else {
        setStatusMessage(`Link-only schedule "${json.name}" created (zero attachments).`);
        setSchedName('');
        await refreshAll();
      }
    } catch {
      setError('Network error creating schedule.');
    } finally {
      setBusy(false);
    }
  }

  async function handleApprove(exportId: string, approve: boolean) {
    setBusy(true);
    setError(null);
    setStatusMessage(null);
    try {
      const res = await fetch(`/api/college/hr-analytics/exports/${exportId}/approve`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ approve }),
      });
      const json = await res.json();
      if (!res.ok) {
        setError(`${json.code || res.status}: ${json.detail || 'Approval failed.'}`);
      } else {
        setStatusMessage(`Export ${exportId.slice(0, 8)} updated to ${json.status}.`);
        await refreshAll();
      }
    } catch {
      setError('Network error submitting approval decision.');
    } finally {
      setBusy(false);
    }
  }

  async function handleDownload(exportId: string) {
    setBusy(true);
    setError(null);
    try {
      const res = await fetch(`/api/college/hr-analytics/exports/${exportId}/download`, { cache: 'no-store' });
      const json = await res.json();
      if (!res.ok) {
        setError(`${json.code || res.status}: ${json.detail || 'Download denied.'}`);
      } else {
        setStatusMessage(`Signed STM-06 download token issued (${json.stm06Mode || 'STM-06'}, TTL ${json.expiresInSeconds}s).`);
      }
    } catch {
      setError('Network error requesting STM-06 download token.');
    } finally {
      setBusy(false);
    }
  }

  const filteredExports = statusFilter === 'ALL' ? exportsList : exportsList.filter((j) => j.status === statusFilter);
  const pendingCount = exportsList.filter((j) => j.status === 'PENDING_APPROVAL').length;
  const completedCount = exportsList.filter((j) => j.status === 'COMPLETED').length;

  return (
    <div className="min-h-screen bg-slate-50 p-6" data-testid="hrm08-reports-page">
      <div className="mx-auto max-w-7xl space-y-6">
        {/* Hero Card */}
        <div className="rounded-xl border border-slate-200 bg-white p-6 shadow-sm">
          <div className="flex flex-col gap-4 md:flex-row md:items-start md:justify-between">
            <div>
              <p className="text-xs font-semibold uppercase tracking-wider text-indigo-600">
                HRM-08 · Statutory Packs &amp; Governed Exports (US-034)
              </p>
              <h1 className="mt-1 text-2xl font-bold text-slate-900">
                Reports, Statutory Packs &amp; Export Queue (/college/hr-analytics/reports)
              </h1>
              <p className="mt-1 text-sm text-slate-600">
                Reproducible asOfDate statutory compliance packs (AISHE, NIRF, NAAC, PF/ESI/PT), bounded custom queries, link-only schedules, and dual-approved STM-06 downloads.
              </p>
            </div>
            <nav className="flex flex-wrap gap-2">
              <Link href="/college/hr-analytics/overview" className="rounded-lg border border-slate-200 bg-white px-3.5 py-2 text-xs font-semibold text-slate-700 hover:bg-slate-50">
                Overview
              </Link>
              <Link href="/college/hr-analytics/reports" className="rounded-lg bg-indigo-600 px-3.5 py-2 text-xs font-semibold text-white">
                Statutory &amp; Exports
              </Link>
              <Link href="/college/hr-analytics/admin" className="rounded-lg border border-slate-200 bg-white px-3.5 py-2 text-xs font-semibold text-slate-700 hover:bg-slate-50">
                Governance &amp; Admin
              </Link>
            </nav>
          </div>
        </div>

        {/* 4-Column Summary Strip */}
        <div className="grid grid-cols-2 gap-4 sm:grid-cols-4">
          <div className="rounded-xl border border-slate-200 bg-white p-4 shadow-sm">
            <div className="text-xs font-medium text-slate-500">Total Export Jobs</div>
            <div className="mt-1 tabular-nums text-2xl font-bold text-slate-900">{exportsList.length}</div>
          </div>
          <div className="rounded-xl border border-slate-200 bg-white p-4 shadow-sm">
            <div className="text-xs font-medium text-slate-500">Pending Dual-Approval</div>
            <div className="mt-1 tabular-nums text-2xl font-bold text-amber-600">{pendingCount}</div>
          </div>
          <div className="rounded-xl border border-slate-200 bg-white p-4 shadow-sm">
            <div className="text-xs font-medium text-slate-500">Finalized Filings</div>
            <div className="mt-1 tabular-nums text-2xl font-bold text-emerald-600">{completedCount}</div>
          </div>
          <div className="rounded-xl border border-slate-200 bg-white p-4 shadow-sm">
            <div className="text-xs font-medium text-slate-500">Link-Only Schedules</div>
            <div className="mt-1 tabular-nums text-2xl font-bold text-indigo-600">{schedules.length}</div>
          </div>
        </div>

        {error && (
          <div className="rounded-xl border border-rose-200 bg-rose-50 px-4 py-3 text-sm text-rose-800" data-testid="hrm08-reports-error">
            {error}
          </div>
        )}
        {statusMessage && (
          <div className="rounded-xl border border-emerald-200 bg-emerald-50 px-4 py-3 text-sm text-emerald-800" data-testid="hrm08-reports-status">
            {statusMessage}
          </div>
        )}

        {/* 4-Tab Pill Bar */}
        <div className="flex flex-wrap gap-2">
          {([
            ['statutory', 'Statutory Packs'],
            ['custom', 'Custom Query Builder'],
            ['schedules', 'Link-Only Schedules'],
            ['exports', 'Export History & Downloads'],
          ] as const).map(([key, label]) => (
            <button
              key={key}
              type="button"
              onClick={() => setActiveTab(key)}
              data-testid={`hrm08-reports-tab-${key}`}
              className={`rounded-lg px-4 py-2 text-xs font-semibold transition-colors ${
                activeTab === key
                  ? 'bg-indigo-600 text-white shadow-sm'
                  : 'border border-slate-200 bg-white text-slate-700 hover:bg-slate-50'
              }`}
            >
              {label}
            </button>
          ))}
        </div>

        {/* Tab 1: Statutory Packs */}
        {activeTab === 'statutory' && (
          <div className="space-y-5" data-testid="hrm08-statutory-runner">
            <div className="grid grid-cols-1 gap-4 sm:grid-cols-2 lg:grid-cols-4">
              {STATUTORY_CARDS.map((card) => {
                const active = selectedTemplate === card.code;
                return (
                  <button
                    key={card.code}
                    type="button"
                    onClick={() => {
                      setSelectedTemplate(card.code);
                      setPurposeCode(card.defaultPurpose);
                    }}
                    data-testid={`hrm08-statutory-card-${card.code.toLowerCase()}`}
                    className={`rounded-xl border p-5 text-left shadow-sm transition ${
                      active
                        ? 'border-indigo-500 bg-indigo-50/40 ring-1 ring-indigo-500'
                        : 'border-slate-200 bg-white hover:border-slate-300'
                    }`}
                  >
                    <span
                      className={`inline-flex rounded-full px-2.5 py-0.5 text-[11px] font-semibold ${
                        card.code === 'PF-ESI-PT'
                          ? 'bg-rose-50 text-rose-700 ring-1 ring-rose-200'
                          : 'bg-amber-50 text-amber-800 ring-1 ring-amber-200'
                      }`}
                    >
                      {card.badge}
                    </span>
                    <h3 className="mt-3 text-sm font-bold text-slate-900">{card.title}</h3>
                    <p className="mt-1 text-xs text-slate-600">{card.description}</p>
                  </button>
                );
              })}
            </div>

            <form
              onSubmit={handleRunStatutory}
              className="rounded-xl border border-slate-200 bg-white p-6 shadow-sm"
            >
              <h2 className="text-base font-semibold text-slate-900">
                Execute Reproducible Statutory Filing ({selectedTemplate})
              </h2>
              <p className="mt-0.5 text-xs text-slate-500">
                Mandatory asOfDate + managed purpose code + distinct second approver (approver != requester). Durable filing record outlives STM-06 TTL.
              </p>
              <div className="mt-4 grid grid-cols-1 gap-4 md:grid-cols-4">
                <div>
                  <label className="block text-xs font-semibold text-slate-700">As-Of Date (Mandatory)</label>
                  <input
                    type="date"
                    required
                    value={asOfDate}
                    onChange={(e) => setAsOfDate(e.target.value)}
                    data-testid="hrm08-asof-input"
                    className="mt-1 w-full rounded-lg border border-slate-200 bg-white px-3 py-2 text-sm text-slate-900"
                  />
                </div>
                <div>
                  <label className="block text-xs font-semibold text-slate-700">Managed Purpose Code</label>
                  <select
                    value={purposeCode}
                    onChange={(e) => setPurposeCode(e.target.value)}
                    data-testid="hrm08-purpose-select"
                    className="mt-1 w-full rounded-lg border border-slate-200 bg-white px-3 py-2 text-sm text-slate-900"
                  >
                    {purposeCodes.length === 0 ? (
                      <option value={purposeCode}>{purposeCode}</option>
                    ) : (
                      purposeCodes.map((p) => (
                        <option key={p.code} value={p.code}>
                          {p.code} — {p.label}
                        </option>
                      ))
                    )}
                  </select>
                </div>
                <div>
                  <label className="block text-xs font-semibold text-slate-700">Output Format</label>
                  <select
                    value={outputFormat}
                    onChange={(e) => setOutputFormat(e.target.value)}
                    className="mt-1 w-full rounded-lg border border-slate-200 bg-white px-3 py-2 text-sm text-slate-900"
                  >
                    <option value="CSV">CSV</option>
                    <option value="XLSX">XLSX</option>
                    <option value="PDF">PDF</option>
                  </select>
                </div>
                <div className="flex items-end">
                  <button
                    type="submit"
                    disabled={busy}
                    data-testid="hrm08-run-statutory-btn"
                    className="w-full rounded-lg bg-indigo-600 px-4 py-2 text-sm font-semibold text-white hover:bg-indigo-700 disabled:opacity-50"
                  >
                    {busy ? 'Queuing...' : 'Queue for Dual Approval'}
                  </button>
                </div>
              </div>
            </form>
          </div>
        )}

        {/* Tab 2: Bounded Custom Query Builder */}
        {activeTab === 'custom' && (
          <section className="rounded-xl border border-slate-200 bg-white p-6 shadow-sm" data-testid="hrm08-custom-query-panel">
            <h2 className="text-base font-semibold text-slate-900">Bounded Custom Report Query Builder (US-025)</h2>
            <p className="mt-0.5 text-xs text-slate-500">
              Allowlisted dimensions, discrete periods, k-anonymity &amp; anti-differencing guard (no raw SQL or NOT IN exclusions).
            </p>
            <form onSubmit={handleRunCustomQuery} className="mt-4 grid grid-cols-1 gap-4 md:grid-cols-4">
              <div>
                <label className="block text-xs font-semibold text-slate-700">Metric</label>
                <select
                  value={customMetric}
                  onChange={(e) => setCustomMetric(e.target.value)}
                  data-testid="hrm08-custom-metric-select"
                  className="mt-1 w-full rounded-lg border border-slate-200 bg-white px-3 py-2 text-sm"
                >
                  <option value="HEADCOUNT_ACTIVE">HEADCOUNT_ACTIVE (A1)</option>
                  <option value="ATTRITION_RATE_ANNUAL">ATTRITION_RATE_ANNUAL (A1/A3)</option>
                  <option value="ATTENDANCE_COMPLIANCE_PCT">ATTENDANCE_COMPLIANCE_PCT (A1)</option>
                  <option value="LEAVE_UTILIZATION_PCT">LEAVE_UTILIZATION_PCT (A2)</option>
                </select>
              </div>
              <div>
                <label className="block text-xs font-semibold text-slate-700">Allowlisted Dimension</label>
                <select
                  value={customDimension}
                  onChange={(e) => setCustomDimension(e.target.value)}
                  className="mt-1 w-full rounded-lg border border-slate-200 bg-white px-3 py-2 text-sm"
                >
                  <option value="">None (Total Rollup)</option>
                  <option value="departmentId">departmentId</option>
                  <option value="collegeId">collegeId</option>
                  <option value="cadre">cadre</option>
                  <option value="gender">gender</option>
                </select>
              </div>
              <div>
                <label className="block text-xs font-semibold text-slate-700">Row Limit (Cap &le; 100)</label>
                <input
                  type="number"
                  min={1}
                  max={100}
                  value={customLimit}
                  onChange={(e) => setCustomLimit(e.target.value)}
                  className="mt-1 w-full rounded-lg border border-slate-200 bg-white px-3 py-2 text-sm"
                />
              </div>
              <div className="flex items-end">
                <button
                  type="submit"
                  disabled={busy}
                  data-testid="hrm08-run-custom-btn"
                  className="w-full rounded-lg bg-indigo-600 px-4 py-2 text-sm font-semibold text-white hover:bg-indigo-700 disabled:opacity-50"
                >
                  Execute Bounded Query
                </button>
              </div>
            </form>
            {customSeries.length > 0 && (
              <pre className="mt-4 max-h-64 overflow-auto rounded-lg border border-slate-200 bg-slate-50 p-3 text-xs text-slate-800">
                {JSON.stringify(customSeries, null, 2)}
              </pre>
            )}
          </section>
        )}

        {/* Tab 3: Link-Only Schedules */}
        {activeTab === 'schedules' && (
          <section className="space-y-5" data-testid="hrm08-reports-schedules-panel">
            <form onSubmit={handleCreateSchedule} className="rounded-xl border border-slate-200 bg-white p-6 shadow-sm">
              <h2 className="text-base font-semibold text-slate-900">Create Link-Only Scheduled Report (US-027)</h2>
              <p className="mt-0.5 text-xs text-slate-500">
                Zero email attachments; recipient role &amp; scope are re-verified on every run before queuing COMM-01 outbox notification.
              </p>
              <div className="mt-4 grid grid-cols-1 gap-4 md:grid-cols-5">
                <input
                  type="text"
                  placeholder="Schedule Name"
                  value={schedName}
                  onChange={(e) => setSchedName(e.target.value)}
                  className="rounded-lg border border-slate-200 px-3 py-2 text-sm"
                />
                <select
                  value={schedReportCode}
                  onChange={(e) => setSchedReportCode(e.target.value)}
                  className="rounded-lg border border-slate-200 px-3 py-2 text-sm"
                >
                  <option value="OPERATIONAL_WORKFORCE_KPI">OPERATIONAL_WORKFORCE_KPI (A1)</option>
                  <option value="EXECUTIVE_HR_SCORECARD">EXECUTIVE_HR_SCORECARD (A3)</option>
                </select>
                <input
                  type="text"
                  value={schedCron}
                  onChange={(e) => setSchedCron(e.target.value)}
                  className="rounded-lg border border-slate-200 px-3 py-2 font-mono text-sm"
                />
                <select
                  value={schedFormat}
                  onChange={(e) => setSchedFormat(e.target.value)}
                  className="rounded-lg border border-slate-200 px-3 py-2 text-sm"
                >
                  <option value="PDF">PDF</option>
                  <option value="CSV">CSV</option>
                  <option value="XLSX">XLSX</option>
                </select>
                <button
                  type="submit"
                  disabled={busy}
                  className="rounded-lg bg-indigo-600 px-4 py-2 text-sm font-semibold text-white hover:bg-indigo-700 disabled:opacity-50"
                >
                  Save Schedule
                </button>
              </div>
            </form>

            <div className="rounded-xl border border-slate-200 bg-white p-6 shadow-sm">
              <h3 className="text-sm font-semibold text-slate-900">Configured Recurring Schedules</h3>
              <div className="mt-3 overflow-x-auto">
                <table className="min-w-full divide-y divide-slate-200 text-sm">
                  <thead className="bg-slate-50">
                    <tr className="text-left text-xs font-semibold uppercase tracking-wider text-slate-500">
                      <th className="px-3 py-2.5">Name</th>
                      <th className="px-3 py-2.5">Report Code</th>
                      <th className="px-3 py-2.5">Cron</th>
                      <th className="px-3 py-2.5">Delivery</th>
                      <th className="px-3 py-2.5">Status</th>
                    </tr>
                  </thead>
                  <tbody className="divide-y divide-slate-100">
                    {schedules.length === 0 ? (
                      <tr>
                        <td colSpan={5} className="px-3 py-6 text-center text-slate-500">
                          No link-only schedules configured yet.
                        </td>
                      </tr>
                    ) : (
                      schedules.map((s) => (
                        <tr key={s.scheduleId}>
                          <td className="px-3 py-3 font-medium text-slate-900">{s.name}</td>
                          <td className="px-3 py-3 text-slate-700">{s.reportCode}</td>
                          <td className="px-3 py-3 font-mono text-xs text-slate-600">{s.cronExpression}</td>
                          <td className="px-3 py-3">
                            <span className="rounded-full bg-indigo-50 px-2.5 py-0.5 text-xs font-semibold text-indigo-700">
                              LINK_ONLY ({s.outputFormat})
                            </span>
                          </td>
                          <td className="px-3 py-3 text-xs font-semibold text-slate-700">{s.lastStatus || 'ACTIVE'}</td>
                        </tr>
                      ))
                    )}
                  </tbody>
                </table>
              </div>
            </div>
          </section>
        )}

        {/* Tab 4: Export History & Downloads */}
        {activeTab === 'exports' && (
          <section className="rounded-xl border border-slate-200 bg-white p-6 shadow-sm" data-testid="hrm08-export-queue-panel">
            <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
              <div>
                <h2 className="text-base font-semibold text-slate-900">Export Job History &amp; Durable Filing Records</h2>
                <p className="text-xs text-slate-500">
                  Own-job download isolation (410 GONE on EXPIRED; R17 cross-user requires break-glass reason).
                </p>
              </div>
              <select
                value={statusFilter}
                onChange={(e) => setStatusFilter(e.target.value)}
                data-testid="hrm08-export-status-filter"
                className="rounded-lg border border-slate-200 bg-white px-3 py-1.5 text-xs font-medium text-slate-700"
              >
                <option value="ALL">All Statuses</option>
                <option value="PENDING_APPROVAL">PENDING_APPROVAL</option>
                <option value="COMPLETED">COMPLETED</option>
                <option value="EXPIRED">EXPIRED (410)</option>
                <option value="REJECTED">REJECTED</option>
              </select>
            </div>

            <div className="mt-4 overflow-x-auto">
              <table className="min-w-full divide-y divide-slate-200 text-sm" data-testid="hrm08-export-queue-table">
                <thead className="bg-slate-50">
                  <tr className="text-left text-xs font-semibold uppercase tracking-wider text-slate-500">
                    <th className="px-3 py-2.5">Template</th>
                    <th className="px-3 py-2.5">As Of</th>
                    <th className="px-3 py-2.5">Tier</th>
                    <th className="px-3 py-2.5">Purpose</th>
                    <th className="px-3 py-2.5">Status</th>
                    <th className="px-3 py-2.5">SHA-256</th>
                    <th className="px-3 py-2.5">Actions</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-100">
                  {filteredExports.length === 0 ? (
                    <tr>
                      <td colSpan={7} className="px-3 py-6 text-center text-slate-500">
                        No export jobs visible in current scope.
                      </td>
                    </tr>
                  ) : (
                    filteredExports.map((job) => (
                      <tr key={job.exportId} className="hover:bg-slate-50/70">
                        <td className="px-3 py-3 font-medium text-slate-900">{job.templateCode}</td>
                        <td className="px-3 py-3 tabular-nums text-slate-600">{job.asOfDate}</td>
                        <td className="px-3 py-3">
                          <span className="rounded bg-slate-100 px-2 py-0.5 text-xs font-semibold text-slate-700">
                            {job.sensitivityTier}
                          </span>
                        </td>
                        <td className="px-3 py-3 text-xs text-slate-600">{job.purposeCode || '—'}</td>
                        <td className="px-3 py-3">
                          <span
                            className={`inline-flex rounded-full px-2.5 py-0.5 text-xs font-semibold ring-1 ${
                              job.status === 'COMPLETED'
                                ? 'bg-emerald-50 text-emerald-700 ring-emerald-200'
                                : job.status === 'PENDING_APPROVAL'
                                  ? 'bg-amber-50 text-amber-800 ring-amber-200'
                                  : 'bg-rose-50 text-rose-700 ring-rose-200'
                            }`}
                          >
                            {job.status}
                          </span>
                        </td>
                        <td className="px-3 py-3 font-mono text-xs text-slate-500">
                          {job.fileSha256Hash ? `${job.fileSha256Hash.slice(0, 12)}…` : '—'}
                        </td>
                        <td className="px-3 py-3">
                          <div className="flex gap-2">
                            {job.status === 'PENDING_APPROVAL' && (
                              <>
                                <button
                                  type="button"
                                  disabled={busy}
                                  onClick={() => handleApprove(job.exportId, true)}
                                  className="rounded-md bg-emerald-600 px-2.5 py-1 text-xs font-semibold text-white hover:bg-emerald-700"
                                >
                                  Approve
                                </button>
                                <button
                                  type="button"
                                  disabled={busy}
                                  onClick={() => handleApprove(job.exportId, false)}
                                  className="rounded-md bg-rose-600 px-2.5 py-1 text-xs font-semibold text-white hover:bg-rose-700"
                                >
                                  Reject
                                </button>
                              </>
                            )}
                            {job.status === 'COMPLETED' && (
                              <button
                                type="button"
                                disabled={busy}
                                onClick={() => handleDownload(job.exportId)}
                                className="rounded-md bg-indigo-600 px-2.5 py-1 text-xs font-semibold text-white hover:bg-indigo-700"
                              >
                                Download (STM-06)
                              </button>
                            )}
                          </div>
                        </td>
                      </tr>
                    ))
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
