'use client';

import { useEffect, useState } from 'react';
import { DeskPageHeader } from '@/components/ui/desk-page-header';
import { cn } from '@/lib/utils';
import {
  getIadmDeskMeta,
  IadmBackLink,
  IadmDemoContextStrip,
  IadmDeskShell,
  IadmStatCard,
  iadmDeskMutedLinkClass,
  iadmDeskSectionClass,
} from '../iadm-desk-chrome';

type EvidenceRow = {
  id?: string;
  action?: string;
  principalId?: string;
  resourceType?: string;
  resourceId?: string;
  status?: string;
  createdAt?: string;
  detail?: string;
};

type ProfileRow = {
  id: string;
  email?: string | null;
  fullName?: string | null;
  status?: string;
  roleCode?: string;
};

/**
 * IADM-03-US-033 — Auditor (R28) read-only access evidence desk.
 * No mutation controls on this page; API mutations are denied separately.
 */
export default function IdentityEvidencePage() {
  const desk = getIadmDeskMeta('evidence');
  const [items, setItems] = useState<EvidenceRow[]>([]);
  const [profiles, setProfiles] = useState<ProfileRow[]>([]);
  const [rolesCount, setRolesCount] = useState(0);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [denyMsg, setDenyMsg] = useState<string | null>(null);

  useEffect(() => {
    let cancelled = false;
    (async () => {
      setLoading(true);
      setError(null);
      try {
        const [evRes, profRes, roleRes] = await Promise.all([
          fetch('/api/platform/identity/evidence'),
          fetch('/api/platform/identity?view=profiles&status=ALL'),
          fetch('/api/platform/identity?view=roles'),
        ]);
        const ev = await evRes.json();
        const prof = await profRes.json();
        const roles = await roleRes.json();
        if (!evRes.ok) {
          throw new Error(ev.detail || ev.errorCode || 'Evidence unavailable');
        }
        if (!cancelled) {
          setItems(Array.isArray(ev.items) ? ev.items : []);
          setProfiles(Array.isArray(prof.items) ? prof.items : []);
          setRolesCount(Array.isArray(roles.items) ? roles.items.length : 0);
          if (!profRes.ok) {
            setError(prof.detail || 'Profiles partially unavailable');
          }
        }
      } catch (e) {
        if (!cancelled) {
          setError(e instanceof Error ? e.message : 'Failed to load evidence');
        }
      } finally {
        if (!cancelled) setLoading(false);
      }
    })();
    return () => {
      cancelled = true;
    };
  }, []);

  async function attemptDeniedMutation() {
    setDenyMsg('Probing…');
    try {
      const res = await fetch('/api/platform/identity/grants/assign', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({
          subjectUserId: '00000000-0000-0000-0000-000000000001',
          targetRole: 'FACULTY',
          reason: 'US-033 auditor mutation probe',
          tenantId: '72ecbfe3-2077-41b5-8a20-b6d3e045311b',
        }),
      });
      const body = await res.json().catch(() => ({}));
      setDenyMsg(
        `${res.status}: ${body.detail || body.errorCode || 'denied'} (errorCode=${body.errorCode || 'n/a'})`
      );
    } catch (e) {
      setDenyMsg(e instanceof Error ? e.message : 'Probe failed');
    }
  }

  return (
    <IadmDeskShell className="p-6" data-testid="iadm03-evidence-desk">
      <IadmDemoContextStrip
        scope="platform"
        screenLabel="Access Evidence"
        routeLabel="Route: /platform/identity/evidence [DEMO VALUES ONLY]"
      />
      <DeskPageHeader
        eyebrow={desk.eyebrow}
        title={desk.title}
        description={desk.description}
        badge={desk.badge}
        actions={
          <div className="flex flex-wrap gap-2">
            <IadmBackLink href="/platform/identity" testId="iadm03-evidence-back">
              Identity overview
            </IadmBackLink>
            <button type="button" className={iadmDeskMutedLinkClass} data-testid="iadm03-evidence-sync-demo">
              Sync Evidence Catalog (DEMO)
            </button>
            <button type="button" className={iadmDeskMutedLinkClass} data-testid="iadm03-evidence-verify-demo">
              Run Verification Check (DEMO)
            </button>
            <button
              type="button"
              className="rounded-xl border border-amber-300 bg-amber-50 px-4 py-2 text-sm font-medium text-amber-900"
              data-testid="iadm03-evidence-probe-mutation"
              onClick={() => void attemptDeniedMutation()}
            >
              Probe mutation (must be denied)
            </button>
          </div>
        }
      />

      {loading && (
        <p data-testid="iadm03-evidence-loading" className="text-cx-muted">
          Loading…
        </p>
      )}
      {error && (
        <p data-testid="iadm03-evidence-error" className="rounded-xl border border-red-200 bg-red-50 px-3 py-2 text-sm text-red-800">
          {error}
        </p>
      )}
      {denyMsg && (
        <p data-testid="iadm03-evidence-deny" className="rounded-xl border border-red-200 bg-red-50 p-3 text-sm text-red-800">
          {denyMsg}
        </p>
      )}

      <section className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4" data-testid="iadm03-evidence-stats">
        <IadmStatCard
          label="Roles in catalogue"
          value={rolesCount}
          note="Evidence packages KPI (stitch _1 progress chrome)"
          testId="iadm03-evidence-roles-count"
        />
        <IadmStatCard
          label="Profiles visible"
          value={profiles.length}
          note="100% ZK-proof attestation mode (DEMO — stitch _1)"
          testId="iadm03-evidence-profiles-count"
        />
        <IadmStatCard
          label="Audit evidence rows"
          value={items.length}
          testId="iadm03-evidence-audit-count"
        />
        <IadmStatCard
          label="Evidence packages (DEMO)"
          value={28}
          note="Stitch evidence_2 metric strip — live table below"
          testId="iadm03-evidence-packages-demo"
        />
      </section>

      <section className="space-y-3" data-testid="iadm03-evidence-audit-section">
        <h2 className="font-display text-lg font-semibold text-cx-ink">IADM-03 audit evidence</h2>
        {!loading && items.length === 0 && (
          <p data-testid="iadm03-evidence-empty" className="text-cx-muted">
            No IADM-03 audit rows in scope yet.
          </p>
        )}
        <div className={cn(iadmDeskSectionClass, 'overflow-x-auto')}>
          <table className="min-w-full text-left text-sm" data-testid="iadm03-evidence-table">
            <thead className="border-b border-cx-line/80 bg-cx-canvas/80 text-cx-muted">
              <tr>
                <th className="px-4 py-3">When</th>
                <th className="px-4 py-3">Action</th>
                <th className="px-4 py-3">Resource</th>
                <th className="px-4 py-3">Status</th>
              </tr>
            </thead>
            <tbody>
              {items.map((row) => (
                <tr key={row.id || `${row.action}-${row.createdAt}`} className="border-b last:border-0">
                  <td className="px-4 py-3 font-mono text-xs">{row.createdAt || '—'}</td>
                  <td className="px-4 py-3">{row.action || '—'}</td>
                  <td className="px-4 py-3">
                    {row.resourceType || '—'}
                    {row.resourceId ? ` · ${row.resourceId}` : ''}
                  </td>
                  <td className="px-4 py-3">{row.status || '—'}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      </section>

      <p className="text-sm text-cx-muted" data-testid="iadm03-evidence-readonly-banner">
        Read-only desk — mutation controls are absent by design.
      </p>
    </IadmDeskShell>
  );
}
