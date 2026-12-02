'use client';

import { useEffect, useState } from 'react';
import { AccessDeskChrome } from '../access-shell';
import { collegeDeskSectionClass } from '../../college-desk-chrome';
import { CADM03_STATE_COPY, Cadm03StateBanner } from '@/components/cadm/Cadm03UiStates';

type AuditRow = {
  auditReference?: string;
  time?: string;
  action?: string;
  summary?: string;
  outcome?: string;
  actor?: string;
};

export default function CollegeAccessAuditPage() {
  const [loading, setLoading] = useState(true);
  const [forbidden, setForbidden] = useState(false);
  const [items, setItems] = useState<AuditRow[]>([]);
  const [error, setError] = useState<string | null>(null);
  const [prefix, setPrefix] = useState('CADM03_');

  async function load() {
    setLoading(true);
    try {
      const q = prefix.trim() ? `?view=audit&actionPrefix=${encodeURIComponent(prefix.trim())}` : '?view=audit';
      const res = await fetch(`/api/college/access${q}`, { cache: 'no-store' });
      const body = await res.json().catch(() => ({}));
      if (res.status === 403) {
        setForbidden(true);
        setError(String(body.detail || CADM03_STATE_COPY.forbidden));
        return;
      }
      if (!res.ok) {
        setError(String(body.detail || CADM03_STATE_COPY.network));
        return;
      }
      setItems(Array.isArray(body.items) ? body.items : []);
      setError(null);
    } catch {
      setError(CADM03_STATE_COPY.network);
    } finally {
      setLoading(false);
    }
  }

  useEffect(() => {
    void load();
  }, [prefix]);

  return (
    <AccessDeskChrome deskKey="access-audit">
      <section data-testid="cadm03-audit-trail" className={`${collegeDeskSectionClass} space-y-4 p-4`}>
        <h2 className="text-lg font-medium text-slate-900">CADM-03 audit trail</h2>
        <p className="text-xs text-slate-500">College-scoped shared audit (CADM03_* actions). References only — no personal values.</p>
        <label className="flex items-center gap-2 text-sm">
          <span className="text-slate-600">Action prefix</span>
          <input
            data-testid="cadm03-audit-filter-prefix"
            value={prefix}
            onChange={(e) => setPrefix(e.target.value)}
            className="rounded border border-slate-200 px-2 py-1 font-mono text-xs"
          />
        </label>
        {loading && <p>{CADM03_STATE_COPY.loading}</p>}
        {forbidden && <Cadm03StateBanner state="forbidden" testId="cadm03-audit-forbidden" message={error || ''} />}
        {!loading && !forbidden && error && (
          <Cadm03StateBanner state="unavailable" testId="cadm03-audit-error" message={error} />
        )}
        {!loading && !forbidden && !error && items.length === 0 && (
          <Cadm03StateBanner state="empty" testId="cadm03-audit-empty" message="No CADM-03 audit events in this college yet." />
        )}
        {!loading && !forbidden && items.length > 0 && (
          <table className="w-full text-left text-sm">
            <thead>
              <tr className="border-b text-xs uppercase text-slate-500">
                <th className="py-2 pr-4">Time</th>
                <th className="py-2 pr-4">Action</th>
                <th className="py-2 pr-4">Outcome</th>
                <th className="py-2">Actor ref</th>
              </tr>
            </thead>
            <tbody>
              {items.map((row) => (
                <tr key={row.auditReference || row.time} className="border-b border-slate-100">
                  <td className="py-2 pr-4 text-xs text-slate-600">{row.time || '—'}</td>
                  <td className="py-2 pr-4 font-mono text-xs">{row.action || row.summary}</td>
                  <td className="py-2 pr-4">{row.outcome || '—'}</td>
                  <td className="py-2 font-mono text-xs break-all">{row.actor || '—'}</td>
                </tr>
              ))}
            </tbody>
          </table>
        )}
      </section>
    </AccessDeskChrome>
  );
}