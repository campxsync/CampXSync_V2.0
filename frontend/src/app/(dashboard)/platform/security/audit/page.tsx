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

type Row = Record<string, unknown>;

/**
 * IADM-07 Auditor (R28) read-only evidence list.
 */
export default function PlatformSecurityAuditPage() {
  const desk = getPlatformIadmDeskMeta('iadm07-platform-audit');
  const [items, setItems] = useState<Row[]>([]);
  const [error, setError] = useState<string | null>(null);
  const [denyMsg, setDenyMsg] = useState<string | null>(null);

  useEffect(() => {
    void (async () => {
      try {
        const res = await fetch('/api/platform/security?view=audit&limit=50');
        const body = await res.json();
        if (!res.ok) {
          setError(body.detail || 'Unavailable');
          return;
        }
        setItems(Array.isArray(body.items) ? body.items : []);
      } catch (e) {
        setError(e instanceof Error ? e.message : 'Failed');
      }
    })();
  }, []);

  const tryExport = async () => {
    const res = await fetch('/api/platform/security?view=propose-standard', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ code: 'AUDIT-ATTEMPT', title: 'blocked' }),
    });
    const body = await res.json();
    setDenyMsg(`${res.status} ${body.detail || body.errorCode || ''}`);
  };

  return (
    <PlatformIadmDeskShell data-testid="iadm07-auditor-desk" className="max-w-4xl p-6">
      <PlatformIadmDemoContextStrip meta={desk} />
      <DeskPageHeader eyebrow={desk.eyebrow} title={desk.title} description={desk.description} badge={desk.badge} />
      <NoticeBanner kind="demo" data-testid="iadm07-auditor-demo-banner">
        DEMO ONLY — Auditor may inspect IADM07_% audit rows; mutations are denied.
      </NoticeBanner>
      {error ? (
        <NoticeBanner kind="access-denied" data-testid="iadm07-access-denied">
          {error}
        </NoticeBanner>
      ) : null}
      <section data-testid="iadm07-audit-list" className={`${platformIadmSectionClass} space-y-1 text-sm`}>
        {items.map((row) => (
          <div key={String(row.id)} data-testid={`iadm07-audit-row-${row.action}`} className="border-b border-cx-line py-1">
            {String(row.action)} · {String(row.eventTime ?? '')} · tenant {String(row.tenantId ?? '—')}
          </div>
        ))}
        {items.length === 0 && !error ? (
          <p data-testid="iadm07-audit-empty" className="text-cx-muted">
            No audit rows
          </p>
        ) : null}
      </section>
      <button
        type="button"
        data-testid="iadm07-auditor-export-attempt"
        className="rounded-xl border border-cx-line bg-cx-canvas px-3 py-2 text-sm"
        onClick={() => void tryExport()}
      >
        Attempt mutation (must 403)
      </button>
      {denyMsg ? (
        <p data-testid="iadm07-auditor-export-denied" className="text-sm text-cx-muted">
          {denyMsg}
        </p>
      ) : null}
    </PlatformIadmDeskShell>
  );
}