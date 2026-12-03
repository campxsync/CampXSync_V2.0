'use client';

import { useEffect, useState } from 'react';
import { BookOpen, Shield, CheckCircle2, Info } from 'lucide-react';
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
      titleOverride="Role catalogue"
      subtitleOverride="Roles from the IADM-03 ceiling — read only. Consult system governance for elevation requests."
    >
      <section data-testid="cadm03-catalogue" className="space-y-6">
        <div className="flex items-start gap-3 rounded-2xl bg-amber-50 p-4 shadow-[0_1px_4px_rgba(0,0,0,0.02)] text-amber-900">
          <Info className="mt-0.5 h-5 w-5 shrink-0 text-amber-700" />
          <div className="text-xs">
            <p className="font-semibold text-sm">Read-only catalogue — ceiling governed by IADM-03</p>
            <p className="mt-0.5 text-amber-800">Only roles within your college allowlist and ceiling may be requested or delegated.</p>
          </div>
        </div>

        {loading && <p className="text-sm text-[#4A5568]">{CADM03_STATE_COPY.loading}</p>}
        {forbidden && <Cadm03StateBanner state="forbidden" testId="cadm03-forbidden" message={error || ''} />}
        {!loading && !forbidden && error && (
          <Cadm03StateBanner state="unavailable" testId="cadm03-state-unavailable" message={error} />
        )}

        {!loading && !forbidden && !error && (
          <div className="grid gap-6 sm:grid-cols-3">
            <div className="rounded-2xl bg-white p-6 shadow-[0_1px_4px_rgba(0,0,0,0.02)]">
              <div className="flex items-center justify-between">
                <p className="text-xs font-semibold uppercase tracking-wider text-[#4A5568]">Total indexed roles</p>
                <BookOpen className="h-5 w-5 text-[#4A5568]" />
              </div>
              <p className="mt-2 text-3xl font-bold tracking-tight text-[#1A202C]">{items.length}</p>
              <p className="mt-1 text-xs text-[#4A5568]">Inside IADM-03 ceiling</p>
            </div>
            <div className="rounded-2xl bg-white p-6 shadow-[0_1px_4px_rgba(0,0,0,0.02)]">
              <div className="flex items-center justify-between">
                <p className="text-xs font-semibold uppercase tracking-wider text-[#4A5568]">Assignable by you</p>
                <CheckCircle2 className="h-5 w-5 text-emerald-600" />
              </div>
              <p className="mt-2 text-3xl font-bold tracking-tight text-[#1A202C]">{assignableCount}</p>
              <p className="mt-1 text-xs font-medium text-emerald-700">Allowlist &amp; ceiling enforced</p>
            </div>
            <div className="rounded-2xl bg-white p-6 shadow-[0_1px_4px_rgba(0,0,0,0.02)]">
              <div className="flex items-center justify-between">
                <p className="text-xs font-semibold uppercase tracking-wider text-[#4A5568]">Ceiling threshold</p>
                <Shield className="h-5 w-5 text-[#1F6FEB]" />
              </div>
              <p className="mt-2 text-2xl font-bold tracking-tight text-[#1A202C]">Read-Only</p>
              <p className="mt-1 text-xs text-[#4A5568]">Read-only enforced</p>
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
          <div className="rounded-2xl bg-white shadow-[0_1px_8px_rgba(0,0,0,0.02)] overflow-hidden">
            <div className="flex items-center justify-between border-b border-[#E2E8F0]/60 px-6 py-4">
              <h2 className="text-base font-bold text-[#1A202C]">Registered Operator Roles</h2>
              <span className="text-xs text-[#4A5568]">Showing {items.length} entries</span>
            </div>
            <div className="overflow-x-auto">
              <table className="w-full text-left text-sm">
                <thead>
                  <tr className="border-b border-[#E2E8F0] text-xs font-semibold uppercase tracking-wider text-[#4A5568]">
                    <th className="px-6 py-3.5">Role code</th>
                    <th className="px-6 py-3.5">Role name</th>
                    <th className="px-6 py-3.5">Assignable by me</th>
                    <th className="px-6 py-3.5">Approval required</th>
                    <th className="px-6 py-3.5">Available in release one</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-[#E2E8F0]/40">
                  {items.map((row) => (
                    <tr key={row.id || row.roleCode} className="hover:bg-[#F4F7FB]/60">
                      <td className="px-6 py-4 font-mono font-semibold text-[#1A202C]">{row.roleCode || '—'}</td>
                      <td className="px-6 py-4 text-[#4A5568]">{row.displayName || '—'}</td>
                      <td className="px-6 py-4 text-[#4A5568]">
                        {row.assignableByMe === undefined ? '—' : row.assignableByMe ? (
                          <span className="font-semibold text-[#1A202C]">Yes</span>
                        ) : (
                          'No'
                        )}
                      </td>
                      <td className="px-6 py-4 text-[#4A5568]">
                        {row.approvalRequired ? (
                          <span className="font-semibold text-[#1A202C]">Yes</span>
                        ) : (
                          'No'
                        )}
                      </td>
                      <td className="px-6 py-4 font-semibold text-[#1A202C]">Yes</td>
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
