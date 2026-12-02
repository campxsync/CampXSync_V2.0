'use client';

import { useEffect, useState } from 'react';
import { AccessDeskChrome } from '../access-shell';
import { collegeDeskSectionClass } from '../../college-desk-chrome';
import { CADM03_STATE_COPY, Cadm03StateBanner } from '@/components/cadm/Cadm03UiStates';

type CatalogueRow = {
  id?: string;
  roleCode?: string;
  displayName?: string | null;
  approvalRequired?: boolean;
  collegeId?: string | null;
};

type CataloguePayload = {
  collegeId?: string;
  collection?: string;
  items?: CatalogueRow[];
  detail?: string;
  errorCode?: string;
};

/** CADM-03 US-011 — Role catalogue. */
export default function CollegeAccessCataloguePage() {
  const [loading, setLoading] = useState(true);
  const [forbidden, setForbidden] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [payload, setPayload] = useState<CataloguePayload | null>(null);

  useEffect(() => {
    void (async () => {
      setLoading(true);
      try {
        const res = await fetch('/api/college/access?view=catalogue', { cache: 'no-store' });
        const body = (await res.json().catch(() => ({}))) as CataloguePayload;
        if (res.status === 403) {
          setForbidden(true);
          setError(String(body.detail || CADM03_STATE_COPY.forbidden));
          return;
        }
        if (!res.ok) {
          setError(String(body.detail || CADM03_STATE_COPY.network));
          setPayload(body);
          return;
        }
        setPayload(body);
        setError(null);
      } catch {
        setError(CADM03_STATE_COPY.network);
      } finally {
        setLoading(false);
      }
    })();
  }, []);

  const items = Array.isArray(payload?.items) ? payload.items : [];

  return (
    <AccessDeskChrome deskKey="access-catalogue" collegeId={payload?.collegeId}>
      <section data-testid="cadm03-catalogue" className={`${collegeDeskSectionClass} space-y-4 p-4`}>
        {loading && <p>{CADM03_STATE_COPY.loading}</p>}
        {forbidden && <Cadm03StateBanner state="forbidden" testId="cadm03-forbidden" message={error || ''} />}
        {!loading && !forbidden && error && (
          <Cadm03StateBanner state="unavailable" testId="cadm03-state-unavailable" message={error} />
        )}
        {!loading && !forbidden && !error && items.length === 0 && (
          <Cadm03StateBanner
            state="empty"
            testId="cadm03-state-unavailable"
            message={CADM03_STATE_COPY.validEmptyCatalogue}
          />
        )}
        {!loading && !forbidden && !error && items.length > 0 && (
          <table className="w-full text-left text-sm">
            <thead>
              <tr className="border-b border-slate-200 text-xs uppercase text-slate-500">
                <th className="py-2 pr-4">Role</th>
                <th className="py-2 pr-4">Display name</th>
                <th className="py-2">Approval</th>
              </tr>
            </thead>
            <tbody>
              {items.map((row) => (
                <tr key={row.id || row.roleCode} className="border-b border-slate-100">
                  <td className="py-2 pr-4 font-mono text-slate-800">{row.roleCode || '—'}</td>
                  <td className="py-2 pr-4">{row.displayName || '—'}</td>
                  <td className="py-2">{row.approvalRequired ? 'Required' : 'Not required'}</td>
                </tr>
              ))}
            </tbody>
          </table>
        )}
      </section>
    </AccessDeskChrome>
  );
}