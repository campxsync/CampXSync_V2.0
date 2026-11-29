'use client';

import { useEffect, useState } from 'react';
import { DeskPageHeader } from '@/components/ui/desk-page-header';
import { CollegeDemoContextStrip, CollegeDeskShell, getCadmDeskMeta, collegeDeskSectionClass } from '../college-desk-chrome';

type Row = Record<string, unknown>;

/**
 * IADM-07 College Security view (R04): summary + published standards only.
 */
export default function CollegeSecurityPage() {
  const [summary, setSummary] = useState<Row | null>(null);
  const [standards, setStandards] = useState<Row[]>([]);
  const [error, setError] = useState<string | null>(null);
  const [loading, setLoading] = useState(true);

  useEffect(() => {
    void (async () => {
      setLoading(true);
      setError(null);
      const ac = new AbortController();
      const timer = setTimeout(() => ac.abort(), 20000);
      try {
        const [s, st] = await Promise.all([
          fetch('/api/college/security?view=summary', { signal: ac.signal }),
          fetch('/api/college/security?view=standards', { signal: ac.signal }),
        ]);
        const sBody = await s.json();
        const stBody = await st.json();
        if (s.status === 403) {
          setError(sBody.detail || 'You do not have access to this view');
          return;
        }
        if (!s.ok) throw new Error(sBody.detail || 'Summary unavailable');
        setSummary(sBody);
        setStandards(Array.isArray(stBody.items) ? stBody.items : []);
      } catch (e) {
        setError(e instanceof Error ? e.message : 'Failed to load');
      } finally {
        clearTimeout(timer);
        setLoading(false);
      }
    })();
  }, []);

  const desk = getCadmDeskMeta('security');

  if (loading) {
    return (
      <CollegeDeskShell data-testid="iadm07-college-desk" className="p-6">
        <CollegeDemoContextStrip screenLabel="Security" />
        <DeskPageHeader eyebrow={desk.eyebrow} title={desk.title} description={desk.description} />
        Loading…
      </CollegeDeskShell>
    );
  }

  if (error) {
    return (
      <CollegeDeskShell data-testid="iadm07-college-desk" className="p-6">
        <CollegeDemoContextStrip screenLabel="Security" />
        <DeskPageHeader eyebrow={desk.eyebrow} title={desk.title} description={desk.description} />
        <p data-testid="iadm07-access-denied">{error}</p>
      </CollegeDeskShell>
    );
  }

  return (
    <CollegeDeskShell data-testid="iadm07-college-desk" className="p-6">
      <CollegeDemoContextStrip screenLabel="Security" />
      <DeskPageHeader
        eyebrow={desk.eyebrow}
        title={desk.title}
        description="Published standards and institute posture counts only — no finding detail."
      />
      <section data-testid="iadm07-college-summary" className={`${collegeDeskSectionClass} space-y-2`}>
        <p data-testid="iadm07-scope-tenant" className="text-sm">
          Scope: {String(summary?.scopeTenantId ?? '')}
        </p>
        <p data-testid="iadm07-published-count" className="text-sm">
          Published standards: {String(summary?.publishedStandardsCount ?? '—')}
        </p>
        <pre className="rounded bg-cx-canvas p-3 text-xs">{JSON.stringify(summary?.indicators ?? summary, null, 2)}</pre>
      </section>
      <section data-testid="iadm07-college-standards" className={collegeDeskSectionClass}>
        <h2 className="mb-2 text-lg font-medium">Published standards</h2>
        <ul className="space-y-2 text-sm">
          {standards.map((row) => (
            <li key={String(row.id)} data-testid={`iadm07-college-standard-${row.code}`}>
              {String(row.code)} — {String(row.title)} v{String(row.versionNo ?? 1)} · {String(row.status)}
            </li>
          ))}
        </ul>
      </section>
    </CollegeDeskShell>
  );
}