'use client';

import { useEffect, useState } from 'react';
import { Eye, Link2 } from 'lucide-react';
import { DeskPageHeader, deskGlassPanelClass } from '@/components/ui/desk-page-header';
import { NoticeBanner } from '@/components/ui/notice-banner';

type LinkedView = {
  guardianshipId?: string;
  studentId?: string;
  categories?: string[];
  validFrom?: string;
  validTo?: string;
};

/**
 * STM-10-US-021 UI — permitted linked views (guardian portal).
 */
export default function GuardianLinkedViewsPage() {
  const [items, setItems] = useState<LinkedView[]>([]);
  const [error, setError] = useState<string | null>(null);
  const [loading, setLoading] = useState(true);

  useEffect(() => {
    let cancelled = false;
    (async () => {
      try {
        const res = await fetch('/api/guardian/linked-views', { cache: 'no-store' });
        const body = await res.json().catch(() => ({}));
        if (!res.ok) {
          if (!cancelled) {
            setError(body?.detail || body?.title || `Unable to load linked views (${res.status})`);
          }
          return;
        }
        const list = Array.isArray(body?.items) ? body.items : Array.isArray(body) ? body : [];
        if (!cancelled) setItems(list as LinkedView[]);
      } catch (e: unknown) {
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
    <main className="relative mx-auto max-w-3xl space-y-6 p-6" data-testid="guardian-linked-views-page">
      <div
        aria-hidden
        className="pointer-events-none absolute -right-12 top-0 -z-10 h-64 w-64 rounded-full bg-cx-primary/10 blur-[80px]"
      />
      <div className="flex items-start gap-3 rounded-2xl border border-cx-line/80 bg-cx-surface/90 px-4 py-3 shadow-sm backdrop-blur-sm">
        <div className="flex h-9 w-9 shrink-0 items-center justify-center rounded-xl bg-gradient-to-tr from-cx-primary to-cx-secondary text-white shadow-sm">
          <Link2 className="h-[18px] w-[18px]" aria-hidden />
        </div>
        <div className="min-w-0 space-y-1">
          <div className="flex flex-wrap items-center gap-2">
            <span className="rounded-full border border-[var(--cx-demo-border)] bg-[var(--cx-demo-bg)] px-2 py-0.5 font-mono text-[10px] font-bold uppercase text-[var(--cx-demo-fg)]">
              DEMO ONLY
            </span>
            <span className="font-mono text-[10px] uppercase tracking-wide text-cx-muted">GUARDIAN LINKED VIEWS</span>
          </div>
          <p className="text-xs text-cx-muted">
            Read-only portal — unrelated student data is never shown. Categories reflect live authorisations only.
          </p>
        </div>
      </div>
      <DeskPageHeader
        eyebrow="GUARDIAN PORTAL (DEMO)"
        title="Permitted linked views"
        description="Categories your linked student has authorised for you. Modification must occur through institutional desks."
        badge="GUARDIAN"
        titleTestId="guardian-linked-views-title"
      />
      <NoticeBanner kind="demo" data-testid="guardian-linked-views-demo-banner">
        Read-Only Portal Access (DEMO ONLY) — categories shown are from live API, not stitched mock dossiers.
      </NoticeBanner>

      {loading && (
        <p className="text-sm text-cx-muted" data-testid="guardian-linked-views-loading">
          Loading…
        </p>
      )}
      {error && (
        <NoticeBanner kind="error" data-testid="guardian-linked-views-error">
          {error}
        </NoticeBanner>
      )}
      {!loading && !error && items.length === 0 && (
        <p className="text-sm text-cx-muted" data-testid="guardian-linked-views-empty">
          No active permitted views for your account. (Browser demo: no guardian test account in Dev.)
        </p>
      )}
      {!loading && !error && items.length > 0 && (
        <ul className="space-y-3" data-testid="guardian-linked-views-list">
          {items.map((item) => (
            <li
              key={item.guardianshipId || item.studentId}
              className={`${deskGlassPanelClass} border-cx-line/90 p-4 text-sm`}
              data-testid="guardian-linked-view-item"
            >
              <div className="flex items-center gap-2 font-medium text-cx-ink">
                <Link2 className="h-4 w-4 text-cx-primary" aria-hidden />
                Student {item.studentId}
              </div>
              <div className="mt-2 flex items-start gap-2 text-xs text-cx-muted">
                <Eye className="mt-0.5 h-3.5 w-3.5 shrink-0" aria-hidden />
                <span>Categories: {(item.categories || []).join(', ') || '—'}</span>
              </div>
              <div className="mt-1 text-xs text-cx-muted">
                Valid: {item.validFrom || '—'} → {item.validTo || '—'}
              </div>
            </li>
          ))}
        </ul>
      )}
    </main>
  );
}