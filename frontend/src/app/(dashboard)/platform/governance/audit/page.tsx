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
 * IADM-05 Auditor (R28) evidence desk (US-012) — read-only governance evidence.
 */
export default function GovernanceAuditPage() {
  const desk = getPlatformIadmDeskMeta('iadm05-platform-audit');
  const [policies, setPolicies] = useState<unknown[]>([]);
  const [requests, setRequests] = useState<unknown[]>([]);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    void (async () => {
      try {
        const [pRes, rRes] = await Promise.all([
          fetch('/api/platform/governance?view=policies&status=PUBLISHED'),
          fetch('/api/platform/governance?view=requests'),
        ]);
        const pBody = await pRes.json();
        const rBody = await rRes.json();
        if (!pRes.ok) throw new Error(pBody.detail || 'Forbidden');
        setPolicies(Array.isArray(pBody.items) ? pBody.items : []);
        setRequests(Array.isArray(rBody.items) ? rBody.items : []);
      } catch (e) {
        setError(e instanceof Error ? e.message : 'Failed');
      }
    })();
  }, []);

  return (
    <PlatformIadmDeskShell data-testid="iadm05-auditor-desk" className="max-w-4xl p-6">
      <PlatformIadmDemoContextStrip meta={desk} />
      <DeskPageHeader eyebrow={desk.eyebrow} title={desk.title} description={desk.description} badge={desk.badge} />
      <NoticeBanner kind="demo" data-testid="iadm05-auditor-demo-banner">
        DEMO ONLY — Auditor (R28) read-only view. No write or audit-administration controls.
      </NoticeBanner>
      {error && (
        <p data-testid="iadm05-auditor-error" className="text-sm text-red-700">
          {error}
        </p>
      )}
      <section data-testid="iadm05-auditor-policies" className={platformIadmSectionClass}>
        <h2 className="font-medium text-cx-ink">Published policies</h2>
        <pre className="mt-2 overflow-auto rounded-xl border border-cx-line bg-cx-canvas p-3 text-xs">
          {JSON.stringify(policies, null, 2)}
        </pre>
      </section>
      <section data-testid="iadm05-auditor-requests" className={platformIadmSectionClass}>
        <h2 className="font-medium text-cx-ink">Governance request references</h2>
        <pre className="mt-2 overflow-auto rounded-xl border border-cx-line bg-cx-canvas p-3 text-xs">
          {JSON.stringify(requests, null, 2)}
        </pre>
      </section>
    </PlatformIadmDeskShell>
  );
}