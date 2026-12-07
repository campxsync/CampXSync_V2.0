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
  canStartCourseImport?: boolean;
  items?: CatalogueItem[];
}

interface CatalogueItem {
  code?: string;
  title?: string;
  canStart?: boolean;
  startDeniedReason?: string;
  binaryDisabledReason?: string;
  maxRows?: number;
  maxBodyBytes?: number;
  requiredColumns?: string[];
  draftNote?: string;
  initialState?: string;
  partialSuccess?: boolean;
}

export default function CollegeIntegrationsPage() {
  const [activeTab, setActiveTab] = useState<TabKey>('overview');
  const [loading, setLoading] = useState(true);
  const [errorMsg, setErrorMsg] = useState<string | null>(null);
  const [overview, setOverview] = useState<OverviewData | null>(null);
  const [catalogueItems, setCatalogueItems] = useState<CatalogueItem[]>([]);
  const [catalogueMessage, setCatalogueMessage] = useState<string>('');
  const [catalogueCount, setCatalogueCount] = useState(0);
  const [historyMessage, setHistoryMessage] = useState<string>('');
  const [historyItems, setHistoryItems] = useState<Record<string, unknown>[]>([]);
  const [exportReason, setExportReason] = useState<string>('');
  const [fixtureItems, setFixtureItems] = useState<Record<string, unknown>[]>([]);
  const [fixtureBanner, setFixtureBanner] = useState<string>('');
  const [actionMsg, setActionMsg] = useState<string | null>(null);
  const [csvText, setCsvText] = useState('');
  const [parsedRows, setParsedRows] = useState<Record<string, unknown>[] | null>(null);
  const [validateResult, setValidateResult] = useState<Record<string, unknown> | null>(null);
  const [commitResult, setCommitResult] = useState<Record<string, unknown> | null>(null);
  const [submissionId, setSubmissionId] = useState<string | null>(null);
  const [idempotencyKey, setIdempotencyKey] = useState<string | null>(null);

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
      setCatalogueItems(Array.isArray(catBody.items) ? catBody.items : []);
      {
        const items = Array.isArray(histBody.items) ? histBody.items : [];
        setHistoryItems(items);
        setHistoryMessage(items.length > 0 ? '' : String(histBody.message || ''));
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

  async function postCourse(action: string, payload: Record<string, unknown>) {
    const res = await fetch('/api/college/integrations', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ action, payload }),
    });
    const body = await res.json().catch(() => ({}));
    const retryAfter = res.headers.get('Retry-After');
    return { ok: res.ok, status: res.status, body, retryAfter };
  }

  async function runIntakeCheck() {
    setActionMsg(null);
    setValidateResult(null);
    setCommitResult(null);
    const r = await postCourse('course-import-intake', { csvText });
    if (!r.ok) {
      setActionMsg(r.body.message || 'Intake check failed.');
      setParsedRows(null);
      return;
    }
    setParsedRows(Array.isArray(r.body.rows) ? r.body.rows : []);
    setActionMsg(`Intake-checked ${r.body.rowCount} row(s). This is not Course Management acceptance yet.`);
  }

  async function runValidate() {
    setActionMsg(null);
    const r = await postCourse('course-import-validate', {
      csvText,
      rows: parsedRows || undefined,
    });
    if (r.status === 429) {
      setActionMsg(`Too many requests — try again in ${r.retryAfter || 'a few'} seconds.`);
      return;
    }
    if (!r.ok) {
      setActionMsg(r.body.message || 'Validation failed.');
      return;
    }
    setValidateResult(r.body.destination || r.body);
    setActionMsg('Course Management (ACD-01) returned per-row validate results.');
  }

  async function runCommit() {
    setActionMsg(null);
    const sid = submissionId || crypto.randomUUID();
    setSubmissionId(sid);
    const r = await postCourse('course-import-commit', {
      csvText,
      rows: parsedRows || undefined,
      confirmed: true,
      submissionId: sid,
      idempotencyKey: idempotencyKey || undefined,
    });
    if (r.status === 429) {
      setActionMsg(`Too many requests — try again in ${r.retryAfter || 'a few'} seconds.`);
      return;
    }
    if (!r.ok) {
      setActionMsg(r.body.message || 'Commit failed.');
      return;
    }
    if (r.body.idempotencyKey) setIdempotencyKey(String(r.body.idempotencyKey));
    setCommitResult(r.body.destination || r.body);
    setActionMsg(
      String(r.body.draftNote ||
        'Imported courses are drafts and still follow Course Management approval. Commit is partial success.')
    );
    await loadAll();
  }

  const courseItem = catalogueItems.find((i) => i.code === 'ACD01_COURSE_CATALOGUE_IMPORT');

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
          Integration &amp; Data Sync (CADM-08) — course catalogue import into Course Management.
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
            <section data-testid="cadm08-catalogue" className="space-y-4">
              <p data-testid="cadm08-catalogue-message">
                {catalogueMessage ||
                  (catalogueCount === 0
                    ? 'No integrations are currently available for this college.'
                    : 'Real integrations available for this college.')}
              </p>
              <p className="text-sm text-slate-500" data-testid="cadm08-catalogue-count">
                Items: {catalogueCount}
              </p>

              {courseItem && (
                <div
                  data-testid="cadm08-course-import-card"
                  className="space-y-3 border border-slate-200 p-4"
                >
                  <h2 className="text-lg font-medium" data-testid="cadm08-course-import-title">
                    {courseItem.title}
                  </h2>
                  <p className="text-sm text-slate-600" data-testid="cadm08-course-import-limits">
                    Max {courseItem.maxRows} rows / {courseItem.maxBodyBytes} bytes per request (Course
                    Management contract). Columns: {(courseItem.requiredColumns || []).join(', ')}.
                  </p>
                  <p className="text-sm text-slate-600" data-testid="cadm08-course-import-binary-note">
                    {courseItem.binaryDisabledReason}
                  </p>

                  {!courseItem.canStart && (
                    <p
                      data-testid="cadm08-course-import-denied-reason"
                      className="rounded border border-amber-200 bg-amber-50 px-3 py-2 text-amber-900"
                    >
                      {courseItem.startDeniedReason ||
                        'Starting this import needs course-write permission, which your role does not have.'}
                    </p>
                  )}

                  {courseItem.canStart && (
                    <div className="space-y-3" data-testid="cadm08-course-import-actions">
                      <label className="block text-sm font-medium text-slate-800">
                        CSV text (UTF-8)
                        <textarea
                          data-testid="cadm08-course-import-csv"
                          className="mt-1 w-full border border-slate-300 p-2 font-mono text-xs"
                          rows={8}
                          value={csvText}
                          onChange={(e) => setCsvText(e.target.value)}
                          placeholder={
                            'courseCode,courseName,departmentId,totalCredits\nCS901,Sample,00000000-0000-0000-0000-000000000001,3'
                          }
                        />
                      </label>
                      <input
                        data-testid="cadm08-course-import-file"
                        type="file"
                        accept=".csv,text/csv,text/plain"
                        onChange={async (e) => {
                          const f = e.target.files?.[0];
                          if (!f) return;
                          setCsvText(await f.text());
                        }}
                      />
                      <div className="flex flex-wrap gap-2">
                        <button
                          type="button"
                          data-testid="cadm08-course-import-intake"
                          className="rounded bg-slate-700 px-3 py-1.5 text-sm text-white"
                          onClick={runIntakeCheck}
                        >
                          Check CSV intake
                        </button>
                        <button
                          type="button"
                          data-testid="cadm08-course-import-validate"
                          className="rounded bg-slate-800 px-3 py-1.5 text-sm text-white"
                          onClick={runValidate}
                          disabled={!csvText}
                        >
                          Validate with Course Management
                        </button>
                        <button
                          type="button"
                          data-testid="cadm08-course-import-commit"
                          className="rounded bg-slate-900 px-3 py-1.5 text-sm text-white"
                          onClick={runCommit}
                          disabled={!validateResult}
                        >
                          Confirm and commit
                        </button>
                      </div>
                      <p className="text-sm text-slate-600" data-testid="cadm08-course-import-draft-note">
                        Imported courses are drafts and still follow Course Management approval. Commit is
                        partial success.
                      </p>
                    </div>
                  )}

                  {validateResult && (
                    <pre
                      data-testid="cadm08-course-import-validate-result"
                      className="overflow-auto bg-slate-50 p-2 text-xs"
                    >
                      {JSON.stringify(validateResult, null, 2)}
                    </pre>
                  )}
                  {commitResult && (
                    <pre
                      data-testid="cadm08-course-import-commit-result"
                      className="overflow-auto bg-slate-50 p-2 text-xs"
                    >
                      {JSON.stringify(commitResult, null, 2)}
                    </pre>
                  )}
                </div>
              )}

              {actionMsg && (
                <p data-testid="cadm08-action-msg" className="text-sm text-slate-700">
                  {actionMsg}
                </p>
              )}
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
                </>
              )}
            </section>
          )}
        </>
      )}
    </main>
  );
}
