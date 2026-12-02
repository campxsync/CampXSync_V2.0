'use client';

import { useEffect, useState } from 'react';
import { useSearchParams } from 'next/navigation';
import { AccessDeskChrome } from '../access-shell';
import { collegeDeskSectionClass } from '../../college-desk-chrome';
import { CADM03_STATE_COPY, Cadm03StateBanner } from '@/components/cadm/Cadm03UiStates';

type EffectiveRole = {
  roleCode?: string;
  status?: string;
  validFrom?: string | null;
  validTo?: string | null;
};

type EffectivePayload = {
  collegeId?: string;
  subjectUserId?: string;
  roles?: EffectiveRole[];
  activeAssignments?: EffectiveRole[];
  pendingRequests?: EffectiveRole[];
  targetAccountActive?: boolean;
  schemaReady?: boolean;
  detail?: string;
  errorCode?: string;
};

/** CADM-03 US-014 — Effective access for a subject user. */
export default function CollegeAccessEffectivePage() {
  const searchParams = useSearchParams();
  const subjectUserId = searchParams.get('subjectUserId') || '';
  const [inputId, setInputId] = useState(subjectUserId);
  const [loading, setLoading] = useState(false);
  const [forbidden, setForbidden] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [payload, setPayload] = useState<EffectivePayload | null>(null);

  useEffect(() => {
    if (!subjectUserId) return;
    setInputId(subjectUserId);
    void load(subjectUserId);
  }, [subjectUserId]);

  async function load(id: string) {
    if (!id.trim()) {
      setError('Enter a subject user ID to load effective access.');
      setPayload(null);
      return;
    }
    setLoading(true);
    setForbidden(false);
    setError(null);
    try {
      const res = await fetch(
        `/api/college/access?view=effective&subjectUserId=${encodeURIComponent(id.trim())}`,
        { cache: 'no-store' }
      );
      const body = (await res.json().catch(() => ({}))) as EffectivePayload;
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
    } catch {
      setError(CADM03_STATE_COPY.network);
      setPayload(null);
    } finally {
      setLoading(false);
    }
  }

  const roles = Array.isArray(payload?.roles)
    ? payload.roles
    : [...(Array.isArray(payload?.activeAssignments) ? payload.activeAssignments : []), ...(Array.isArray(payload?.pendingRequests) ? payload.pendingRequests : [])];
  const schemaReady = payload?.schemaReady !== false;

  return (
    <AccessDeskChrome deskKey="access-effective" collegeId={payload?.collegeId}>
      <section data-testid="cadm03-effective-access" className={`${collegeDeskSectionClass} space-y-4 p-4`}>
        <form
          className="flex flex-wrap items-end gap-2"
          onSubmit={(e) => {
            e.preventDefault();
            void load(inputId);
          }}
        >
          <label className="flex flex-col text-xs text-slate-600">
            Subject user ID
            <input
              data-testid="cadm03-effective-subject-input"
              value={inputId}
              onChange={(e) => setInputId(e.target.value)}
              className="mt-1 min-w-[18rem] rounded border border-slate-200 px-2 py-1.5 font-mono text-sm"
              placeholder="UUID"
            />
          </label>
          <button
            type="submit"
            data-testid="cadm03-effective-load"
            className="rounded border border-[#1F6FEB]/40 bg-[#1F6FEB]/5 px-3 py-1.5 text-sm text-[#1F6FEB]"
          >
            Load effective access
          </button>
        </form>
        {loading && <p>{CADM03_STATE_COPY.loading}</p>}
        {forbidden && <Cadm03StateBanner state="forbidden" testId="cadm03-forbidden" message={error || ''} />}
        {!loading && !forbidden && error && (
          <Cadm03StateBanner state="unavailable" testId="cadm03-state-unavailable" message={error} />
        )}
        {!loading && !forbidden && !error && payload && !schemaReady && (
          <Cadm03StateBanner
            state="unavailable"
            testId="cadm03-state-unavailable"
            message={CADM03_STATE_COPY.schemaNotReady}
          />
        )}
        {!loading && !forbidden && !error && payload && payload.targetAccountActive === false && (
          <Cadm03StateBanner
            state="pending-activation"
            testId="cadm03-pending-activation-note"
            message="Account not yet active — recorded assignments wait for account activation and grant no effective access yet."
          />
        )}
        {!loading && !forbidden && !error && payload && schemaReady && roles.length === 0 && (
          <p className="text-sm text-slate-600">No active roles for this subject in college scope.</p>
        )}
        {!loading && !forbidden && !error && payload && roles.length > 0 && (
          <table className="w-full text-left text-sm">
            <thead>
              <tr className="border-b border-slate-200 text-xs uppercase text-slate-500">
                <th className="py-2 pr-4">Role</th>
                <th className="py-2 pr-4">Status</th>
                <th className="py-2 pr-4">Valid from</th>
                <th className="py-2">Valid to</th>
              </tr>
            </thead>
            <tbody>
              {roles.map((row, idx) => {
                const s = String(row.status || '').toUpperCase();
                return (
                  <tr key={`${row.roleCode}-${idx}`} className="border-b border-slate-100">
                    <td className="py-2 pr-4 font-mono">{row.roleCode || '—'}</td>
                    <td className="py-2 pr-4">
                      <span
                        data-testid="cadm03-pending-vs-active"
                        data-cadm03-assignment-status={s}
                        className={
                          s === 'ACTIVE'
                            ? 'rounded bg-emerald-100 px-2 py-0.5 text-xs font-medium text-emerald-950'
                            : 'rounded bg-slate-100 px-2 py-0.5 text-xs text-slate-700'
                        }
                      >
                        {s || '—'}
                      </span>
                    </td>
                    <td className="py-2 pr-4">{row.validFrom || '—'}</td>
                    <td className="py-2">{row.validTo || '—'}</td>
                  </tr>
                );
              })}
            </tbody>
          </table>
        )}
      </section>
    </AccessDeskChrome>
  );
}