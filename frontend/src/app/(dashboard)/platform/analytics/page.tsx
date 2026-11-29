'use client';

import { useEffect, useState } from 'react';
import { DeskPageHeader } from '@/components/ui/desk-page-header';
import { NoticeBanner } from '@/components/ui/notice-banner';
import {
  PlatformIadmDemoContextStrip,
  PlatformIadmDeskShell,
  getPlatformIadmDeskMeta,
  platformIadmSectionClass,
} from '../platform-iadm-desk-chrome';

type MetricBlock = {
  metricCode?: string;
  status?: string;
  message?: string;
  demoValuesLabel?: string;
  groups?: Array<{ key?: string; count?: number }>;
  withheldGroups?: Array<{ key?: string; reason?: string }>;
  suppressed?: boolean;
};

/**
 * IADM-06 Platform Analytics Desk (US-001, 002, 004, 005, 006, 010, 013).
 * Plain language: Super Admin / System Admin see platform aggregates — never raw rows.
 */
export default function PlatformAnalyticsPage() {
  const [tab, setTab] = useState<'overview' | 'catalogue' | 'comparison' | 'entitlements' | 'trends' | 'export'>('overview');
  const [overview, setOverview] = useState<Record<string, unknown> | null>(null);
  const [catalogue, setCatalogue] = useState<Array<Record<string, unknown>>>([]);
  const [comparison, setComparison] = useState<Record<string, unknown> | null>(null);
  const [entitlements, setEntitlements] = useState<Record<string, unknown> | null>(null);
  const [trends, setTrends] = useState<Record<string, unknown> | null>(null);
  const [exports, setExports] = useState<Array<Record<string, unknown>>>([]);
  const [suppression, setSuppression] = useState<Record<string, unknown> | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [actionMsg, setActionMsg] = useState<string | null>(null);
  const [windowGrain, setWindowGrain] = useState('month');
  const desk = getPlatformIadmDeskMeta('iadm06-platform');

  const load = async () => {
    setLoading(true);
    setError(null);
    try {
      const [o, c, s] = await Promise.all([
        fetch(`/api/platform/analytics?view=overview&window=${encodeURIComponent(windowGrain)}`),
        fetch('/api/platform/analytics?view=catalogue'),
        fetch('/api/platform/analytics?view=suppression'),
      ]);
      const oBody = await o.json();
      const cBody = await c.json();
      const sBody = await s.json();
      if (o.status === 403) {
        setError(oBody.detail || 'You do not have access to this view');
        return;
      }
      if (!o.ok && oBody.emptyState) {
        setOverview(oBody);
      } else if (!o.ok) {
        throw new Error(oBody.detail || 'Overview unavailable');
      } else {
        setOverview(oBody);
      }
      setCatalogue(Array.isArray(cBody.items) ? cBody.items : []);
      setSuppression(sBody);
    } catch (e) {
      setError(e instanceof Error ? e.message : 'Failed to load analytics');
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    void load();
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [windowGrain]);

  const loadTab = async (next: typeof tab) => {
    setTab(next);
    setActionMsg(null);
    if (next === 'comparison') {
      const res = await fetch(`/api/platform/analytics?view=comparison&window=${encodeURIComponent(windowGrain)}`);
      setComparison(await res.json());
    } else if (next === 'entitlements') {
      const res = await fetch('/api/platform/analytics?view=entitlements');
      setEntitlements(await res.json());
    } else if (next === 'trends') {
      const res = await fetch(`/api/platform/analytics?view=trends&window=${encodeURIComponent(windowGrain)}`);
      setTrends(await res.json());
    } else if (next === 'export') {
      const res = await fetch('/api/platform/analytics?view=exports');
      const body = await res.json();
      setExports(Array.isArray(body.items) ? body.items : []);
    }
  };

  const requestExport = async () => {
    setActionMsg(null);
    const res = await fetch('/api/platform/analytics?view=export', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ scopeType: 'PLATFORM', window: windowGrain }),
    });
    const body = await res.json();
    if (!res.ok) {
      setActionMsg(body.detail || 'Export refused');
      return;
    }
    setActionMsg(`Export ${body.status}: ${body.id}`);
    await loadTab('export');
  };

  const setThreshold = async (threshold: number) => {
    const res = await fetch('/api/platform/analytics?view=suppression', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ threshold }),
    });
    const body = await res.json();
    setSuppression(body);
    setActionMsg(`DEMO ONLY threshold set to ${body.threshold}`);
    await load();
  };

  const setOutage = async (flags: Record<string, boolean>) => {
    const res = await fetch('/api/platform/analytics?view=outage', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(flags),
    });
    const body = await res.json();
    setActionMsg(`DEMO ONLY outage flags: ${JSON.stringify(body)}`);
    setError(null);
    await load();
  };

  const retryExport = async (exportId: string) => {
    const res = await fetch(`/api/platform/analytics?view=export-retry&id=${encodeURIComponent(exportId)}`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: '{}',
    });
    const body = await res.json();
    setActionMsg(res.ok ? `Retry ${body.status}: ${body.id}` : body.detail || 'Retry refused');
    await loadTab('export');
  };

  const metricsOf = (payload: Record<string, unknown> | null): Record<string, MetricBlock> => {
    if (!payload || typeof payload.metrics !== 'object' || !payload.metrics) return {};
    return payload.metrics as Record<string, MetricBlock>;
  };

  const renderMetrics = (payload: Record<string, unknown> | null) => {
    const metrics = metricsOf(payload);
    const codes = Object.keys(metrics);
    if (payload?.emptyState) {
      return <p data-testid="iadm06-empty-state">{String(payload.emptyState)}</p>;
    }
    if (codes.length === 0) return <p>No metrics</p>;
    return (
      <div className="space-y-4" data-testid="iadm06-metrics">
        {payload?.demoValuesLabel ? (
          <NoticeBanner kind="demo" data-testid="iadm06-demo-values-label">
            {String(payload.demoValuesLabel)}
          </NoticeBanner>
        ) : null}
        {payload?.policyResolution ? (
          <p data-testid="iadm06-policy-resolution" className="text-sm text-cx-muted">
            Policy: {String((payload.policyResolution as Record<string, unknown>).code)} v
            {String((payload.policyResolution as Record<string, unknown>).versionNo)}
          </p>
        ) : null}
        <p className="text-sm text-cx-muted" data-testid="iadm06-query-time">
          Refresh (query time): {String(payload?.queryTime || '')}
        </p>
        {codes.map((code) => {
          const m = metrics[code];
          return (
            <section key={code} data-testid={`iadm06-metric-${code}`} className="border-b border-cx-line pb-3">
              <h3 className="font-medium">{code}</h3>
              <p className="text-sm">Status: {m.status}</p>
              {m.demoValuesLabel ? <p className="text-sm text-amber-700">{m.demoValuesLabel}</p> : null}
              {m.message ? <p className="text-sm">{m.message}</p> : null}
              <ul className="mt-1 list-disc pl-5 text-sm">
                {(m.groups || []).map((g, i) => (
                  <li key={`${code}-g-${i}`}>
                    {g.key}: {g.count}
                  </li>
                ))}
                {(m.withheldGroups || []).map((g, i) => (
                  <li key={`${code}-w-${i}`} className="list-none">
                    <NoticeBanner
                      kind="withheld"
                      data-testid={`iadm06-withheld-${code}-${i}`}
                      className="text-xs"
                    >
                      {g.key}: WITHHELD ({g.reason})
                    </NoticeBanner>
                  </li>
                ))}
              </ul>
            </section>
          );
        })}
      </div>
    );
  };

  const controls = (
    <>
      <div className="flex flex-wrap gap-2" data-testid="iadm06-tabs">
        {(['overview', 'catalogue', 'comparison', 'entitlements', 'trends', 'export'] as const).map((t) => (
          <button
            key={t}
            type="button"
            data-testid={`iadm06-tab-${t}`}
            className={`rounded px-3 py-1 text-sm ${tab === t ? 'bg-cx-primary text-white' : 'bg-cx-canvas'}`}
            onClick={() => void loadTab(t)}
          >
            {t}
          </button>
        ))}
      </div>

      <div className="flex items-center gap-3">
        <label className="text-sm">
          Time window{' '}
          <select
            data-testid="iadm06-window"
            value={windowGrain}
            onChange={(e) => setWindowGrain(e.target.value)}
            className="rounded border px-2 py-1"
          >
            <option value="day">day</option>
            <option value="month">month</option>
            <option value="quarter">quarter</option>
          </select>
        </label>
        <NoticeBanner kind="demo" data-testid="iadm06-suppression-threshold" className="inline-flex py-1">
          Suppression threshold (DEMO ONLY): {String(suppression?.threshold ?? '—')}
        </NoticeBanner>
        <button type="button" data-testid="iadm06-threshold-low" className="rounded bg-cx-canvas px-2 py-1 text-sm" onClick={() => void setThreshold(1)}>
          Demo low
        </button>
        <button type="button" data-testid="iadm06-threshold-high" className="rounded bg-cx-canvas px-2 py-1 text-sm" onClick={() => void setThreshold(50)}>
          Demo raise
        </button>
      </div>

      <div className="flex flex-wrap gap-2" data-testid="iadm06-fault-controls">
        <NoticeBanner kind="demo" className="inline-flex py-1">
          DEMO ONLY faults:
        </NoticeBanner>
        <button type="button" data-testid="iadm06-fault-policy" className="rounded bg-amber-100 px-2 py-1 text-sm" onClick={() => void setOutage({ iadm05Disabled: true })}>
          Unresolved policy
        </button>
        <button type="button" data-testid="iadm06-fault-source" className="rounded bg-amber-100 px-2 py-1 text-sm" onClick={() => void setOutage({ iadm01Disabled: true })}>
          Source stopped
        </button>
        <button type="button" data-testid="iadm06-fault-audit" className="rounded bg-amber-100 px-2 py-1 text-sm" onClick={() => void setOutage({ auditDisabled: true })}>
          Audit unavailable
        </button>
        <button type="button" data-testid="iadm06-fault-export" className="rounded bg-amber-100 px-2 py-1 text-sm" onClick={() => void setOutage({ exportFailOnce: true })}>
          Fail next export
        </button>
        <button type="button" data-testid="iadm06-fault-clear" className="rounded bg-cx-canvas px-2 py-1 text-sm" onClick={() => void setOutage({ auditDisabled: false, iadm01Disabled: false, iadm04Disabled: false, iadm05Disabled: false, exportFailOnce: false })}>
          Clear faults
        </button>
      </div>

      {actionMsg ? <p data-testid="iadm06-action-msg">{actionMsg}</p> : null}
    </>
  );

  const deskHeader = (
    <>
      <PlatformIadmDemoContextStrip meta={desk} />
      <DeskPageHeader eyebrow={desk.eyebrow} title={desk.title} description={desk.description} badge={desk.badge} />
    </>
  );

  if (loading) {
    return (
      <PlatformIadmDeskShell data-testid="iadm06-platform-desk" className="max-w-5xl p-6">
        {deskHeader}
        {controls}
        <p className="text-sm text-cx-muted">Loading analytics…</p>
      </PlatformIadmDeskShell>
    );
  }

  if (error) {
    return (
      <PlatformIadmDeskShell data-testid="iadm06-platform-desk" className="max-w-5xl p-6">
        {deskHeader}
        {controls}
        <NoticeBanner kind="access-denied" data-testid="iadm06-access-denied">
          {error}
        </NoticeBanner>
      </PlatformIadmDeskShell>
    );
  }

  return (
    <PlatformIadmDeskShell data-testid="iadm06-platform-desk" className="max-w-5xl space-y-6 p-6">
      {deskHeader}
      {controls}

      {tab === 'overview' ? (
        <section data-testid="iadm06-overview" className={platformIadmSectionClass}>
          {renderMetrics(overview)}
        </section>
      ) : null}

      {tab === 'catalogue' ? (
        <section data-testid="iadm06-catalogue" className={platformIadmSectionClass}>
          <h2 className="mb-2 text-lg font-medium">Metric catalogue (read-only)</h2>
          <ul className="space-y-2">
            {catalogue.map((row) => (
              <li key={String(row.metricCode)} data-testid={`iadm06-catalogue-${row.metricCode}`} className="border-b pb-2 text-sm">
                <strong>{String(row.metricCode)}</strong> — {String(row.metricName)}
                <br />
                {String(row.plainDefinition)} · Source {String(row.sourceOwner)} · v{String(row.catalogueVersion)}
                {row.demoLabel ? <span className="text-amber-700"> · {String(row.demoLabel)}</span> : null}
              </li>
            ))}
          </ul>
        </section>
      ) : null}

      {tab === 'comparison' ? (
        <section data-testid="iadm06-comparison" className={platformIadmSectionClass}>
          {renderMetrics(comparison)}
        </section>
      ) : null}

      {tab === 'entitlements' ? (
        <section data-testid="iadm06-entitlements" className={platformIadmSectionClass}>
          {renderMetrics(entitlements)}
        </section>
      ) : null}

      {tab === 'trends' ? (
        <section data-testid="iadm06-trends" className={platformIadmSectionClass}>
          {renderMetrics(trends)}
        </section>
      ) : null}

      {tab === 'export' ? (
        <section data-testid="iadm06-export" className={`${platformIadmSectionClass} space-y-3`}>
          <p>Aggregate Export Review — CSV of currently shown figures; metadata only stored.</p>
          <button
            type="button"
            data-testid="iadm06-export-request"
            className="rounded-[8px] bg-cx-primary px-3 py-2 text-sm font-medium text-white shadow-cx-sm hover:bg-cx-primary-strong"
            onClick={() => void requestExport()}
          >
            Request CSV export
          </button>
          <ul className="space-y-1 text-sm">
            {exports.map((ex) => (
              <li key={String(ex.id)} data-testid={`iadm06-export-row-${ex.id}`} className="flex flex-wrap items-center gap-2">
                <span>
                  {String(ex.id)} · {String(ex.status)} · {String(ex.scopeType)} · policy {String(ex.resolvedPolicyCode)}
                </span>
                {String(ex.status) === 'FAILED' ? (
                  <button
                    type="button"
                    data-testid={`iadm06-export-retry-${ex.id}`}
                    className="rounded bg-cx-line px-2 py-0.5 text-xs"
                    onClick={() => void retryExport(String(ex.id))}
                  >
                    Retry
                  </button>
                ) : null}
              </li>
            ))}
          </ul>
        </section>
      ) : null}
    </PlatformIadmDeskShell>
  );
}
