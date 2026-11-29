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
 * IADM-04 Auditor billing evidence desk (US-036) — read-only.
 */
export default function PlatformBillingAuditPage() {
  const desk = getPlatformIadmDeskMeta('iadm04-platform-audit');
  const [payload, setPayload] = useState<{
    invoices?: Array<{ id: string; status?: string; internalRef?: string; amountMinorUnits?: number }>;
    subscriptionHistory?: Array<{ subscriptionId?: string; fromStatus?: string; toStatus?: string; reason?: string }>;
    readOnly?: boolean;
  } | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [denyMsg, setDenyMsg] = useState<string | null>(null);

  useEffect(() => {
    (async () => {
      const res = await fetch('/api/platform/billing?view=audit-evidence');
      const body = await res.json().catch(() => ({}));
      if (!res.ok) {
        setError(body.detail || 'Evidence unavailable');
        return;
      }
      setPayload(body);
    })();
  }, []);

  return (
    <PlatformIadmDeskShell data-testid="iadm04-audit-evidence-desk" className="max-w-4xl p-6">
      <PlatformIadmDemoContextStrip meta={desk} />
      <DeskPageHeader
        eyebrow={desk.eyebrow}
        title={desk.title}
        description={desk.description}
        badge={desk.badge}
        titleTestId="iadm04-audit-title"
      />
      <NoticeBanner kind="demo" data-testid="iadm04-audit-demo-banner">
        DEMO ONLY — read-only billing evidence. Mutation controls are absent on this desk.
      </NoticeBanner>
      {error && (
        <p className="text-sm text-red-700" data-testid="iadm04-audit-error">
          {error}
        </p>
      )}
      <section className={`${platformIadmSectionClass} space-y-2`} data-testid="iadm04-audit-invoices">
        <h2 className="text-lg font-medium text-cx-ink">Invoices</h2>
        <ul className="space-y-1 text-sm text-cx-ink">
          {(payload?.invoices || []).slice(0, 20).map((inv) => (
            <li key={inv.id}>
              {inv.internalRef || inv.id.slice(0, 8)} — {inv.status} — {inv.amountMinorUnits}
            </li>
          ))}
        </ul>
      </section>
      <section className={`${platformIadmSectionClass} space-y-2`} data-testid="iadm04-audit-history">
        <h2 className="text-lg font-medium text-cx-ink">Subscription history</h2>
        <ul className="space-y-1 text-sm text-cx-ink">
          {(payload?.subscriptionHistory || []).slice(0, 20).map((h, i) => (
            <li key={`${h.subscriptionId}-${i}`}>
              {h.subscriptionId?.slice(0, 8)} {h.fromStatus}→{h.toStatus} ({h.reason})
            </li>
          ))}
        </ul>
      </section>
      <section className={`${platformIadmSectionClass} space-y-2`}>
        <p className="text-sm text-cx-muted">Mutation controls are absent on this desk.</p>
        <button
          type="button"
          className="rounded-xl border border-cx-line bg-cx-canvas px-3 py-1.5 text-sm hover:bg-cx-surface"
          data-testid="iadm04-audit-mutation-probe"
          onClick={async () => {
            const res = await fetch('/api/platform/billing?view=invoices', {
              method: 'POST',
              headers: { 'Content-Type': 'application/json' },
              body: JSON.stringify({ subscriptionId: '00000000-0000-0000-0000-000000000000' }),
            });
            const body = await res.json().catch(() => ({}));
            setDenyMsg(res.ok ? 'UNEXPECTED_ALLOW' : body.detail || `denied (${res.status})`);
          }}
        >
          Probe mutation (expect deny)
        </button>
        {denyMsg && (
          <p className="text-sm text-cx-muted" data-testid="iadm04-audit-deny-msg">
            {denyMsg}
          </p>
        )}
      </section>
    </PlatformIadmDeskShell>
  );
}