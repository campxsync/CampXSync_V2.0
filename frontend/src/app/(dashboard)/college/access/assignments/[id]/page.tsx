'use client';

import { useEffect, useState } from 'react';
import { useParams } from 'next/navigation';
import Link from 'next/link';
import { AccessDeskChrome } from '../../access-shell';
import { collegeDeskSectionClass } from '../../../college-desk-chrome';
import { CADM03_STATE_COPY, Cadm03StateBanner } from '@/components/cadm/Cadm03UiStates';

type DetailPayload = {
  collegeId?: string;
  item?: {
    id?: string;
    subjectUserId?: string;
    roleCode?: string;
    status?: string;
    reason?: string | null;
    decisionReason?: string | null;
    decision?: {
      decision?: string;
      reason?: string | null;
      deciderUserId?: string | null;
      createdAt?: string | null;
    } | null;
    targetAccountActive?: boolean;
    wording?: string | null;
    validFrom?: string | null;
    validTo?: string | null;
  } | null;
  detail?: string;
  errorCode?: string;
};

/** CADM-03 US-013 — Assignment detail / history (read). */
export default function CollegeAccessAssignmentDetailPage() {
  const params = useParams();
  const assignmentId = String(params?.id || '');
  const [loading, setLoading] = useState(true);
  const [forbidden, setForbidden] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [payload, setPayload] = useState<DetailPayload | null>(null);

  useEffect(() => {
    if (!assignmentId) return;
    void (async () => {
      setLoading(true);
      try {
        const res = await fetch(
          `/api/college/access?view=detail&assignmentId=${encodeURIComponent(assignmentId)}`,
          { cache: 'no-store' }
        );
        const body = (await res.json().catch(() => ({}))) as DetailPayload;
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
  }, [assignmentId]);

  const item = payload?.item;
  const status = String(item?.status || '').toUpperCase();
  const pending = status === 'PENDING';
  const active = status === 'ACTIVE';

  return (
    <AccessDeskChrome deskKey="access-assignment-detail" collegeId={payload?.collegeId}>
      <section data-testid="cadm03-assignment-detail" className={`${collegeDeskSectionClass} space-y-4 p-4`}>
        <Link href="/college/access/assignments" className="text-sm text-[#1F6FEB] hover:underline">
          ← Back to assignments
        </Link>
        {loading && <p>{CADM03_STATE_COPY.loading}</p>}
        {forbidden && <Cadm03StateBanner state="forbidden" testId="cadm03-forbidden" message={error || ''} />}
        {!loading && !forbidden && error && (
          <Cadm03StateBanner state="unavailable" testId="cadm03-state-unavailable" message={error} />
        )}
        {!loading && !forbidden && !error && !item && (
          <p className="text-sm text-slate-600">Assignment not found or not in college scope.</p>
        )}
        {!loading && !forbidden && !error && item && (
          <dl className="space-y-3 text-sm">
            <div className="grid grid-cols-[10rem_1fr] gap-2">
              <dt className="text-slate-500">Assignment ID</dt>
              <dd className="break-all font-mono">{item.id}</dd>
            </div>
            <div className="grid grid-cols-[10rem_1fr] gap-2">
              <dt className="text-slate-500">Subject user</dt>
              <dd className="break-all font-mono text-xs">{item.subjectUserId || '—'}</dd>
            </div>
            <div className="grid grid-cols-[10rem_1fr] gap-2">
              <dt className="text-slate-500">Role</dt>
              <dd className="font-mono">{item.roleCode || '—'}</dd>
            </div>
            <div className="grid grid-cols-[10rem_1fr] gap-2 items-center">
              <dt className="text-slate-500">Status</dt>
              <dd>
                <span
                  data-testid="cadm03-pending-vs-active"
                  data-cadm03-assignment-status={status || 'UNKNOWN'}
                  className={
                    pending
                      ? 'rounded bg-amber-100 px-2 py-0.5 text-xs font-medium text-amber-950'
                      : active
                        ? 'rounded bg-emerald-100 px-2 py-0.5 text-xs font-medium text-emerald-950'
                        : 'rounded bg-slate-100 px-2 py-0.5 text-xs text-slate-700'
                  }
                >
                  {status || '—'}
                </span>
              </dd>
            </div>
            <div className="grid grid-cols-[10rem_1fr] gap-2">
              <dt className="text-slate-500">Valid from</dt>
              <dd>{item.validFrom || '—'}</dd>
            </div>
            <div className="grid grid-cols-[10rem_1fr] gap-2">
              <dt className="text-slate-500">Valid to</dt>
              <dd>{item.validTo || '—'}</dd>
            </div>
            <div className="grid grid-cols-[10rem_1fr] gap-2">
              <dt className="text-slate-500">Request reason</dt>
              <dd data-testid="cadm03-request-reason-value">{item.reason || '—'}</dd>
            </div>
            {(item.decision || item.decisionReason) ? (
              <>
                <div className="grid grid-cols-[10rem_1fr] gap-2">
                  <dt className="text-slate-500">Decision</dt>
                  <dd data-testid="cadm03-decision-status">{item.decision?.decision || status || '—'}</dd>
                </div>
                <div className="grid grid-cols-[10rem_1fr] gap-2">
                  <dt className="text-slate-500">Decision reason</dt>
                  <dd data-testid="cadm03-decision-reason" className="break-words">
                    {item.decisionReason || item.decision?.reason || '—'}
                  </dd>
                </div>
              </>
            ) : null}
            {item.targetAccountActive === false && active ? (
              <div
                data-testid="cadm03-pending-activation-note"
                className="rounded border border-amber-200 bg-amber-50 px-3 py-2 text-xs text-amber-950"
              >
                Assignment recorded — waits for account activation. No effective access until the account is activated.
              </div>
            ) : null}
          </dl>
        )}
        <div data-testid="cadm03-assignment-history" className="text-xs text-slate-500">
          History timeline is not available in Release 1 read screens.
        </div>
      </section>
    </AccessDeskChrome>
  );
}