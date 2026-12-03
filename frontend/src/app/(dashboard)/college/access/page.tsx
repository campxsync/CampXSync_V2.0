'use client';

import { useEffect, useState } from 'react';
import Link from 'next/link';
import { Shield, BookOpen, CheckCircle2, Clock, Hourglass, Plus, ChevronRight } from 'lucide-react';
import { AccessDeskChrome } from './access-shell';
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

/** CADM-03 US-015 — Access overview (S01 Stitch layout). */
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
  const counts = data?.statusCounts || {};
  const pending = Number(counts.PENDING ?? data?.pendingRequests ?? 0);
  const awaiting = Number(counts.AWAITING_APPROVAL ?? data?.awaitingApproval ?? 0);
  const active = Number(counts.ACTIVE ?? data?.activeAssignments ?? 0);

  return (
    <AccessDeskChrome
      deskKey="access"
      collegeId={data?.collegeId}
      actorRole={data?.actorRole}
      eyebrow="OWN COLLEGE ONLY"
      actions={
        <Link
          href="/college/access/request"
          className="inline-flex items-center gap-2 rounded-full border border-slate-200 bg-white px-4 py-2 text-sm font-semibold text-slate-900 shadow-sm hover:bg-slate-50"
        >
          <Plus className="h-4 w-4" />
          New request
        </Link>
      }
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
      <section data-testid="cadm03-overview" className="space-y-6">
        {state === 'loading' && <p data-testid="cadm03-state-loading" className="text-sm text-slate-600">{CADM03_STATE_COPY.loading}</p>}
        {state === 'unavailable' && (
          <Cadm03StateBanner state="unavailable" testId="cadm03-state-unavailable" message={detail} />
        )}
        {state === 'forbidden' && (
          <Cadm03StateBanner state="forbidden" testId="cadm03-forbidden" message={detail} />
        )}
        {state === 'loaded' && data && (
          <>
            {/* Top KPI row matching Stitch S01 */}
            <div className="grid gap-4 sm:grid-cols-3">
              <div className="rounded-2xl border border-slate-200/80 bg-white p-5 shadow-sm">
                <div className="flex items-center justify-between">
                  <p className="text-[11px] font-semibold uppercase tracking-wider text-slate-500">Pending requests</p>
                  <Hourglass className="h-4 w-4 text-slate-400" />
                </div>
                <div className="mt-2 flex items-baseline gap-2.5">
                  <span className="text-3xl font-bold tracking-tight text-slate-900">{pending}</span>
                  <span className="text-xs text-slate-500">open in workflow</span>
                </div>
              </div>
              <div className="rounded-2xl border border-slate-200/80 bg-white p-5 shadow-sm">
                <div className="flex items-center justify-between">
                  <p className="text-[11px] font-semibold uppercase tracking-wider text-slate-500">Awaiting approval</p>
                  <Clock className="h-4 w-4 text-slate-400" />
                </div>
                <div className="mt-2 flex items-baseline gap-2.5">
                  <span className="text-3xl font-bold tracking-tight text-slate-900">{awaiting}</span>
                  <span className="text-xs text-slate-500">Requires R05 review</span>
                </div>
              </div>
              <div className="rounded-2xl border border-slate-200/80 bg-white p-5 shadow-sm">
                <div className="flex items-center justify-between">
                  <p className="text-[11px] font-semibold uppercase tracking-wider text-slate-500">Active assignments</p>
                  <CheckCircle2 className="h-4 w-4 text-emerald-600" />
                </div>
                <div className="mt-2 flex items-baseline gap-2.5">
                  <span className="text-3xl font-bold tracking-tight text-slate-900">{active}</span>
                  <span className="text-xs font-medium text-emerald-700">College-scoped</span>
                </div>
              </div>
            </div>

            {/* 2-column Stitch S01 body */}
            <div className="grid gap-6 lg:grid-cols-[1fr_340px]">
              <div className="space-y-6">
                <OverviewNotifications awaiting={awaiting} pending={pending} active={active} />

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

                {data.message ? (
                  <p className="rounded-xl border border-slate-200/80 bg-slate-50/70 px-4 py-3 text-xs text-slate-600">
                    {data.message}
                  </p>
                ) : null}
                {data.assignmentApplyAvailable === false && (
                  <p className="text-xs text-slate-500">Apply-to-token is not available in this release (read only).</p>
                )}
              </div>

              <aside className="space-y-5">
                {/* College Scope Guard card */}
                <div className="rounded-2xl border border-slate-200/80 bg-white p-6 shadow-sm space-y-4">
                  <div className="inline-flex h-9 w-9 items-center justify-center rounded-xl bg-slate-100 text-slate-800">
                    <Shield className="h-5 w-5" />
                  </div>
                  <div className="space-y-1.5">
                    <h2 className="text-base font-bold text-slate-900">College Scope Guard</h2>
                    <p className="text-xs leading-relaxed text-slate-600">
                      You are currently managing permissions restricted strictly to your assigned college scope. All role grants undergo verification against institutional ceiling policy.
                    </p>
                  </div>
                  <div className="space-y-2 border-t border-slate-100 pt-3 text-xs">
                    <div data-testid="cadm03-overview-college" className="flex items-center justify-between gap-2">
                      <span className="font-semibold uppercase tracking-wider text-slate-400">College</span>
                      <span className="truncate font-mono text-slate-700 max-w-[170px]">{data.collegeId || '—'}</span>
                    </div>
                    <div data-testid="cadm03-overview-actor" className="flex items-center justify-between gap-2">
                      <span className="font-semibold uppercase tracking-wider text-slate-400">Your role</span>
                      <span className="font-semibold text-slate-900">{data.actorRole || '—'}</span>
                    </div>
                    <div data-testid="cadm03-overview-ceiling" className="pt-1">
                      <span className="block font-semibold uppercase tracking-wider text-slate-400">Ceiling</span>
                      <span className="mt-0.5 block text-slate-700">{ceilingNote}</span>
                    </div>
                  </div>
                </div>

                {/* Quick Navigation card */}
                <div className="rounded-2xl border border-slate-200/80 bg-white p-6 shadow-sm space-y-3">
                  <h3 className="text-sm font-bold text-slate-900">Quick Navigation</h3>
                  <div className="space-y-1">
                    <Link
                      data-testid="cadm03-overview-link-catalogue"
                      href="/college/access/catalogue"
                      className="flex items-center justify-between rounded-xl px-3 py-2.5 text-sm font-medium text-slate-700 hover:bg-slate-50"
                    >
                      <span className="flex items-center gap-2.5">
                        <BookOpen className="h-4 w-4 text-slate-500" />
                        Role Catalogue
                      </span>
                      <ChevronRight className="h-4 w-4 text-slate-400" />
                    </Link>
                    <Link
                      data-testid="cadm03-overview-link-assignments"
                      href="/college/access/assignments"
                      className="flex items-center justify-between rounded-xl px-3 py-2.5 text-sm font-medium text-slate-700 hover:bg-slate-50"
                    >
                      <span className="flex items-center gap-2.5">
                        <CheckCircle2 className="h-4 w-4 text-slate-500" />
                        View Assignments
                      </span>
                      <ChevronRight className="h-4 w-4 text-slate-400" />
                    </Link>
                  </div>
                </div>
              </aside>
            </div>
          </>
        )}
      </section>
    </AccessDeskChrome>
  );
}

function OverviewNotifications({ awaiting, pending, active }: { awaiting: number; pending: number; active: number }) {
  if (awaiting === 0 && pending === 0 && active === 0) return null;
  return (
    <div data-testid="cadm03-notification-queue" className="rounded-2xl border border-slate-200/80 bg-white p-6 shadow-sm">
      <div className="flex items-center justify-between border-b border-slate-100 pb-4">
        <div>
          <h2 className="text-base font-bold text-slate-900">Recent activity &amp; queue</h2>
          <p className="text-xs text-slate-500">Live role assignment counts within your college.</p>
        </div>
        <Link href="/college/access/assignments" className="text-xs font-semibold text-slate-700 hover:text-slate-900">
          View all assignments
        </Link>
      </div>
      <ul className="mt-4 divide-y divide-slate-100 text-sm">
        {awaiting > 0 && (
          <li data-testid="cadm03-notify-awaiting" className="flex items-center justify-between py-2.5">
            <span className="inline-flex items-center gap-2 rounded-full bg-amber-50 px-2.5 py-0.5 text-xs font-medium text-amber-800">
              <span className="h-1.5 w-1.5 rounded-full bg-amber-500" />
              Awaiting approval
            </span>
            <span className="font-semibold text-slate-900">{awaiting}</span>
          </li>
        )}
        {pending > 0 && (
          <li data-testid="cadm03-notify-pending" className="flex items-center justify-between py-2.5">
            <span className="inline-flex items-center gap-2 rounded-full bg-amber-50 px-2.5 py-0.5 text-xs font-medium text-amber-800">
              <span className="h-1.5 w-1.5 rounded-full bg-amber-500" />
              Open requests
            </span>
            <span className="font-semibold text-slate-900">{pending}</span>
          </li>
        )}
        {active > 0 && (
          <li data-testid="cadm03-notify-active" className="flex items-center justify-between py-2.5">
            <span className="inline-flex items-center gap-2 rounded-full bg-emerald-50 px-2.5 py-0.5 text-xs font-medium text-emerald-800">
              <span className="h-1.5 w-1.5 rounded-full bg-emerald-500" />
              Active assignments
            </span>
            <span className="font-semibold text-slate-900">{active}</span>
          </li>
        )}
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
    <div data-testid={testId} className="rounded-2xl border border-slate-200/80 bg-white p-6 shadow-sm">
      <p className="text-[11px] font-semibold uppercase tracking-wider text-slate-500">{label}</p>
      {empty ? (
        <p className="mt-2 text-sm text-amber-900">{CADM03_STATE_COPY.allowlistEmpty}</p>
      ) : list.length === 0 ? (
        <p className="mt-2 text-sm text-slate-600">—</p>
      ) : (
        <div className="mt-3 flex flex-wrap gap-2">
          {list.map((k) => (
            <span
              key={k}
              className="rounded-lg border border-slate-200 bg-slate-50 px-2.5 py-1 font-mono text-xs text-slate-800"
            >
              {k}
            </span>
          ))}
        </div>
      )}
    </div>
  );
}
