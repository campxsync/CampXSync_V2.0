'use client';

import React, { useCallback, useEffect, useState } from 'react';

type TabKey = 'overview' | 'catalogue' | 'export' | 'history' | 'fixture';

interface OverviewData {
  message?: string;
  realCatalogueCount?: number;
  syntheticFixtureEnabled?: boolean;
  exportEnabled?: boolean;
  exportDisabledReason?: string;
  realFlowsEnabled?: boolean;
  historySaveEnabled?: boolean;
  roleCode?: string;
  collegeId?: string;
}

export default function CollegeIntegrationsPage() {
  const [activeTab, setActiveTab] = useState<TabKey>('overview');
  const [loading, setLoading] = useState(true);
  const [errorMsg, setErrorMsg] = useState<string | null>(null);
  const [overview, setOverview] = useState<OverviewData | null>(null);
  const [catalogueMessage, setCatalogueMessage] = useState<string>('');
  const [catalogueCount, setCatalogueCount] = useState(0);
  const [historyMessage, setHistoryMessage] = useState<string>('');
  const [historyItems, setHistoryItems] = useState<Record<string, unknown>[]>([]);
  const [exportReason, setExportReason] = useState<string>('');
  const [fixtureItems, setFixtureItems] = useState<Record<string, unknown>[]>([]);
  const [fixtureBanner, setFixtureBanner] = useState<string>('');
  const [actionMsg, setActionMsg] = useState<string | null>(null);

  const loadAll = useCallback(async () => {
    setLoading(true);
    setErrorMsg(null);
    try {
      const ovRes = await fetch('/api/college/integrations?view=overview', { cache: 'no-store' });
      const ovBody = await ovRes.json().catch(() => ({}));
      if (!ovRes.ok) {
        setErrorMsg(ovBody.message || 'Access denied or integration service unavailable.');
        setOverview(null);
        setLoading(false);
        return;
      }
      setOverview(ovBody);

      const [catRes, histRes, expRes] = await Promise.all([
        fetch('/api/college/integrations?view=catalogue', { cache: 'no-store' }),
        fetch('/api/college/integrations?view=history', { cache: 'no-store' }),
        fetch('/api/college/integrations?view=export-status', { cache: 'no-store' }),
      ]);
      const catBody = await catRes.json().catch(() => ({}));
      const histBody = await histRes.json().catch(() => ({}));
      const expBody = await expRes.json().catch(() => ({}));

      setCatalogueMessage(String(catBody.message || ''));
      setCatalogueCount(Number(catBody.totalItems || 0));
      {
        const items = Array.isArray(histBody.items) ? histBody.items : [];
        setHistoryItems(items);
        setHistoryMessage(
          items.length > 0 ? '' : String(histBody.message || '')
        );
      }
      setExportReason(String(expBody.reason || ovBody.exportDisabledReason || ''));

      if (ovBody.syntheticFixtureEnabled) {
        const fixRes = await fetch('/api/college/integrations?view=fixture-catalogue', {
          cache: 'no-store',
        });
        const fixBody = await fixRes.json().catch(() => ({}));
        setFixtureItems(Array.isArray(fixBody.items) ? fixBody.items : []);
        setFixtureBanner(String(fixBody.banner || ''));
      }
    } catch {
      setErrorMsg('Unable to reach College Integrations service.');
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    loadAll();
  }, [loadAll]);

  async function runFixtureImport() {
    setActionMsg(null);
    const res = await fetch('/api/college/integrations', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({
        action: 'fixture-import',
        payload: { contractCode: 'CADM08_TEST_SYNTHETIC_IMPORT_REQUEST' },
      }),
    });
    const body = await res.json().catch(() => ({}));
    if (!res.ok) {
      setActionMsg(body.message || 'Fixture import was refused.');
      return;
    }
    setActionMsg(
      `Fixture destination accepted (operation ${body.operationId || 'n/a'}; correlation ${body.correlationId || 'n/a'}).`
    );
    await loadAll();
  }

  return (
    <main
      className="mx-auto max-w-5xl px-6 py-8"
      data-testid="cadm08-integrations-page"
      style={{ minHeight: '100vh' }}
    >
      <header className="mb-6">
        <p className="text-sm uppercase tracking-wide text-slate-500" data-testid="cadm08-module-label">
          College Administration
        </p>
        <h1 className="text-3xl font-semibold text-slate-900" data-testid="cadm08-page-title">
          College Integrations
        </h1>
        <p className="mt-2 text-slate-600" data-testid="cadm08-page-subtitle">
          Integration &amp; Data Sync (CADM-08) — empty real catalogue with guarded intake.
        </p>
      </header>

      {loading && (
        <p data-testid="cadm08-loading" className="text-slate-600">
          Loading integrations…
        </p>
      )}
      {errorMsg && (
        <div
          data-testid="cadm08-error"
          className="rounded border border-red-200 bg-red-50 px-4 py-3 text-red-800"
          role="alert"
        >
          {errorMsg}
        </div>
      )}

      {!loading && !errorMsg && overview && (
        <>
          <nav className="mb-4 flex flex-wrap gap-2" data-testid="cadm08-tabs">
            {(
              [
                ['overview', 'Overview'],
                ['catalogue', 'Catalogue'],
                ['export', 'Export'],
                ['history', 'History'],
                ['fixture', 'Test fixture'],
              ] as [TabKey, string][]
            ).map(([key, label]) => (
              <button
                key={key}
                type="button"
                data-testid={`cadm08-tab-${key}`}
                className={`rounded px-3 py-1.5 text-sm ${
                  activeTab === key ? 'bg-slate-900 text-white' : 'bg-slate-100 text-slate-800'
                }`}
                onClick={() => setActiveTab(key)}
              >
                {label}
              </button>
            ))}
          </nav>

          {activeTab === 'overview' && (
            <section data-testid="cadm08-overview" className="space-y-3">
              <p data-testid="cadm08-overview-message">{overview.message}</p>
              <dl className="grid grid-cols-2 gap-3 text-sm">
                <div>
                  <dt className="text-slate-500">Role</dt>
                  <dd data-testid="cadm08-role">{overview.roleCode || '—'}</dd>
                </div>
                <div>
                  <dt className="text-slate-500">Real catalogue count</dt>
                  <dd data-testid="cadm08-real-count">{overview.realCatalogueCount ?? 0}</dd>
                </div>
                <div>
                  <dt className="text-slate-500">History saving</dt>
                  <dd data-testid="cadm08-history-flag">
                    {overview.historySaveEnabled ? 'On' : 'Off (default)'}
                  </dd>
                </div>
                <div>
                  <dt className="text-slate-500">Real flows</dt>
                  <dd data-testid="cadm08-real-flows-flag">
                    {overview.realFlowsEnabled ? 'On' : 'Off (default)'}
                  </dd>
                </div>
              </dl>
            </section>
          )}

          {activeTab === 'catalogue' && (
            <section data-testid="cadm08-catalogue" className="space-y-2">
              <p data-testid="cadm08-catalogue-message">
                {catalogueMessage || 'No integrations are currently available for this college.'}
              </p>
              <p className="text-sm text-slate-500" data-testid="cadm08-catalogue-count">
                Items: {catalogueCount}
              </p>
            </section>
          )}

          {activeTab === 'export' && (
            <section data-testid="cadm08-export" className="space-y-2">
              <p data-testid="cadm08-export-status">Export is disabled.</p>
              <p className="text-sm text-slate-600" data-testid="cadm08-export-reason">
                {exportReason}
              </p>
            </section>
          )}

          {activeTab === 'history' && (
            <section data-testid="cadm08-history" className="space-y-2">
              <p data-testid="cadm08-history-message">
                {historyMessage || 'No saved integration history is available for this college.'}
              </p>
              <ul data-testid="cadm08-history-list" className="text-sm text-slate-700">
                {historyItems.map((item, idx) => (
                  <li key={String(item.operationId || idx)}>
                    {String(item.operationKind || 'OP')} · {String(item.outcome || '')} ·{' '}
                    {String(item.correlationId || '')}
                  </li>
                ))}
              </ul>
            </section>
          )}

          {activeTab === 'fixture' && (
            <section data-testid="cadm08-fixture" className="space-y-3">
              {!overview.syntheticFixtureEnabled && (
                <p data-testid="cadm08-fixture-disabled">
                  Synthetic fixtures require the non-production test profile (CAMPX_CADM08_TEST_FIXTURE).
                </p>
              )}
              {overview.syntheticFixtureEnabled && (
                <>
                  <p data-testid="cadm08-fixture-banner" className="text-amber-800">
                    {fixtureBanner}
                  </p>
                  <ul data-testid="cadm08-fixture-list" className="text-sm">
                    {fixtureItems.map((item) => (
                      <li key={String(item.code)}>{String(item.code)}</li>
                    ))}
                  </ul>
                  <button
                    type="button"
                    data-testid="cadm08-fixture-import"
                    className="rounded bg-slate-900 px-3 py-1.5 text-sm text-white"
                    onClick={runFixtureImport}
                  >
                    Submit fixture import
                  </button>
                  {actionMsg && (
                    <p data-testid="cadm08-action-msg" className="text-sm text-slate-700">
                      {actionMsg}
                    </p>
                  )}
                </>
              )}
            </section>
          )}
        </>
      )}
    </main>
  );
}
