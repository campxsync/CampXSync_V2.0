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

type Entitlement = {
  entitlementKey?: string;
  limitValue?: number;
  limitUnit?: string;
  enabled?: boolean;
};

type OwnPayload = {
  subscription?: {
    id?: string;
    planCode?: string;
    planName?: string;
    status?: string;
    startDate?: string;
    endDate?: string;
    trialEndsOn?: string;
    statusReason?: string;
  } | null;
  entitlements?: Entitlement[];
  accessAllowed?: boolean;
  reason?: string;
};

/**
 * IADM-04 Institution Subscription Desk (US-014 / US-015).
 */
export default function InstitutionBillingPage() {
  const [data, setData] = useState<OwnPayload | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    let cancelled = false;
    (async () => {
      setLoading(true);
      setError(null);
      try {
        const res = await fetch('/api/institution/billing', { cache: 'no-store' });
        const body = await res.json();
        if (!res.ok) throw new Error(body.detail || 'Subscription unavailable');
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

  const sub = data?.subscription;
  const pending = sub?.status === 'PENDING';
  const desk = getInstitutionIadmDeskMeta('iadm04-institution');

  return (
    <InstitutionIadmDeskShell data-testid="iadm04-institution-desk" className="p-6">
      <InstitutionIadmDemoContextStrip meta={desk} />
      <DeskPageHeader eyebrow={desk.eyebrow} title={desk.title} description={desk.description} badge={desk.badge} />
      <NoticeBanner kind="demo" data-testid="iadm04-inst-demo-banner">
        DEMO ONLY — institute subscription view. Commercial access follows live subscription state.
      </NoticeBanner>

      {loading && <p className="text-sm text-cx-muted">Loading…</p>}
      {error && (
        <p className="text-sm text-red-700" data-testid="iadm04-institution-error">
          {error}
        </p>
      )}

      {!loading && !error && (
        <>
          <section className={`${institutionIadmSectionClass} space-y-2`} data-testid="iadm04-own-subscription">
            {sub ? (
              <dl className="grid grid-cols-2 gap-3 text-sm">
                <dt className="text-cx-muted">Plan</dt>
                <dd>
                  {sub.planName || sub.planCode}
                </dd>
                <dt className="text-cx-muted">Status</dt>
                <dd data-testid="iadm04-own-status">{sub.status}</dd>
                <dt className="text-cx-muted">Start</dt>
                <dd>{sub.startDate || '—'}</dd>
                <dt className="text-cx-muted">Trial / renewal</dt>
                <dd>{sub.trialEndsOn || sub.endDate || '—'}</dd>
              </dl>
            ) : (
              <p className="text-sm text-cx-muted">No current subscription.</p>
            )}
            {pending && (
              <div
                className="space-y-2 rounded border border-amber-200 bg-amber-50 p-3 text-sm text-amber-900"
                data-testid="iadm04-pending-banner"
              >
                <p className="font-medium">Pending payment</p>
                <p>
                  Commercial access is unavailable until payment is confirmed. PENDING subscriptions
                  grant zero entitlements.
                </p>
                <p data-testid="iadm04-pending-pay-path">
                  Way to pay (DEMO): confirm the open invoice through the platform{' '}
                  <strong>DEV payment simulator</strong> on the Super Admin Payment &amp; reconciliation
                  desk. After the simulator settles the invoice, refresh this page — access returns when
                  status is ACTIVE.
                </p>
                <button
                  type="button"
                  className="rounded border border-amber-300 bg-cx-surface px-3 py-1.5 text-xs"
                  data-testid="iadm04-pending-refresh"
                  onClick={() => window.location.reload()}
                >
                  Refresh status after payment
                </button>
              </div>
            )}
            {!sub && (
              <p
                className="rounded border border-amber-200 bg-amber-50 p-3 text-sm text-amber-900"
                data-testid="iadm04-no-subscription-banner"
              >
                No subscription row is attached. Commercial access is denied until a TRIAL or ACTIVE
                subscription exists.
              </p>
            )}
            <p className="text-sm text-cx-muted" data-testid="iadm04-access-flag">
              Commercial access: {data?.accessAllowed ? 'allowed' : 'denied'}
              {data?.reason ? ` (${data.reason})` : ''}
            </p>
          </section>

          <section className={`${institutionIadmSectionClass} space-y-2`} data-testid="iadm04-own-entitlements">
            <h2 className="text-lg font-medium text-cx-ink">Entitlements</h2>
            {(data?.entitlements || []).length === 0 ? (
              <p className="text-sm text-cx-muted">None available for the current state.</p>
            ) : (
              <ul className="space-y-1 text-sm">
                {(data?.entitlements || []).map((e) => (
                  <li key={e.entitlementKey}>
                    {e.entitlementKey} — limit {e.limitValue} {e.limitUnit || ''}
                    {e.enabled === false ? ' (disabled)' : ''}
                  </li>
                ))}
              </ul>
            )}
          </section>

          <InstitutionInvoices />
          <InstitutionUsage />
          <InstitutionPlanChange />
        </>
      )}
    </InstitutionIadmDeskShell>
  );
}

function InstitutionUsage() {
  const [payload, setPayload] = useState<{
    limits?: Array<{ entitlementKey?: string; limitValue?: number; limitUnit?: string }>;
    usage?: Array<{ entitlementKey?: string; used?: number; incomplete?: boolean }>;
    incompleteData?: boolean;
    incompleteNote?: string;
  } | null>(null);
  useEffect(() => {
    (async () => {
      const res = await fetch('/api/institution/billing/usage', { cache: 'no-store' });
      const body = await res.json().catch(() => ({}));
      if (res.ok) setPayload(body);
    })();
  }, []);
  return (
    <section className={`${institutionIadmSectionClass} space-y-2`} data-testid="iadm04-own-usage">
      <h2 className="text-lg font-medium text-cx-ink">Usage vs quota</h2>
      {payload?.incompleteData && (
        <p className="text-sm text-amber-800" data-testid="iadm04-usage-incomplete">
          {payload.incompleteNote || 'Incomplete usage data — values were not invented.'}
        </p>
      )}
      {(payload?.limits || []).length === 0 && (payload?.usage || []).length === 0 ? (
        <p className="text-sm text-cx-muted">No usage recorded for this period.</p>
      ) : (
        <ul className="space-y-1 text-sm" data-testid="iadm04-usage-list">
          {(payload?.limits || []).map((lim) => {
            const used = (payload?.usage || []).find((u) => u.entitlementKey === lim.entitlementKey);
            return (
              <li key={lim.entitlementKey}>
                {lim.entitlementKey}: used {used?.used ?? 0} / limit {lim.limitValue} {lim.limitUnit || ''}
                {used?.incomplete ? ' (incomplete source)' : ''}
              </li>
            );
          })}
        </ul>
      )}
    </section>
  );
}

function InstitutionInvoices() {
  const [items, setItems] = useState<Array<{ id: string; status?: string; amountMinorUnits?: number; currencyCode?: string }>>([]);
  useEffect(() => {
    (async () => {
      const res = await fetch('/api/institution/billing/invoices', { cache: 'no-store' });
      const body = await res.json().catch(() => ({}));
      if (res.ok && Array.isArray(body.items)) setItems(body.items);
    })();
  }, []);
  return (
    <section className={`${institutionIadmSectionClass} space-y-2`} data-testid="iadm04-own-invoices">
      <h2 className="text-lg font-medium text-cx-ink">Invoices</h2>
      {items.length === 0 ? (
        <p className="text-sm text-cx-muted">No invoices yet.</p>
      ) : (
        <ul className="space-y-1 text-sm">
          {items.map((inv) => (
            <li key={inv.id}>
              {inv.id.slice(0, 8)} — {inv.status} — {inv.amountMinorUnits} {inv.currencyCode}
            </li>
          ))}
        </ul>
      )}
    </section>
  );
}

function InstitutionPlanChange() {
  const [msg, setMsg] = useState<string | null>(null);
  const [plans, setPlans] = useState<Array<{ id: string; planCode?: string }>>([]);
  const [planId, setPlanId] = useState('');
  useEffect(() => {
    (async () => {
      // Catalogue for R03 request UI — platform plans view may be denied; use BASIC/STANDARD/PREMIUM ids via own subscription desk fallback list from BFF plans is R01-only.
      // Institution requests by plan UUID entered/selected from a minimal known DEMO set loaded via plan-change GET history or hard-coded fetch to platform is blocked.
      // Load plan ids from own subscription entitlements page is insufficient — call plan-changes list only.
      setPlans([]);
    })();
  }, []);
  return (
    <section className={`${institutionIadmSectionClass} space-y-2`} data-testid="iadm04-plan-change-request">
      <h2 className="text-lg font-medium text-cx-ink">Request plan change</h2>
      <p className="text-sm text-cx-muted">Creates a request only — Super Admin must approve. Not applied directly.</p>
      <label className="block text-sm">
        Requested plan id (UUID)
        <input
          className="mt-1 w-full rounded border border-cx-line px-2 py-1.5 text-sm"
          data-testid="iadm04-plan-change-plan-id"
          value={planId}
          onChange={(e) => setPlanId(e.target.value)}
          placeholder="uuid of ACTIVE plan"
        />
      </label>
      <button
        type="button"
        className="rounded border border-cx-line px-3 py-1.5 text-sm"
        data-testid="iadm04-plan-change-submit"
        onClick={async () => {
          const res = await fetch('/api/institution/billing/plan-changes', {
            method: 'POST',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify({
              requestedPlanId: planId.trim(),
              effectiveOn: new Date().toISOString().slice(0, 10),
              reason: 'Institution desk upgrade/downgrade request',
              idempotencyKey: `inst-pc-${planId.trim()}-${Date.now()}`,
            }),
          });
          const body = await res.json().catch(() => ({}));
          setMsg(res.ok ? `Request ${body.id} ${body.status}` : body.detail || 'failed');
        }}
      >
        Submit request
      </button>
      {msg && (
        <p className="text-sm text-cx-muted" data-testid="iadm04-plan-change-msg">
          {msg}
        </p>
      )}
      {plans.length > 0 && <p className="text-xs">{plans.map((p) => p.planCode).join(', ')}</p>}
    </section>
  );
}
