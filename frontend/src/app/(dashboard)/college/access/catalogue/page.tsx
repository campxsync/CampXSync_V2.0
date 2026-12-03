'use client';

import { useEffect, useState } from 'react';
import { BookOpen, Shield, CheckCircle2 } from 'lucide-react';
import { AccessDeskChrome } from '../access-shell';
import { CADM03_STATE_COPY, Cadm03StateBanner } from '@/components/cadm/Cadm03UiStates';

type CatalogueRow = {
  id?: string;
  roleCode?: string;
  displayName?: string | null;
  assignableByMe?: boolean;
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

/** CADM-03 US-011 — Role catalogue (S02 Stitch layout). */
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
  const assignableCount = items.filter((r) => r.assignableByMe).length;

  return (
    <AccessDeskChrome
      deskKey="access-catalogue"
      collegeId={payload?.collegeId}
      eyebrow="IADM-03 CEILING · OWN COLLEGE ONLY"
    >
      <section data-testid="cadm03-catalogue" className="space-y-6">
        {loading && <p className="text-sm text-slate-600">{CADM03_STATE_COPY.loading}</p>}
        {forbidden && <Cadm03StateBanner state="forbidden" testId="cadm03-forbidden" message={error || ''} />}
        {!loading && !forbidden && error && (
          <Cadm03StateBanner state="unavailable" testId="cadm03-state-unavailable" message={error} />
        )}

        {!loading && !forbidden && !error && (
          <div className="grid gap-4 sm:grid-cols-3">
            <div className="rounded-2xl border border-slate-200/80 bg-white p-5 shadow-sm">
              <div className="flex items-center justify-between">
                <p className="text-[11px] font-semibold uppercase tracking-wider text-slate-500">Total governed roles</p>
                <BookOpen className="h-4 w-4 text-slate-400" />
              </div>
              <p className="mt-2 text-3xl font-bold tracking-tight text-slate-900">{items.length}</p>
              <p className="mt-1 text-xs text-slate-500">Inside IADM-03 ceiling</p>
            </div>
            <div className="rounded-2xl border border-slate-200/80 bg-white p-5 shadow-sm">
              <div className="flex items-center justify-between">
                <p className="text-[11px] font-semibold uppercase tracking-wider text-slate-500">Assignable by you</p>
                <CheckCircle2 className="h-4 w-4 text-emerald-600" />
              </div>
              <p className="mt-2 text-3xl font-bold tracking-tight text-slate-900">{assignableCount}</p>
              <p className="mt-1 text-xs text-emerald-700">Allowlist &amp; ceiling enforced</p>
            </div>
            <div className="rounded-2xl border border-slate-200/80 bg-white p-5 shadow-sm">
              <div className="flex items-center justify-between">
                <p className="text-[11px] font-semibold uppercase tracking-wider text-slate-500">Ceiling mode</p>
                <Shield className="h-4 w-4 text-slate-400" />
              </div>
              <p className="mt-2 text-2xl font-bold tracking-tight text-slate-900">Read-Only</p>
              <p className="mt-1 text-xs text-slate-500">Governed by platform ceiling</p>
            </div>
          </div>
        )}

        {!loading && !forbidden && !error && items.length === 0 && (
          <Cadm03StateBanner
            state="empty"
            testId="cadm03-state-unavailable"
            message={CADM03_STATE_COPY.validEmptyCatalogue}
          />
        )}

        {!loading && !forbidden && !error && items.length > 0 && (
          <div className="rounded-2xl border border-slate-200/80 bg-white shadow-sm overflow-hidden">
            <div className="flex items-center justify-between border-b border-slate-100 px-6 py-4">
              <h2 className="text-sm font-bold text-slate-900">Registered Operator Roles</h2>
              <span className="text-xs text-slate-500">Showing {items.length} entries</span>
            </div>
            <div className="overflow-x-auto">
              <table className="w-full text-left text-sm">
                <thead>
                  <tr className="border-b border-slate-100 bg-slate-50/50 text-[11px] font-semibold uppercase tracking-wider text-slate-500">
                    <th className="px-6 py-3">Role code</th>
                    <th className="px-6 py-3">Display name</th>
                    <th className="px-6 py-3">Assignable by me</th>
                    <th className="px-6 py-3">Approval required</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-100">
                  {items.map((row) => (
                    <tr key={row.id || row.roleCode} className="hover:bg-slate-50/60">
                      <td className="px-6 py-3.5 font-mono font-semibold text-slate-900">{row.roleCode || '—'}</td>
                      <td className="px-6 py-3.5 text-slate-700">{row.displayName || '—'}</td>
                      <td className="px-6 py-3.5 text-slate-700">
                        {row.assignableByMe === undefined ? '—' : row.assignableByMe ? (
                          <span className="font-semibold text-slate-900">Yes</span>
                        ) : (
                          'No'
                        )}
                      </td>
                      <td className="px-6 py-3.5 text-slate-700">
                        {row.approvalRequired ? (
                          <span className="font-semibold text-slate-900">Yes</span>
                        ) : (
                          'No'
                        )}
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          </div>
        )}
      </section>
    </AccessDeskChrome>
  );
}
