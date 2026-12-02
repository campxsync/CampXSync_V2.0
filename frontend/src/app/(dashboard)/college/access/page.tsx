'use client';

import { useEffect, useState } from 'react';
import Link from 'next/link';
import { AccessDeskChrome } from './access-shell';
import { collegeDeskSectionClass } from '../college-desk-chrome';
import { CADM03_STATE_COPY, Cadm03StateBanner } from '@/components/cadm/Cadm03UiStates';

type OverviewPayload = {
  collegeId?: string;
  actorRole?: string;
  ceilingSource?: string;
  allowlistEmpty?: boolean;
  effectiveAllowlist?: string[];
  permissionKeys?: string[];
  offlineKeysForRole?: string[];
  assignmentApplyAvailable?: boolean;
  statusCounts?: Record<string, number>;
  pendingRequests?: number;
  awaitingApproval?: number;
  activeAssignments?: number;
  message?: string;
  detail?: string;
  errorCode?: string;
};

/** CADM-03 US-015 — Access overview (S1 read). */
export default function CollegeAccessOverviewPage() {
  const [state, setState] = useState<'loading' | 'unavailable' | 'forbidden' | 'loaded'>('loading');
  const [data, setData] = useState<OverviewPayload | null>(null);
  const [detail, setDetail] = useState<string>(CADM03_STATE_COPY.loading);

  useEffect(() => {
    void (async () => {
      setState('loading');
      try {
        const res = await fetch('/api/college/access?view=overview', { cache: 'no-store' });
        const body = (await res.json().catch(() => ({}))) as OverviewPayload;
        if (res.status === 403) {
          setState('forbidden');
          setDetail(String(body.detail || CADM03_STATE_COPY.forbidden));
          setData(body);
          return;
        }
        if (!res.ok) {
          setState('unavailable');
          setDetail(String(body.detail || CADM03_STATE_COPY.network));
          return;
        }
        setData(body);
        setState('loaded');
      } catch {
        setState('unavailable');
        setDetail(CADM03_STATE_COPY.network);
      }
    })();
  }, []);

  const allowlistEmpty = data?.allowlistEmpty === true;
  const ceilingNote = data?.ceilingSource || CADM03_STATE_COPY.ceiling;

  return (
    <AccessDeskChrome
      deskKey="access"
      collegeId={data?.collegeId}
      actorRole={data?.actorRole}
      banner={
        allowlistEmpty && state === 'loaded' ? (
          <Cadm03StateBanner
            state="unavailable"
            testId="cadm03-state-unavailable"
            message={CADM03_STATE_COPY.allowlistEmpty}
          />
        ) : null
      }
    >
      <section data-testid="cadm03-overview" className={`${collegeDeskSectionClass} space-y-4 p-4`}>
        {state === 'loading' && <p data-testid="cadm03-state-loading">{CADM03_STATE_COPY.loading}</p>}
        {state === 'unavailable' && (
          <Cadm03StateBanner state="unavailable" testId="cadm03-state-unavailable" message={detail} />
        )}
        {state === 'forbidden' && (
          <Cadm03StateBanner state="forbidden" testId="cadm03-forbidden" message={detail} />
        )}
        {state === 'loaded' && data && (
          <>
            <div className="grid gap-3 sm:grid-cols-2">
              <div data-testid="cadm03-overview-college" className="rounded border border-slate-200 bg-white p-3">
                <p className="text-xs uppercase tracking-wide text-slate-500">College</p>
                <p className="mt-1 break-all font-mono text-sm text-slate-900">{data.collegeId || '—'}</p>
              </div>
              <div data-testid="cadm03-overview-actor" className="rounded border border-slate-200 bg-white p-3">
                <p className="text-xs uppercase tracking-wide text-slate-500">Your role</p>
                <p className="mt-1 font-medium text-slate-900">{data.actorRole || '—'}</p>
              </div>
            </div>
            <div data-testid="cadm03-overview-ceiling" className="rounded border border-slate-200 bg-white p-3 text-sm">
              <p className="text-xs uppercase tracking-wide text-slate-500">Ceiling</p>
              <p className="mt-1 text-slate-800">{ceilingNote}</p>
            </div>
            <OverviewListPanel
              label="Effective allowlist"
              testId="cadm03-overview-allowlist"
              items={data.effectiveAllowlist}
              empty={allowlistEmpty}
            />
            <OverviewListPanel
              label="Your permission keys (offline matrix)"
              testId="cadm03-overview-keys"
              items={data.offlineKeysForRole}
            />
            <OverviewNotifications data={data} />
            <p className="text-sm text-slate-700">{data.message}</p>
            <div className="flex flex-wrap gap-2 text-sm">
              <Link
                data-testid="cadm03-overview-link-catalogue"
                href="/college/access/catalogue"
                className="rounded border border-[#1F6FEB]/40 bg-[#1F6FEB]/5 px-3 py-1.5 text-[#1F6FEB]"
              >
                Open role catalogue
              </Link>
              <Link
                data-testid="cadm03-overview-link-assignments"
                href="/college/access/assignments"
                className="rounded border border-slate-200 bg-white px-3 py-1.5 text-slate-700"
              >
                View assignments
              </Link>
            </div>
            {data.assignmentApplyAvailable === false && (
              <p className="text-xs text-slate-500">Apply-to-token is not available in this release (read only).</p>
            )}
          </>
        )}
      </section>
    </AccessDeskChrome>
  );
}

function OverviewNotifications({ data }: { data: OverviewPayload }) {
  const counts = data.statusCounts || {};
  const awaiting = Number(counts.AWAITING_APPROVAL || data.awaitingApproval || 0);
  const pending = Number(counts.PENDING || data.pendingRequests || 0);
  const active = Number(counts.ACTIVE || data.activeAssignments || 0);
  if (awaiting === 0 && pending === 0 && active === 0) return null;
  return (
    <div data-testid="cadm03-notification-queue" className="rounded border border-slate-200 bg-white p-3 text-sm">
      <p className="text-xs uppercase tracking-wide text-slate-500">In-app queue (this college)</p>
      <ul className="mt-2 list-inside list-disc text-slate-800">
        {awaiting > 0 && <li data-testid="cadm03-notify-awaiting">{awaiting} awaiting approval</li>}
        {pending > 0 && <li data-testid="cadm03-notify-pending">{pending} open requests</li>}
        {active > 0 && <li data-testid="cadm03-notify-active">{active} active assignments</li>}
      </ul>
    </div>
  );
}

function OverviewListPanel({
  label,
  testId,
  items,
  empty,
}: {
  label: string;
  testId: string;
  items?: string[];
  empty?: boolean;
}) {
  const list = Array.isArray(items) ? items : [];
  return (
    <div data-testid={testId} className="rounded border border-slate-200 bg-white p-3">
      <p className="text-xs uppercase tracking-wide text-slate-500">{label}</p>
      {empty ? (
        <p className="mt-2 text-sm text-amber-900">{CADM03_STATE_COPY.allowlistEmpty}</p>
      ) : list.length === 0 ? (
        <p className="mt-2 text-sm text-slate-600">—</p>
      ) : (
        <ul className="mt-2 list-inside list-disc text-sm text-slate-800">
          {list.map((k) => (
            <li key={k}>{k}</li>
          ))}
        </ul>
      )}
    </div>
  );
}