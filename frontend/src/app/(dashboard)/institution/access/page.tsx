'use client';

import { useEffect, useState } from 'react';
import Link from 'next/link';
import { cn } from '@/lib/utils';
import { DeskPageHeader } from '@/components/ui/desk-page-header';
import {
  getIadmDeskMeta,
  IadmDemoContextStrip,
  IadmDeskShell,
  IadmInstitutionQuickNav,
  IadmStatCard,
  iadmDeskMutedLinkClass,
  iadmDeskSectionClass,
} from '@/app/(dashboard)/platform/identity/iadm-desk-chrome';

type Overview = {
  profileCount?: number;
  activeProfiles?: number;
  expiringGrants?: number;
  openReviews?: number;
  pendingRequests?: number;
  pendingRequestsNote?: string;
  scope?: string;
};

type RoleItem = { code: string; name?: string; kind?: string; scopeNote?: string; status?: string };
type ProfileRow = {
  id: string;
  email?: string | null;
  fullName?: string | null;
  status?: string;
  roleCode?: string;
};

/**
 * IADM-03 institution desk (R03) — overview, assignable roles, own-institute profiles.
 */
export default function InstitutionAccessPage() {
  const desk = getIadmDeskMeta('institution-overview');
  const [overview, setOverview] = useState<Overview | null>(null);
  const [roles, setRoles] = useState<RoleItem[]>([]);
  const [profiles, setProfiles] = useState<ProfileRow[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    let cancelled = false;
    (async () => {
      setLoading(true);
      setError(null);
      try {
        const [ovRes, roleRes, profRes] = await Promise.all([
          fetch('/api/institution/access?view=overview'),
          fetch('/api/institution/access?view=roles'),
          fetch('/api/institution/access?view=profiles&status=ALL'),
        ]);
        const ov = await ovRes.json();
        const roleBody = await roleRes.json();
        const profBody = await profRes.json();
        if (!ovRes.ok) {
          throw new Error(ov.detail || ov.errorCode || 'Overview unavailable');
        }
        if (!cancelled) {
          setOverview(ov);
          setRoles(Array.isArray(roleBody.items) ? roleBody.items : []);
          setProfiles(Array.isArray(profBody.items) ? profBody.items : []);
        }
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
    <IadmDeskShell className="p-6" data-testid="iadm03-institution-desk">
      <IadmDemoContextStrip
        scope="institution"
        screenLabel="Institute Access"
        routeLabel="Route: /institution/access"
      />
      <DeskPageHeader
        eyebrow={desk.eyebrow}
        title={desk.title}
        description={desk.description}
        badge={desk.badge}
        actions={
          <div className="flex flex-wrap gap-2">
            <button type="button" className={iadmDeskMutedLinkClass} data-testid="iadm03-inst-sync-demo">
              Sync Access Matrix (DEMO)
            </button>
            <button type="button" className={iadmDeskMutedLinkClass} data-testid="iadm03-inst-audit-demo">
              Enclave Access Audit (DEMO)
            </button>
            <button
              type="button"
              className="rounded-xl bg-gradient-to-r from-blue-700 via-violet-600 to-fuchsia-600 px-4 py-2 text-sm font-semibold text-white shadow-sm"
              data-testid="iadm03-inst-elevation-demo"
            >
              + Request Enclave Elevation (DEMO)
            </button>
          </div>
        }
      />

      <IadmInstitutionQuickNav />

      {loading && <p data-testid="iadm03-inst-loading" className="text-cx-muted">Loading…</p>}
      {error && (
        <p data-testid="iadm03-inst-error" className="rounded-xl border border-red-200 bg-red-50 px-3 py-2 text-sm text-red-800">
          {error}
        </p>
      )}

      {overview && (
        <section className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4" data-testid="iadm03-inst-overview">
          <IadmStatCard label="Profiles" value={overview.profileCount ?? 0} testId="iadm03-inst-stat-profiles" />
          <IadmStatCard label="Active" value={overview.activeProfiles ?? 0} testId="iadm03-inst-stat-active" />
          <IadmStatCard
            label="Expiring grants"
            value={overview.expiringGrants ?? 0}
            note={
              overview.pendingRequests != null
                ? `Pending requests: ${overview.pendingRequests} (stitch _2 SLA DEMO)`
                : undefined
            }
          />
          <IadmStatCard label="Scope" value={overview.scope || '—'} testId="iadm03-inst-stat-scope" />
        </section>
      )}

      <section className="space-y-3">
        <h2 className="font-display text-lg font-semibold text-cx-ink">Assignable roles (institute)</h2>
        <div className={cn(iadmDeskSectionClass, 'overflow-x-auto')}>
          <table className="min-w-full text-left text-sm" data-testid="iadm03-inst-roles-table">
            <thead className="border-b bg-slate-50 text-slate-600">
              <tr>
                <th className="px-4 py-3">Code</th>
                <th className="px-4 py-3">Name</th>
                <th className="px-4 py-3">Scope note</th>
              </tr>
            </thead>
            <tbody>
              {roles.map((r) => (
                <tr key={r.code} className="border-b last:border-0" data-testid={`iadm03-inst-role-${r.code}`}>
                  <td className="px-4 py-3 font-medium">{r.code}</td>
                  <td className="px-4 py-3">{r.name || '—'}</td>
                  <td className="px-4 py-3">{r.scopeNote || '—'}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      </section>

      <section className="space-y-3">
        <h2 className="text-xl font-semibold">Administrator profiles</h2>
        <ul className="space-y-2" data-testid="iadm03-inst-profiles">
          {profiles.map((p) => (
            <li key={p.id} className={cn(iadmDeskSectionClass, 'px-4 py-3 text-sm')}>
              <Link
                href={`/institution/access/profiles/${encodeURIComponent(p.id)}`}
                className="font-medium underline-offset-2 hover:underline"
                data-testid={`iadm03-inst-profile-${p.id}`}
              >
                {p.fullName || p.email || p.id}
              </Link>
              <span className="ml-2 text-slate-500">
                {p.roleCode} · {p.status}
              </span>
            </li>
          ))}
        </ul>
        {!loading && profiles.length === 0 && (
          <p data-testid="iadm03-inst-profiles-empty" className="text-slate-500">
            No administrator profiles in this institute.
          </p>
        )}
      </section>
    </IadmDeskShell>
  );
}
