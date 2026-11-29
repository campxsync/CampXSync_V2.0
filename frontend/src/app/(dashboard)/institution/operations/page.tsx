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

type Row = Record<string, unknown>;

function daysAgoIso(days: number): string {
  return new Date(Date.now() - days * 86400000).toISOString();
}

/**
 * IADM-08 Institution Operations desk (R03).
 */
export default function InstitutionOperationsPage() {
  const desk = getInstitutionIadmDeskMeta('iadm08-institution');
  const [rows, setRows] = useState<Row[]>([]);
  const [error, setError] = useState<string | null>(null);
  const [healthDenied, setHealthDenied] = useState<string | null>(null);
  const [from] = useState(daysAgoIso(14));
  const [to] = useState(new Date().toISOString());

  useEffect(() => {
    void (async () => {
      try {
        const q = new URLSearchParams({ view: 'audit-search', from, to });
        const res = await fetch(`/api/institution/operations?${q.toString()}`);
        const body = await res.json();
        if (!res.ok) {
          setError(body.detail || 'Unable to load institute activity');
          return;
        }
        setRows(Array.isArray(body.items) ? body.items : []);
      } catch (e) {
        setError(e instanceof Error ? e.message : 'Load failed');
      }
      const h = await fetch('/api/institution/operations?view=health-overview');
      const hb = await h.json();
      if (h.status === 403) {
        setHealthDenied(hb.detail || 'Health denied for institution desk');
      }
    })();
  }, [from, to]);

  return (
    <InstitutionIadmDeskShell data-testid="iadm08-institution-desk" className="max-w-5xl p-6">
      <InstitutionIadmDemoContextStrip meta={desk} />
      <DeskPageHeader
        eyebrow={desk.eyebrow}
        title={desk.title}
        description={desk.description}
        badge={desk.badge}
        titleTestId="iadm08-institution-title"
      />
      <NoticeBanner kind="demo" data-testid="iadm08-inst-demo-banner">
        DEMO ONLY — own-institute audit activity. Platform service health is not available here.
      </NoticeBanner>
      {error && (
        <p className="text-red-700" data-testid="iadm08-institution-error">
          {error}
        </p>
      )}
      {healthDenied && (
        <NoticeBanner kind="withheld" data-testid="iadm08-health-denied">
          {healthDenied}
        </NoticeBanner>
      )}
      <div className={`${institutionIadmSectionClass} overflow-x-auto`}>
        <table className="w-full text-left text-sm" data-testid="iadm08-institute-audit">
          <thead>
            <tr className="border-b border-cx-line">
              <th className="py-2 font-medium text-cx-muted">Time</th>
              <th className="font-medium text-cx-muted">Action</th>
              <th className="font-medium text-cx-muted">Outcome</th>
              <th className="font-medium text-cx-muted">Institute</th>
            </tr>
          </thead>
          <tbody>
            {rows.map((row) => (
              <tr
                key={String(row.eventId)}
                className="border-b border-cx-line/60"
                data-testid={`iadm08-inst-row-${row.eventId}`}
              >
                <td className="py-2 text-cx-ink">{String(row.eventTime || '')}</td>
                <td className="text-cx-ink">{String(row.action || '')}</td>
                <td className="text-cx-ink">{String(row.outcome || '')}</td>
                <td className="text-cx-ink">{String(row.institute || '')}</td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
    </InstitutionIadmDeskShell>
  );
}