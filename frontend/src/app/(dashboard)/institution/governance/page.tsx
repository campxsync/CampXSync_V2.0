'use client';

import { useEffect, useState } from 'react';
import { DeskPageHeader } from '@/components/ui/desk-page-header';
import { NoticeBanner } from '@/components/ui/notice-banner';
import {
  InstitutionIadmDemoContextStrip,
  InstitutionIadmDeskShell,
  getInstitutionIadmDeskMeta,
  institutionIadmSectionClass,
} from '../institution-iadm-desk-chrome';

/**
 * IADM-05 Institution Admin adherence desk (US-010) — view-only (G-16).
 */
export default function InstitutionGovernancePage() {
  const desk = getInstitutionIadmDeskMeta('iadm05-institution');
  const [data, setData] = useState<Record<string, unknown> | null>(null);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    void (async () => {
      try {
        const res = await fetch('/api/institution/governance');
        const body = await res.json();
        if (!res.ok) throw new Error(body.detail || 'Unavailable');
        setData(body);
      } catch (e) {
        setError(e instanceof Error ? e.message : 'Failed');
      }
    })();
  }, []);

  const policies = Array.isArray(data?.applicablePolicies) ? (data!.applicablePolicies as unknown[]) : [];
  const requests = Array.isArray(data?.ownRequests) ? (data!.ownRequests as unknown[]) : [];

  return (
    <InstitutionIadmDeskShell data-testid="iadm05-institution-desk" className="max-w-4xl p-6">
      <InstitutionIadmDemoContextStrip meta={desk} />
      <DeskPageHeader eyebrow={desk.eyebrow} title={desk.title} description={desk.description} badge={desk.badge} />
      <NoticeBanner kind="demo" data-testid="iadm05-inst-demo-banner">
        DEMO ONLY — view-only adherence desk. No write controls (G-16).
      </NoticeBanner>
      {error && (
        <p data-testid="iadm05-institution-error" className="text-sm text-red-700">
          {error}
        </p>
      )}
      <section data-testid="iadm05-adherence-policies" className={institutionIadmSectionClass}>
        <h2 className="font-medium text-cx-ink">Applicable published policies</h2>
        <ul className="mt-2 divide-y divide-cx-line rounded-xl border border-cx-line">
          {policies.map((p, i) => {
            const row = p as Record<string, unknown>;
            return (
              <li key={String(row.policyId || i)} className="p-3 text-sm text-cx-ink">
                {String(row.code)} · {String(row.policyType)} · v{String(row.versionNo)} · {String(row.demoLabel)}
              </li>
            );
          })}
        </ul>
      </section>
      <section data-testid="iadm05-adherence-requests" className={institutionIadmSectionClass}>
        <h2 className="font-medium text-cx-ink">Own institute governance requests</h2>
        <ul className="mt-2 divide-y divide-cx-line rounded-xl border border-cx-line">
          {requests.map((r, i) => {
            const row = r as Record<string, unknown>;
            return (
              <li key={String(row.requestId || i)} className="p-3 text-sm text-cx-ink">
                {String(row.requestType)} · {String(row.status)} · {String(row.correlationId)}
              </li>
            );
          })}
          {requests.length === 0 && (
            <li className="p-3 text-sm text-cx-muted">None yet</li>
          )}
        </ul>
      </section>
      <p data-testid="iadm05-adherence-readonly" className="text-xs text-cx-muted">
        mode={String(data?.mode || 'VIEW_ONLY')} · writeControls=false
      </p>
    </InstitutionIadmDeskShell>
  );
}