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

/**
 * IADM-06 Institution Analytics Desk (US-003, US-007).
 */
export default function InstitutionAnalyticsPage() {
  const desk = getInstitutionIadmDeskMeta('iadm06-institution');
  const [overview, setOverview] = useState<Record<string, unknown> | null>(null);
  const [exports, setExports] = useState<Array<Record<string, unknown>>>([]);
  const [error, setError] = useState<string | null>(null);
  const [actionMsg, setActionMsg] = useState<string | null>(null);
  const [loading, setLoading] = useState(true);

  const load = async () => {
    setLoading(true);
    setError(null);
    try {
      const [o, e] = await Promise.all([
        fetch('/api/institution/analytics?view=overview'),
        fetch('/api/institution/analytics?view=exports'),
      ]);
      const oBody = await o.json();
      const eBody = await e.json();
      if (o.status === 403) {
        setError(oBody.detail || 'You do not have access to this view');
        return;
      }
      if (!o.ok) throw new Error(oBody.detail || 'Unavailable');
      setOverview(oBody);
      setExports(Array.isArray(eBody.items) ? eBody.items : []);
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Failed to load');
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    void load();
  }, []);

  const exportOwn = async () => {
    setActionMsg(null);
    const res = await fetch('/api/institution/analytics', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ scopeType: 'INSTITUTE' }),
    });
    const body = await res.json();
    if (!res.ok) {
      setActionMsg(body.detail || 'Export refused');
      return;
    }
    setActionMsg(`Export ${body.status}: ${body.id}`);
    await load();
  };

  const deskHeader = (
    <>
      <InstitutionIadmDemoContextStrip meta={desk} />
      <DeskPageHeader eyebrow={desk.eyebrow} title={desk.title} description={desk.description} badge={desk.badge} />
    </>
  );

  if (loading) {
    return (
      <InstitutionIadmDeskShell data-testid="iadm06-institution-desk" className="p-6">
        {deskHeader}
        <p className="text-sm text-cx-muted">Loading…</p>
      </InstitutionIadmDeskShell>
    );
  }

  if (error) {
    return (
      <InstitutionIadmDeskShell data-testid="iadm06-institution-desk" className="space-y-3 p-6">
        {deskHeader}
        <NoticeBanner kind="access-denied" data-testid="iadm06-access-denied">
          {error}
        </NoticeBanner>
      </InstitutionIadmDeskShell>
    );
  }

  const metrics = (overview?.metrics || {}) as Record<
    string,
    { status?: string; groups?: Array<{ key?: string; count?: number }> }
  >;

  return (
    <InstitutionIadmDeskShell data-testid="iadm06-institution-desk" className="space-y-6 p-6">
      {deskHeader}
      <NoticeBanner kind="demo" data-testid="iadm06-inst-demo-banner">
        DEMO ONLY — own-institute aggregates only. No cross-institute comparison.
      </NoticeBanner>
      <p data-testid="iadm06-scope-tenant" className="text-sm text-cx-ink">
        Scope: {String(overview?.scopeTenantId || '')}
      </p>
      {overview?.demoValuesLabel ? (
        <NoticeBanner kind="demo" data-testid="iadm06-demo-values-label">
          {String(overview.demoValuesLabel)}
        </NoticeBanner>
      ) : null}
      <section data-testid="iadm06-institute-metrics" className={`${institutionIadmSectionClass} space-y-3`}>
        {Object.keys(metrics).map((code) => (
          <div key={code} data-testid={`iadm06-metric-${code}`}>
            <h3 className="font-medium text-cx-ink">{code}</h3>
            <p className="text-sm text-cx-muted">Status: {metrics[code].status}</p>
            <ul className="list-disc pl-5 text-sm text-cx-ink">
              {(metrics[code].groups || []).map((g, i) => (
                <li key={i}>
                  {g.key}: {g.count}
                </li>
              ))}
            </ul>
          </div>
        ))}
      </section>
      <section data-testid="iadm06-institute-export" className={`${institutionIadmSectionClass} space-y-2`}>
        <button
          type="button"
          data-testid="iadm06-export-request"
          className="rounded-xl bg-cx-primary px-3 py-2 text-sm font-medium text-white shadow-cx-sm hover:bg-cx-primary-strong"
          onClick={() => void exportOwn()}
        >
          Export aggregate summary
        </button>
        {actionMsg ? <p data-testid="iadm06-action-msg" className="text-sm text-cx-muted">{actionMsg}</p> : null}
        <ul className="text-sm text-cx-ink">
          {exports.map((ex) => (
            <li key={String(ex.id)}>
              {String(ex.id)} · {String(ex.status)}
            </li>
          ))}
        </ul>
      </section>
    </InstitutionIadmDeskShell>
  );
}