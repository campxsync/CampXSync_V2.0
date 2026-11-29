'use client';

import { useEffect, useState } from 'react';
import { RefreshCw, ShieldCheck, UserCog } from 'lucide-react';
import { DeskPageHeader } from '@/components/ui/desk-page-header';
import {
  getIadmDeskMeta,
  IadmBackLink,
  IadmDemoContextStrip,
  IadmDeskShell,
  IadmStatCard,
  iadmDeskSectionClass,
} from '../iadm-desk-chrome';

/**
 * IADM-03 US-031 — governance / ceiling read desk (not on every request path).
 * Stitch merge: identity_governance_1 (KPI grid + policy ledger chrome) +
 * identity_governance_2 (expanded SoD scan emphasis + denser header actions).
 */
export default function GovernanceReadPage() {
  const desk = getIadmDeskMeta('governance');
  const [data, setData] = useState<Record<string, unknown> | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [loading, setLoading] = useState(true);
  const [sodScanNote, setSodScanNote] = useState<string | null>(null);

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
        screenLabel="Identity Governance"
        routeLabel="Route: /platform/identity/governance"
      />
      <IadmBackLink href="/platform/identity" testId="iadm03-governance-back">
        ← Identity &amp; access
      </IadmBackLink>
      <DeskPageHeader
        eyebrow={desk.eyebrow}
        title={desk.title}
        description={desk.description}
        badge="GOVERNANCE LEDGER (DEMO)"
        actions={
          <div className="flex flex-wrap gap-2">
            <button
              type="button"
              className="inline-flex items-center gap-2 rounded-xl border border-cx-line/80 bg-cx-surface px-4 py-2 text-sm font-medium shadow-sm"
              data-testid="iadm03-governance-sync-demo"
            >
              <RefreshCw className="h-4 w-4 text-blue-600" />
              Sync Governance Rules (DEMO)
            </button>
            <button
              type="button"
              className="inline-flex items-center gap-2 rounded-xl border border-cx-line/80 bg-cx-canvas px-4 py-2 text-sm font-medium text-blue-800 shadow-sm"
              data-testid="iadm03-governance-sod-demo"
              onClick={() => setSodScanNote('Synthetic SoD scan complete (DEMO) — 0 conflicts in scope.')}
            >
              <ShieldCheck className="h-4 w-4" />
              Run Synthetic SoD Scan (DEMO)
            </button>
            <button
              type="button"
              className="inline-flex items-center gap-2 rounded-xl bg-gradient-to-r from-blue-700 via-violet-600 to-fuchsia-600 px-4 py-2 text-sm font-semibold text-white shadow-sm"
              data-testid="iadm03-governance-policy-demo"
            >
              <UserCog className="h-4 w-4" />
              Define Governance Policy (DEMO)
            </button>
          </div>
        }
      />

      <section className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4" data-testid="iadm03-governance-kpi-demo">
        <IadmStatCard label="Enforced policies (DEMO)" value={16} note="4 require multi-sig attestation (DEMO)" />
        <IadmStatCard label="SoD rules active (DEMO)" value={42} note="Stitch screen 2 emphasis" />
        <IadmStatCard label="Ceiling breaches blocked (DEMO)" value={0} note="Live snapshot below" />
        <IadmStatCard
          label="Claims cache TTL"
          value={data && typeof data.gatewayIdentityCacheTtlSeconds === 'number' ? data.gatewayIdentityCacheTtlSeconds : '—'}
          note="From live governance API"
        />
      </section>

      {sodScanNote ? (
        <p className="rounded-xl border border-emerald-200 bg-emerald-50 px-3 py-2 text-sm text-emerald-900" data-testid="iadm03-governance-sod-result">
          {sodScanNote}
        </p>
      ) : null}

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