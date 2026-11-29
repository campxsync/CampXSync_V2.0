'use client';

import { useEffect, useState } from 'react';
import { DeskPageHeader } from '@/components/ui/desk-page-header';
import { NoticeBanner } from '@/components/ui/notice-banner';
import {
  PlatformIadmDemoContextStrip,
  PlatformIadmDeskShell,
  getPlatformIadmDeskMeta,
  platformIadmSectionClass,
} from '../../platform-iadm-desk-chrome';

/**
 * IADM-06 Auditor (R28) read-only analytics desk (US-008).
 */
export default function PlatformAnalyticsAuditPage() {
  const desk = getPlatformIadmDeskMeta('iadm06-platform-audit');
  const [overview, setOverview] = useState<Record<string, unknown> | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [denyMsg, setDenyMsg] = useState<string | null>(null);

  useEffect(() => {
    void (async () => {
      try {
        const res = await fetch('/api/platform/analytics?view=overview');
        const body = await res.json();
        if (!res.ok) {
          setError(body.detail || 'Unavailable');
          return;
        }
        setOverview(body);
      } catch (e) {
        setError(e instanceof Error ? e.message : 'Failed');
      }
    })();
  }, []);

  const tryExport = async () => {
    const res = await fetch('/api/platform/analytics?view=export', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ scopeType: 'PLATFORM' }),
    });
    const body = await res.json();
    setDenyMsg(`${res.status} ${body.detail || body.errorCode || ''}`);
  };

  return (
    <PlatformIadmDeskShell data-testid="iadm06-auditor-desk" className="max-w-4xl p-6">
      <PlatformIadmDemoContextStrip meta={desk} />
      <DeskPageHeader eyebrow={desk.eyebrow} title={desk.title} description={desk.description} badge={desk.badge} />
      <NoticeBanner kind="demo" data-testid="iadm06-auditor-demo-banner">
        DEMO ONLY — Auditor may inspect aggregates; export and manage are denied.
      </NoticeBanner>
      {error ? (
        <NoticeBanner kind="access-denied" data-testid="iadm06-access-denied">
          {error}
        </NoticeBanner>
      ) : null}
      {overview ? (
        <section data-testid="iadm06-overview" className={platformIadmSectionClass}>
          <p data-testid="iadm06-query-time" className="text-sm text-cx-muted">
            Query time: {String(overview.queryTime || '')}
          </p>
          <pre className="mt-2 overflow-auto rounded-xl border border-cx-line bg-cx-canvas p-3 text-xs">
            {JSON.stringify(overview.metrics, null, 2)}
          </pre>
        </section>
      ) : null}
      <button
        type="button"
        data-testid="iadm06-auditor-export-attempt"
        className="rounded-xl border border-cx-line bg-cx-canvas px-3 py-2 text-sm hover:bg-cx-surface"
        onClick={() => void tryExport()}
      >
        Attempt export (must fail)
      </button>
      {denyMsg ? (
        <p data-testid="iadm06-auditor-export-denied" className="text-sm text-cx-muted">
          {denyMsg}
        </p>
      ) : null}
    </PlatformIadmDeskShell>
  );
}