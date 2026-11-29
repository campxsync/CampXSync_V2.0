'use client';

import { useEffect, useState } from 'react';
import { cn } from '@/lib/utils';
import { DeskPageHeader } from '@/components/ui/desk-page-header';
import {
  getIadmDeskMeta,
  IadmDemoContextStrip,
  IadmDeskShell,
  IadmGuardrailBanner,
  IadmPlatformQuickNav,
  IadmStatCard,
  iadmDeskSectionClass,
} from './iadm-desk-chrome';

type Overview = {
  profileCount?: number;
  activeProfiles?: number;
  inactiveProfiles?: number;
  systemAdminCount?: number;
  institutionAdminCount?: number;
  pendingRequests?: number;
  pendingRequestsNote?: string;
  expiringGrants?: number;
  openReviews?: number;
  roleDistribution?: Array<{ roleCode?: string; count?: number }>;
  scope?: string;
};

type RoleItem = {
  code: string;
  name?: string;
  catalogueId?: string;
  kind?: string;
  scopeNote?: string;
  status?: string;
};

type PermItem = {
  code: string;
  module?: string;
  action?: string;
  description?: string;
  mappedRoles?: string[];
};

/**
 * IADM-03 platform desk — overview + role/permission catalogues (US-008…010).
 */
export default function PlatformIdentityPage() {
  const desk = getIadmDeskMeta('overview');
  const [overview, setOverview] = useState<Overview | null>(null);
  const [roles, setRoles] = useState<RoleItem[]>([]);
  const [perms, setPerms] = useState<PermItem[]>([]);
  const [q, setQ] = useState('iam.');
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [guardrailOpen, setGuardrailOpen] = useState(true);

  useEffect(() => {
    let cancelled = false;
    (async () => {
      setLoading(true);
      setError(null);
      try {
        const [ovRes, roleRes, permRes] = await Promise.all([
          fetch('/api/platform/identity?view=overview'),
          fetch('/api/platform/identity?view=roles'),
          fetch(`/api/platform/identity?view=permissions&q=${encodeURIComponent(q || 'iam.')}`),
        ]);
        const ov = await ovRes.json();
        const roleBody = await roleRes.json();
        const permBody = await permRes.json();
        if (!ovRes.ok) {
          throw new Error(ov.detail || ov.errorCode || 'Overview unavailable');
        }
        if (!cancelled) {
          setOverview(ov);
          setRoles(Array.isArray(roleBody.items) ? roleBody.items : []);
          setPerms(Array.isArray(permBody.items) ? permBody.items : []);
          if (!roleRes.ok) {
            setError(roleBody.detail || 'Role catalogue partially unavailable');
          }
        }
      } catch (e) {
        if (!cancelled) {
          setError(e instanceof Error ? e.message : 'Failed to load identity desk');
        }
      } finally {
        if (!cancelled) setLoading(false);
      }
    })();
    return () => {
      cancelled = true;
    };
  }, [q]);

  return (
    <IadmDeskShell className="p-6" data-testid="iadm03-platform-desk">
      <IadmDemoContextStrip
        scope="platform"
        screenLabel="Identity & Access"
        routeLabel="Route: /platform/identity"
      />
      <DeskPageHeader
        eyebrow={desk.eyebrow}
        title={desk.title}
        description={`${desk.description} RBAC matrix §21 remains provisional for this DEV build.`}
        badge={desk.badge}
        actions={
          <button
            type="button"
            className="rounded-xl border border-cx-line/80 bg-cx-surface px-4 py-2 text-sm font-medium text-cx-ink shadow-sm"
            data-testid="iadm03-claims-contract"
            onClick={() => {
              void (async () => {
                const res = await fetch('/api/platform/identity/claims/contract');
                const body = await res.json();
                setError(
                  res.ok
                    ? `Claims: auth=${body.authoritative}; cache≤${body.gatewayIdentityCacheTtlSeconds}s; ${body.note || ''}`
                    : body.detail || 'Claims contract unavailable'
                );
              })();
            }}
          >
            Claims contract (US-021)
          </button>
        }
      />

      {guardrailOpen ? <IadmGuardrailBanner onDismiss={() => setGuardrailOpen(false)} /> : null}

      <IadmPlatformQuickNav />

      {loading && (
        <p data-testid="iadm03-loading" className="text-cx-muted">
          Loading…
        </p>
      )}
      {error && (
        <p data-testid="iadm03-error" className="rounded-xl border border-red-200 bg-red-50 px-3 py-2 text-sm text-red-800">
          {error}
        </p>
      )}

      {overview && (
        <section className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4" data-testid="iadm03-overview">
          <IadmStatCard label="Profiles in scope" value={overview.profileCount} testId="iadm03-stat-profiles" />
          <IadmStatCard label="Active (R03)" value={overview.activeProfiles} testId="iadm03-stat-active" />
          <IadmStatCard label="Expiring grants (30d)" value={overview.expiringGrants} testId="iadm03-stat-expiring" />
          <IadmStatCard label="Open reviews" value={overview.openReviews} testId="iadm03-stat-reviews" />
          <IadmStatCard
            label="Pending requests"
            value={overview.pendingRequests}
            note={overview.pendingRequestsNote}
            testId="iadm03-stat-requests"
          />
          <IadmStatCard label="System admins (R02)" value={overview.systemAdminCount} testId="iadm03-stat-r02" />
          <IadmStatCard
            label="Institution admins (R03)"
            value={overview.institutionAdminCount}
            testId="iadm03-stat-r03"
          />
          <IadmStatCard label="Scope" value={overview.scope} testId="iadm03-stat-scope" />
        </section>
      )}

      <section className="space-y-3" data-testid="iadm03-roles-section">
        <h2 className="font-display text-lg font-semibold text-cx-ink">Role catalogue</h2>
        {!loading && roles.length === 0 && (
          <p data-testid="iadm03-roles-empty" className="text-cx-muted">
            No roles visible in your scope.
          </p>
        )}
        <div className={cn(iadmDeskSectionClass, 'overflow-x-auto')}>
          <table className="min-w-full text-left text-sm" data-testid="iadm03-roles-table">
            <thead className="border-b border-cx-line/80 bg-cx-canvas/80 text-cx-muted">
              <tr>
                <th className="px-4 py-3">Code</th>
                <th className="px-4 py-3">Name</th>
                <th className="px-4 py-3">Kind</th>
                <th className="px-4 py-3">Scope note</th>
                <th className="px-4 py-3">Status</th>
              </tr>
            </thead>
            <tbody>
              {roles.map((r) => (
                <tr key={r.code} className="border-b last:border-0" data-testid={`iadm03-role-${r.code}`}>
                  <td className="px-4 py-3 font-medium">{r.code}</td>
                  <td className="px-4 py-3">{r.name || '—'}</td>
                  <td className="px-4 py-3">{r.kind || '—'}</td>
                  <td className="px-4 py-3 text-slate-600">{r.scopeNote || '—'}</td>
                  <td className="px-4 py-3">{r.status || 'ACTIVE'}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      </section>

      <section className="space-y-3" data-testid="iadm03-permissions-section">
        <div className={cn(iadmDeskSectionClass, 'flex flex-wrap items-end gap-3 p-4')}>
          <h2 className="font-display text-lg font-semibold text-cx-ink">Permission catalogue</h2>
          <label className="flex min-w-[240px] flex-1 flex-col gap-1 text-sm">
            <span className="text-cx-muted">Search</span>
            <input
              data-testid="iadm03-perm-search"
              className="rounded-xl border border-cx-line/80 bg-cx-canvas/50 px-3 py-2"
              value={q}
              onChange={(e) => setQ(e.target.value)}
              placeholder="key, module, or action"
            />
          </label>
        </div>
        <div className={cn(iadmDeskSectionClass, 'overflow-x-auto')}>
          <table className="min-w-full text-left text-sm" data-testid="iadm03-permissions-table">
            <thead className="border-b border-cx-line/80 bg-cx-canvas/80 text-cx-muted">
              <tr>
                <th className="px-4 py-3">Key</th>
                <th className="px-4 py-3">Module</th>
                <th className="px-4 py-3">Mapped roles</th>
                <th className="px-4 py-3">Description</th>
              </tr>
            </thead>
            <tbody>
              {perms.map((p) => (
                <tr key={p.code} className="border-b last:border-0" data-testid={`iadm03-perm-${p.code}`}>
                  <td className="px-4 py-3 font-medium">{p.code}</td>
                  <td className="px-4 py-3">{p.module || '—'}</td>
                  <td className="px-4 py-3">{(p.mappedRoles || []).join(', ') || '—'}</td>
                  <td className="px-4 py-3 text-cx-muted">{p.description || '—'}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      </section>
    </IadmDeskShell>
  );
}
