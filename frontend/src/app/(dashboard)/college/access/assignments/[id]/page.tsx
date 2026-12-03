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
    history?: Array<{
      id?: string;
      fromStatus?: string | null;
      toStatus?: string | null;
      actorUserId?: string | null;
      note?: string | null;
      createdAt?: string | null;
    }>;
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
  const pending = status === 'PENDING' || status === 'SUBMITTED' || status === 'VALIDATED' || status === 'AWAITING_APPROVAL' || status === 'APPROVED' || status === 'APPLYING';
  const active = status === 'ACTIVE';
  const expired = status === 'EXPIRED';
  const history = Array.isArray(item?.history) ? item.history : [];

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
                        : expired
                          ? 'rounded bg-rose-100 px-2 py-0.5 text-xs font-medium text-rose-900'
                          : 'rounded bg-slate-100 px-2 py-0.5 text-xs text-slate-700'
                  }
                >
                  {expired ? 'Expired' : status || '—'}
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
        <div data-testid="cadm03-assignment-history" className="border-t border-slate-100 pt-4 space-y-3">
          <h3 className="text-sm font-medium text-slate-900">Status history</h3>
          {history.length === 0 ? (
            <p className="text-xs text-slate-500">No status transitions recorded yet.</p>
          ) : (
            <ol className="relative border-l border-slate-200 ml-2 space-y-3">
              {history.map((h, idx) => (
                <li
                  key={h.id || `${h.toStatus}-${idx}`}
                  data-testid={`cadm03-history-step-${idx}`}
                  className="ml-4"
                >
                  <span className="absolute -left-1.5 mt-1.5 h-3 w-3 rounded-full border border-white bg-[#1F6FEB]" />
                  <div className="flex flex-wrap items-center gap-2 text-xs">
                    <span className="font-mono font-medium text-slate-900">
                      {h.fromStatus ? `${h.fromStatus} → ` : ''}
                      {h.toStatus || '—'}
                    </span>
                    <span className="text-slate-400">•</span>
                    <span className="text-slate-500">{h.createdAt || '—'}</span>
                  </div>
                  {h.note ? <p className="mt-0.5 text-xs text-slate-700">{h.note}</p> : null}
                  {h.actorUserId ? (
                    <p className="mt-0.5 font-mono text-[11px] text-slate-400">Actor: {h.actorUserId}</p>
                  ) : null}
                </li>
              ))}
            </ol>
          )}
        </div>
      </section>
    </AccessDeskChrome>
  );
}