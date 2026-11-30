'use client';

import { useEffect, useState } from 'react';
import Link from 'next/link';
import { FileText, History, Search, Settings2, Shield, Stethoscope } from 'lucide-react';
import { Button } from '@/components/ui/button';
import { DeskPageHeader, deskGlassPanelClass } from '@/components/ui/desk-page-header';
import { cn } from '@/lib/utils';

type CatalogueItem = {
  key: string;
  dataType?: string;
  domain?: string;
  description?: string;
  activeValue?: string | number | null;
  activeVersionLabel?: string | null;
  defaultValue?: string | number | null;
};

type Dashboard = {
  activeVersion?: { versionLabel?: string; versionId?: string };
  pendingDrafts?: number;
  validationFailures?: number;
  recentPublications?: Array<{ versionLabel?: string; status?: string }>;
};

/**
 * IADM-02 configuration desk (US-008 catalogue + US-010 dashboard).
 * Real seeded keys from IADM-02 service via BFF — no empty mock lists.
 */
export default function PlatformConfigurationPage() {
  const [items, setItems] = useState<CatalogueItem[]>([]);
  const [dashboard, setDashboard] = useState<Dashboard | null>(null);
  const [q, setQ] = useState('');
  const [domain, setDomain] = useState('ALL');
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    let cancelled = false;
    (async () => {
      setLoading(true);
      setError(null);
      try {
        const [catRes, dashRes] = await Promise.all([
          fetch('/api/platform/configuration?view=catalogue'),
          fetch('/api/platform/configuration?view=dashboard'),
        ]);
        const cat = await catRes.json();
        const dash = await dashRes.json();
        if (!catRes.ok) {
          throw new Error(cat.detail || cat.errorCode || 'Catalogue unavailable');
        }
        if (!cancelled) {
          setItems(Array.isArray(cat.items) ? cat.items : []);
          setDashboard(dashRes.ok ? dash : null);
        }
      } catch (e) {
        if (!cancelled) {
          setError(e instanceof Error ? e.message : 'Failed to load configuration');
        }
      } finally {
        if (!cancelled) setLoading(false);
      }
    })();
    return () => {
      cancelled = true;
    };
  }, []);

  const domains = Array.from(new Set(items.map((i) => i.domain || 'platform'))).sort();
  const filtered = items.filter((i) => {
    if (domain !== 'ALL' && (i.domain || 'platform') !== domain) return false;
    if (!q.trim()) return true;
    const hay = `${i.key} ${i.description || ''}`.toLowerCase();
    return hay.includes(q.trim().toLowerCase());
  });

  return (
    <div className="mx-auto max-w-6xl space-y-8 p-6" data-testid="iadm02-config-desk">
      <DeskPageHeader
        eyebrow="IADM-02"
        title="Platform configuration"
        description="Catalogue of platform defaults. Draft, validate, and publish through the governed workflow."
        actions={
          <div className="flex flex-wrap gap-2">
            <Link href="/platform/configuration/drafts">
              <Button variant="primary" size="sm" data-testid="iadm02-open-drafts">
                <FileText className="mr-1.5 h-3.5 w-3.5" />
                Drafts &amp; validate
              </Button>
            </Link>
            <Link href="/platform/configuration/policies">
              <Button variant="outline" size="sm" data-testid="iadm02-open-policies">
                <Shield className="mr-1.5 h-3.5 w-3.5" />
                Policies
              </Button>
            </Link>
            <Link href="/platform/configuration/versions">
              <Button variant="outline" size="sm" data-testid="iadm02-open-versions">
                <History className="mr-1.5 h-3.5 w-3.5" />
                Versions
              </Button>
            </Link>
            <Link href="/platform/configuration/diagnostics">
              <Button variant="outline" size="sm" data-testid="iadm02-link-diagnostics">
                <Stethoscope className="mr-1.5 h-3.5 w-3.5" />
                Consumer diagnostics
              </Button>
            </Link>
            <Link href="/platform/configuration/delegations">
              <Button variant="outline" size="sm" data-testid="iadm02-link-delegations">
                <Shield className="mr-1.5 h-3.5 w-3.5" />
                College delegations
              </Button>
            </Link>
          </div>
        }
      />

      {dashboard && (
        <section className="grid gap-4 sm:grid-cols-3" data-testid="iadm02-config-dashboard">
          {[
            {
              label: 'Active version',
              value: dashboard.activeVersion?.versionLabel || '—',
              testId: 'iadm02-active-version',
            },
            {
              label: 'Pending drafts',
              value: dashboard.pendingDrafts ?? 0,
              testId: 'iadm02-pending-drafts',
            },
            {
              label: 'Validation failures',
              value: dashboard.validationFailures ?? 0,
              testId: 'iadm02-validation-failures',
            },
          ].map((tile) => (
            <div key={tile.testId} className={cn(deskGlassPanelClass, 'p-4')}>
              <p className="font-mono text-[10px] font-bold uppercase tracking-wider text-cx-muted">
                {tile.label}
              </p>
              <p className="mt-1 text-lg font-semibold text-cx-ink" data-testid={tile.testId}>
                {tile.value}
              </p>
            </div>
          ))}
        </section>
      )}

      <section className={cn(deskGlassPanelClass, 'flex flex-wrap items-end gap-3 p-4')}>
        <label className="flex min-w-[12rem] flex-1 flex-col gap-1 text-sm">
          <span className="text-cx-muted">Search</span>
          <div className="relative">
            <Search className="pointer-events-none absolute left-3 top-2.5 h-4 w-4 text-cx-muted" />
            <input
              data-testid="iadm02-catalogue-search"
              className="w-full rounded-lg border border-cx-line bg-cx-canvas/50 py-2 pl-9 pr-3 text-sm"
              value={q}
              onChange={(e) => setQ(e.target.value)}
              placeholder="Key or description"
            />
          </div>
        </label>
        <label className="flex flex-col gap-1 text-sm">
          <span className="text-cx-muted">Domain</span>
          <select
            data-testid="iadm02-catalogue-domain"
            className="rounded-lg border border-cx-line bg-cx-canvas/50 px-3 py-2"
            value={domain}
            onChange={(e) => setDomain(e.target.value)}
          >
            <option value="ALL">All</option>
            {domains.map((d) => (
              <option key={d} value={d}>
                {d}
              </option>
            ))}
          </select>
        </label>
        <div className="flex items-center gap-2 text-xs text-cx-muted">
          <Settings2 className="h-4 w-4" />
          Active Platform Configuration Catalogue
        </div>
      </section>

      {loading && (
        <p data-testid="iadm02-catalogue-loading" className="text-slate-500">
          Loading catalogue…
        </p>
      )}
      {error && (
        <p data-testid="iadm02-catalogue-error" className="text-red-700">
          {error}
        </p>
      )}
      {!loading && !error && filtered.length === 0 && (
        <p data-testid="iadm02-catalogue-empty" className="text-slate-500">
          No keys match this filter.
        </p>
      )}

      <div className={cn(deskGlassPanelClass, 'overflow-x-auto')}>
        <table className="min-w-full text-left text-sm" data-testid="iadm02-catalogue-table">
          <thead className="border-b border-cx-line bg-cx-canvas/60 text-cx-muted">
            <tr>
              <th className="px-4 py-3">Key</th>
              <th className="px-4 py-3">Domain</th>
              <th className="px-4 py-3">Type</th>
              <th className="px-4 py-3">Active value</th>
              <th className="px-4 py-3">Version</th>
            </tr>
          </thead>
          <tbody>
            {filtered.map((row) => (
              <tr key={row.key} className="border-b last:border-0" data-testid={`iadm02-key-row-${row.key}`}>
                <td className="px-4 py-3">
                  <Link
                    href={`/platform/configuration/${encodeURIComponent(row.key)}`}
                    className="font-medium text-cx-ink underline-offset-2 hover:text-cx-primary hover:underline"
                    data-testid={`iadm02-key-link-${row.key}`}
                  >
                    {row.key}
                  </Link>
                  <p className="text-xs text-slate-500">{row.description}</p>
                </td>
                <td className="px-4 py-3">{row.domain}</td>
                <td className="px-4 py-3">{row.dataType}</td>
                <td className="px-4 py-3">{row.activeValue ?? row.defaultValue ?? '—'}</td>
                <td className="px-4 py-3">{row.activeVersionLabel || '—'}</td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
    </div>
  );
}
