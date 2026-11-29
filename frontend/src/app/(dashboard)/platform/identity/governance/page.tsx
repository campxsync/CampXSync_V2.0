'use client';

import { useEffect, useState } from 'react';
import { DeskPageHeader } from '@/components/ui/desk-page-header';
import {
  getIadmDeskMeta,
  IadmBackLink,
  IadmDemoContextStrip,
  IadmDeskShell,
  iadmDeskSectionClass,
} from '../iadm-desk-chrome';

/**
 * IADM-03 US-031 — governance / ceiling read desk (not on every request path).
 */
export default function GovernanceReadPage() {
  const desk = getIadmDeskMeta('governance');
  const [data, setData] = useState<Record<string, unknown> | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [loading, setLoading] = useState(true);

  useEffect(() => {
    let cancelled = false;
    (async () => {
      setLoading(true);
      try {
        const res = await fetch('/api/platform/identity/governance');
        const body = await res.json();
        if (!res.ok) {
          throw new Error(body.detail || body.errorCode || 'Governance snapshot unavailable');
        }
        if (!cancelled) setData(body);
      } catch (e) {
        if (!cancelled) setError(e instanceof Error ? e.message : 'Failed to load');
      } finally {
        if (!cancelled) setLoading(false);
      }
    })();
    return () => {
      cancelled = true;
    };
  }, []);

  return (
    <IadmDeskShell className="p-6" data-testid="iadm03-governance-desk">
      <IadmDemoContextStrip
        scope="platform"
        screenLabel="Governance read"
        routeLabel="Route: /platform/identity/governance"
      />
      <IadmBackLink href="/platform/identity" testId="iadm03-governance-back">
        ← Identity &amp; access
      </IadmBackLink>
      <DeskPageHeader eyebrow={desk.eyebrow} title={desk.title} description={desk.description} />

      {loading ? <p className="text-cx-muted">Loading snapshot…</p> : null}
      {error ? (
        <p
          className="rounded-xl border border-red-200 bg-red-50 px-3 py-2 text-sm text-red-800"
          data-testid="iadm03-governance-error"
        >
          {error}
        </p>
      ) : null}
      {data ? (
        <pre
          className={`${iadmDeskSectionClass} overflow-auto p-4 text-xs text-cx-ink`}
          data-testid="iadm03-governance-snapshot"
        >
          {JSON.stringify(data, null, 2)}
        </pre>
      ) : null}
    </IadmDeskShell>
  );
}