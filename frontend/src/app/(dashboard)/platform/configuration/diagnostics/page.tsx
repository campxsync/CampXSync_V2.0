'use client';

import { useEffect, useState } from 'react';
import Link from 'next/link';
import { Activity, ArrowLeft } from 'lucide-react';
import { DeskPageHeader, deskGlassPanelClass } from '@/components/ui/desk-page-header';
import { cn } from '@/lib/utils';

type Row = {
  principalId?: string;
  lastConfigVersionId?: string;
  lastFetchedAt?: string;
  status?: string;
  activeConfigVersionId?: string;
};

/** IADM-02-US-025 — read-only consumer fetch diagnostics. */
export default function ConfigurationDiagnosticsPage() {
  const [items, setItems] = useState<Row[]>([]);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    (async () => {
      const res = await fetch('/api/platform/configuration/consumer/diagnostics');
      const body = await res.json();
      if (!res.ok) {
        setError(body.detail || body.errorCode || 'Failed');
        return;
      }
      setItems(Array.isArray(body.items) ? body.items : []);
    })();
  }, []);

  return (
    <div className="mx-auto max-w-4xl space-y-6 p-6" data-testid="iadm02-diagnostics-desk">
      <Link href="/platform/configuration" className="inline-flex items-center text-xs text-cx-primary">
        <ArrowLeft className="mr-1 h-3.5 w-3.5" /> Catalogue
      </Link>
      <DeskPageHeader
        eyebrow="IADM-02 • Diagnostics"
        title="IADM-02 — Diagnostics"
        badge="Diagnostics • LIVE"
        description="Federation mesh sync diagnostics (DEMO ONLY). Read-only view of last successful consumer fetches versus the active configuration version."
        actions={
          <span className="inline-flex items-center gap-1 text-xs text-cx-muted">
            <Activity className="h-3.5 w-3.5" />
            Consumer mesh
          </span>
        }
      />
      {error && (
        <p className="text-sm text-red-700" data-testid="iadm02-diagnostics-error">
          {error}
        </p>
      )}
      <div className={cn(deskGlassPanelClass, 'overflow-x-auto')}>
        <table className="min-w-full text-left text-sm" data-testid="iadm02-diagnostics-table">
          <thead className="border-b border-cx-line bg-cx-canvas/60 text-cx-muted">
            <tr>
              <th className="px-3 py-2 font-medium">Principal</th>
              <th className="px-3 py-2 font-medium">Last version</th>
              <th className="px-3 py-2 font-medium">Fetched at</th>
              <th className="px-3 py-2 font-medium">Status</th>
              <th className="px-3 py-2 font-medium">Active version</th>
            </tr>
          </thead>
          <tbody>
            {items.map((r, i) => (
              <tr key={i} className="border-b border-cx-line/80 last:border-0">
                <td className="px-3 py-2 font-mono text-xs">{r.principalId}</td>
                <td className="px-3 py-2 font-mono text-xs">{r.lastConfigVersionId}</td>
                <td className="px-3 py-2">{r.lastFetchedAt}</td>
                <td className="px-3 py-2">{r.status}</td>
                <td className="px-3 py-2 font-mono text-xs">{r.activeConfigVersionId}</td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
      {items.length === 0 && !error && (
        <p className="text-sm text-cx-muted" data-testid="iadm02-diagnostics-empty">
          No consumer fetches recorded yet.
        </p>
      )}
    </div>
  );
}