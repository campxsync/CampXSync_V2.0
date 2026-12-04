'use client';

import React, { useCallback, useEffect, useState } from 'react';

type TabKey =
  | 'dashboard'
  | 'available'
  | 'catalogue'
  | 'history'
  | 'export'
  | 'schedule'
  | 'synthetic';

interface OverviewData {
  service?: string;
  collegeId?: string;
  roleCode?: string;
  allowlist?: string[];
  exportEnabled?: boolean;
  schedulingEnabled?: boolean;
  emptyCatalogueMessage?: string;
  syntheticFixtureEnabled?: boolean;
}

interface HistoryItem {
  id: string;
  reportCode: string;
  actorRole: string;
  scopeType: string;
  runState: string;
  sourceStatus?: string | null;
  rowCount?: number | null;
  durationMs?: number | null;
  startedAt?: string | null;
}

interface SyntheticRow {
  recordRef: string;
  collegeId: string;
  departmentCode: string;
  label: string;
  sourceStatus: string;
}

export default function CollegeReportsPage() {
  const [activeTab, setActiveTab] = useState<TabKey>('dashboard');
  const [loading, setLoading] = useState(true);
  const [errorMsg, setErrorMsg] = useState<string | null>(null);
  const [overview, setOverview] = useState<OverviewData | null>(null);
  const [dashboardCards, setDashboardCards] = useState<Record<string, unknown>[]>([]);
  const [availableItems, setAvailableItems] = useState<Record<string, unknown>[]>([]);
  const [catalogueItems, setCatalogueItems] = useState<Record<string, unknown>[]>([]);
  const [historyItems, setHistoryItems] = useState<HistoryItem[]>([]);
  const [historyVisibility, setHistoryVisibility] = useState<string>('');
  const [scenario, setScenario] = useState<string>('SUCCESS');
  const [syntheticResult, setSyntheticResult] = useState<Record<string, unknown> | null>(null);
  const [syntheticEnabled, setSyntheticEnabled] = useState<boolean>(false);
  const [exportDenial, setExportDenial] = useState<string | null>(null);
  const [actionMsg, setActionMsg] = useState<string | null>(null);

  const loadAll = useCallback(async () => {
    setLoading(true);
    setErrorMsg(null);
    try {
      const ovRes = await fetch('/api/college/reports?view=overview', { cache: 'no-store' });
      const ovBody = await ovRes.json().catch(() => ({}));
      if (!ovRes.ok) {
        setErrorMsg(ovBody.message || 'Access denied or reporting service unavailable.');
        setOverview(null);
        setLoading(false);
        return;
      }
      setOverview(ovBody);

      const [dashRes, availRes, histRes] = await Promise.all([
        fetch('/api/college/reports?view=dashboard', { cache: 'no-store' }),
        fetch('/api/college/reports?view=available', { cache: 'no-store' }),
        fetch('/api/college/reports?view=history&page=1&pageSize=25', { cache: 'no-store' }),
      ]);
      const dashBody = await dashRes.json().catch(() => ({}));
      const availBody = await availRes.json().catch(() => ({}));
      const histBody = await histRes.json().catch(() => ({}));

      setDashboardCards(Array.isArray(dashBody.cards) ? dashBody.cards : []);
      setAvailableItems(Array.isArray(availBody.items) ? availBody.items : []);
      setHistoryItems(Array.isArray(histBody.items) ? histBody.items : []);
      setHistoryVisibility(String(histBody.visibility || ''));

      if (ovBody.roleCode === 'R04') {
        const catRes = await fetch('/api/college/reports?view=catalogue', { cache: 'no-store' });
        const catBody = await catRes.json().catch(() => ({}));
        setCatalogueItems(Array.isArray(catBody.items) ? catBody.items : []);
      }
    } catch {
      setErrorMsg('Unable to reach College Reporting service.');
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    loadAll();
  }, [loadAll]);

  const isCollegeAdmin = overview?.roleCode === 'R04';

  async function runSynthetic() {
    setActionMsg(null);
    const res = await fetch('/api/college/reports', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({
        action: 'synthetic-run',
        page: 1,
        pageSize: 25,
        payload: { scenario },
      }),
    });
    const body = await res.json().catch(() => ({}));
    setSyntheticResult(body);
    await loadAll();
  }

  async function toggleSyntheticSetting(nextEnabled: boolean) {
    setActionMsg(null);
    const res = await fetch('/api/college/reports', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ action: 'synthetic-settings', enabled: nextEnabled }),
    });
    if (res.ok) {
      setSyntheticEnabled(nextEnabled);
      setActionMsg(`Synthetic fixture college toggle saved: ${nextEnabled ? 'ENABLED' : 'DISABLED'}.`);
    } else {
      const b = await res.json().catch(() => ({}));
      setActionMsg(b.message || 'Unable to update setting.');
    }
  }

  async function requestExportDenial() {
    setExportDenial(null);
    const res = await fetch('/api/college/reports', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({
        action: 'export',
        reportCode: 'CADM06_TEST_SYNTHETIC_REPORT',
        payload: {},
      }),
    });
    const body = await res.json().catch(() => ({}));
    setExportDenial(body.message || 'Export is disabled in V1.');
  }

  async function resetArrangement() {
    setActionMsg(null);
    const res = await fetch('/api/college/reports', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ action: 'arrangement-reset' }),
    });
    if (res.ok) {
      setActionMsg('Default dashboard card arrangement restored.');
    }
  }

  const tabs: { key: TabKey; label: string; show: boolean }[] = [
    { key: 'dashboard', label: 'Dashboard', show: true },
    { key: 'available', label: 'Available Reports', show: true },
    { key: 'catalogue', label: 'Catalogue & Controls', show: isCollegeAdmin },
    { key: 'history', label: 'Execution History', show: true },
    { key: 'export', label: 'Export Review', show: true },
    { key: 'schedule', label: 'Scheduled Reports', show: isCollegeAdmin },
    {
      key: 'synthetic',
      label: 'Synthetic Verification',
      show: Boolean(overview?.syntheticFixtureEnabled),
    },
  ];

  return (
    <div className="min-h-screen bg-[#F4F7FB] p-6" data-testid="cadm06-reports-page">
      <div className="mx-auto max-w-6xl space-y-6">
        <div className="rounded-2xl bg-white p-6 shadow-sm">
          <div className="flex flex-wrap items-center justify-between gap-4">
            <div>
              <h1 className="text-2xl font-semibold text-slate-900">College Reporting &amp; Analytics</h1>
              <p className="mt-1 text-sm text-slate-600">
                Constrained college-scoped reporting framework (CADM-06). Real catalogue ships empty until owner-approved report definitions and source contracts are published.
              </p>
            </div>
            {overview && (
              <span
                className="rounded-full bg-slate-100 px-3 py-1 text-xs font-medium text-slate-700"
                data-testid="cadm06-role-badge"
              >
                Role: {overview.roleCode} · Scope: College
              </span>
            )}
          </div>
        </div>

        {loading && (
          <div className="rounded-2xl bg-white p-6 text-sm text-slate-600 shadow-sm">
            Loading College Reporting desk...
          </div>
        )}

        {!loading && errorMsg && (
          <div
            className="rounded-2xl border border-red-200 bg-red-50 p-6 text-sm text-red-800"
            data-testid="cadm06-access-denied"
          >
            {errorMsg}
          </div>
        )}

        {!loading && !errorMsg && overview && (
          <>
            <div className="flex flex-wrap gap-2" data-testid="cadm06-tabs">
              {tabs
                .filter((t) => t.show)
                .map((t) => (
                  <button
                    key={t.key}
                    type="button"
                    data-testid={`cadm06-tab-${t.key}`}
                    onClick={() => setActiveTab(t.key)}
                    className={`rounded-xl px-4 py-2 text-sm font-medium transition ${
                      activeTab === t.key
                        ? 'bg-[#1F6FEB] text-white'
                        : 'bg-white text-slate-700 hover:bg-slate-100'
                    }`}
                  >
                    {t.label}
                  </button>
                ))}
            </div>

            {actionMsg && (
              <div
                className="rounded-xl border border-blue-200 bg-blue-50 px-4 py-3 text-sm text-blue-900"
                data-testid="cadm06-action-message"
              >
                {actionMsg}
              </div>
            )}

            {activeTab === 'dashboard' && (
              <div className="rounded-2xl bg-white p-6 shadow-sm" data-testid="cadm06-panel-dashboard">
                <h2 className="text-lg font-semibold text-slate-900">College Reporting Dashboard</h2>
                {dashboardCards.length === 0 ? (
                  <p className="mt-4 text-sm text-slate-600" data-testid="cadm06-empty-catalogue">
                    {overview.emptyCatalogueMessage || 'No reports published for this scope.'}
                  </p>
                ) : (
                  <div className="mt-4 grid grid-cols-1 gap-4 md:grid-cols-2">
                    {dashboardCards.map((c, idx) => (
                      <div key={idx} className="rounded-xl border border-slate-200 p-4">
                        <div className="font-medium text-slate-900">{String(c.title || c.code)}</div>
                        <div className="mt-1 text-xs text-slate-500">{String(c.purpose || '')}</div>
                      </div>
                    ))}
                  </div>
                )}
              </div>
            )}

            {activeTab === 'available' && (
              <div className="rounded-2xl bg-white p-6 shadow-sm" data-testid="cadm06-panel-available">
                <h2 className="text-lg font-semibold text-slate-900">Available Reports</h2>
                {availableItems.length === 0 ? (
                  <p className="mt-4 text-sm text-slate-600" data-testid="cadm06-available-empty">
                    No reports published for this scope.
                  </p>
                ) : (
                  <ul className="mt-4 space-y-2">
                    {availableItems.map((it, i) => (
                      <li key={i} className="rounded-xl border border-slate-200 p-3 text-sm">
                        {String(it.title || it.code)}
                      </li>
                    ))}
                  </ul>
                )}
              </div>
            )}

            {activeTab === 'catalogue' && isCollegeAdmin && (
              <div className="rounded-2xl bg-white p-6 shadow-sm space-y-4" data-testid="cadm06-panel-catalogue">
                <div className="flex items-center justify-between">
                  <h2 className="text-lg font-semibold text-slate-900">Report Catalogue &amp; Publication Controls</h2>
                  <button
                    type="button"
                    data-testid="cadm06-restore-arrangement"
                    onClick={resetArrangement}
                    className="rounded-xl border border-slate-300 px-3 py-1.5 text-xs font-medium text-slate-700 hover:bg-slate-50"
                  >
                    Restore Default Arrangement
                  </button>
                </div>
                {catalogueItems.length === 0 ? (
                  <p className="text-sm text-slate-600" data-testid="cadm06-catalogue-empty">
                    No reports published for this scope.
                  </p>
                ) : (
                  <div className="space-y-2">
                    {catalogueItems.map((item, i) => (
                      <div key={i} className="flex items-center justify-between rounded-xl border border-slate-200 p-3 text-sm">
                        <span>{String(item.title || item.code)}</span>
                        <span className="text-xs text-slate-500">
                          {item.enabledForCollege ? 'ENABLED' : 'DISABLED'}
                        </span>
                      </div>
                    ))}
                  </div>
                )}
              </div>
            )}

            {activeTab === 'history' && (
              <div className="rounded-2xl bg-white p-6 shadow-sm" data-testid="cadm06-panel-history">
                <div className="flex items-center justify-between">
                  <h2 className="text-lg font-semibold text-slate-900">Execution History (Metadata Only)</h2>
                  <span className="text-xs text-slate-500" data-testid="cadm06-history-visibility">
                    {historyVisibility}
                  </span>
                </div>
                {historyItems.length === 0 ? (
                  <p className="mt-4 text-sm text-slate-600">No execution history recorded yet.</p>
                ) : (
                  <div className="mt-4 overflow-x-auto">
                    <table className="w-full text-left text-xs">
                      <thead>
                        <tr className="border-b border-slate-200 text-slate-500">
                          <th className="py-2 pr-3">Report</th>
                          <th className="py-2 pr-3">Role</th>
                          <th className="py-2 pr-3">Scope</th>
                          <th className="py-2 pr-3">Run State</th>
                          <th className="py-2 pr-3">Source Status</th>
                          <th className="py-2 pr-3">Rows</th>
                          <th className="py-2">Duration (ms)</th>
                        </tr>
                      </thead>
                      <tbody>
                        {historyItems.map((h) => (
                          <tr key={h.id} className="border-b border-slate-100">
                            <td className="py-2 pr-3 font-medium text-slate-900">{h.reportCode}</td>
                            <td className="py-2 pr-3">{h.actorRole}</td>
                            <td className="py-2 pr-3">{h.scopeType}</td>
                            <td className="py-2 pr-3">{h.runState}</td>
                            <td className="py-2 pr-3">{h.sourceStatus || '—'}</td>
                            <td className="py-2 pr-3">{h.rowCount ?? '—'}</td>
                            <td className="py-2">{h.durationMs ?? '—'}</td>
                          </tr>
                        ))}
                      </tbody>
                    </table>
                  </div>
                )}
              </div>
            )}

            {activeTab === 'export' && (
              <div className="rounded-2xl bg-white p-6 shadow-sm space-y-4" data-testid="cadm06-panel-export">
                <h2 className="text-lg font-semibold text-slate-900">Export Review</h2>
                <p className="text-sm text-slate-600">
                  Exports are disabled by default in V1 until Data Governance &amp; Privacy (IADM-05) export policy, source-domain export contracts, file format, and size caps are approved.
                </p>
                <button
                  type="button"
                  data-testid="cadm06-request-export-btn"
                  onClick={requestExportDenial}
                  className="rounded-xl bg-[#1F6FEB] px-4 py-2 text-sm font-medium text-white"
                >
                  Request Export
                </button>
                {exportDenial && (
                  <div
                    className="rounded-xl border border-amber-200 bg-amber-50 p-4 text-sm text-amber-900"
                    data-testid="cadm06-export-denial-msg"
                  >
                    {exportDenial}
                  </div>
                )}
              </div>
            )}

            {activeTab === 'schedule' && isCollegeAdmin && (
              <div className="rounded-2xl bg-white p-6 shadow-sm" data-testid="cadm06-panel-schedule">
                <h2 className="text-lg font-semibold text-slate-900">Scheduled Reports</h2>
                <p className="mt-3 text-sm text-slate-600" data-testid="cadm06-schedule-disabled">
                  Scheduled reports are not enabled.
                </p>
              </div>
            )}

            {activeTab === 'synthetic' && overview.syntheticFixtureEnabled && (
              <div className="rounded-2xl bg-white p-6 shadow-sm space-y-4" data-testid="cadm06-panel-synthetic">
                <div
                  className="rounded-xl border border-amber-300 bg-amber-50 px-4 py-3 text-xs font-semibold tracking-wide text-amber-900"
                  data-testid="cadm06-synthetic-banner"
                >
                  TEST FIXTURE - SYNTHETIC DATA (DEV / Non-Production Only — Excluded from Real Catalogue)
                </div>
                <div className="flex flex-wrap items-center gap-3">
                  <select
                    data-testid="cadm06-synthetic-scenario"
                    value={scenario}
                    onChange={(e) => setScenario(e.target.value)}
                    className="rounded-xl border border-slate-300 px-3 py-2 text-sm"
                  >
                    <option value="SUCCESS">SUCCESS (Synthetic Rows)</option>
                    <option value="NO_DATA">NO_DATA</option>
                    <option value="SOURCE_UNAVAILABLE">SOURCE_UNAVAILABLE</option>
                    <option value="PARTIAL">PARTIAL</option>
                    <option value="TIMEOUT">TIMEOUT</option>
                    <option value="OVERSIZED">OVERSIZED</option>
                  </select>
                  <button
                    type="button"
                    data-testid="cadm06-synthetic-run-btn"
                    onClick={runSynthetic}
                    className="rounded-xl bg-[#1F6FEB] px-4 py-2 text-sm font-medium text-white"
                  >
                    Run Synthetic Report
                  </button>
                  {isCollegeAdmin && (
                    <button
                      type="button"
                      data-testid="cadm06-synthetic-toggle-btn"
                      onClick={() => toggleSyntheticSetting(!syntheticEnabled)}
                      className="rounded-xl border border-slate-300 px-3 py-2 text-sm text-slate-700"
                    >
                      {syntheticEnabled ? 'Disable Fixture Setting' : 'Enable Fixture Setting'}
                    </button>
                  )}
                </div>

                {syntheticResult && (
                  <div className="space-y-3 rounded-xl border border-slate-200 p-4" data-testid="cadm06-synthetic-result">
                    <div className="flex flex-wrap gap-4 text-xs text-slate-600">
                      <span>Run State: <strong>{String(syntheticResult.runState || syntheticResult.error)}</strong></span>
                      <span>Scope: <strong>{String(syntheticResult.scopeType || '—')}</strong></span>
                      <span>Source Status: <strong>{String(syntheticResult.sourceStatus || '—')}</strong></span>
                      <span>Persisted: <strong>{String(syntheticResult.resultsPersisted ?? false)}</strong></span>
                    </div>
                    {Boolean(syntheticResult.message) && (
                      <p className="text-sm text-slate-700" data-testid="cadm06-synthetic-message">
                        {String(syntheticResult.message)}
                      </p>
                    )}
                    {Array.isArray(syntheticResult.rows) && syntheticResult.rows.length > 0 && (
                      <div className="max-h-64 overflow-y-auto">
                        <table className="w-full text-left text-xs">
                          <thead>
                            <tr className="border-b border-slate-200 text-slate-500">
                              <th className="py-1.5 pr-3">Record Ref</th>
                              <th className="py-1.5 pr-3">Department</th>
                              <th className="py-1.5 pr-3">Label</th>
                              <th className="py-1.5">Source Status</th>
                            </tr>
                          </thead>
                          <tbody>
                            {(syntheticResult.rows as SyntheticRow[]).map((r) => (
                              <tr key={r.recordRef} className="border-b border-slate-100">
                                <td className="py-1.5 pr-3 font-mono">{r.recordRef}</td>
                                <td className="py-1.5 pr-3">{r.departmentCode}</td>
                                <td className="py-1.5 pr-3">{r.label}</td>
                                <td className="py-1.5">{r.sourceStatus}</td>
                              </tr>
                            ))}
                          </tbody>
                        </table>
                      </div>
                    )}
                  </div>
                )}
              </div>
            )}
          </>
        )}
      </div>
    </div>
  );
}
