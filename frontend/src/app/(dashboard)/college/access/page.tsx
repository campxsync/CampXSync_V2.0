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
      titleOverride="Access overview"
      subtitleOverride="Summary of college role requests, pending approvals, and active assignments."
      actions={
        <Link
          href="/college/access/request"
          className="inline-flex items-center gap-2 rounded-xl bg-[#1F6FEB] px-5 py-2.5 text-sm font-semibold text-white shadow-[0_2px_8px_rgba(31,111,235,0.25)] hover:bg-[#1F6FEB]/90 transition-all"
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
      <section data-testid="cadm03-overview" className="space-y-8">
        {state === 'loading' && <p data-testid="cadm03-state-loading" className="text-sm text-[#4A5568]">{CADM03_STATE_COPY.loading}</p>}
        {state === 'unavailable' && (
          <Cadm03StateBanner state="unavailable" testId="cadm03-state-unavailable" message={detail} />
        )}
        {state === 'forbidden' && (
          <Cadm03StateBanner state="forbidden" testId="cadm03-forbidden" message={detail} />
        )}
        {state === 'loaded' && data && (
          <>
            {/* Summary Metrics Strip matching Stitch S01 (border-y strip, no enclosing boxes) */}
            <div className="border-y border-[#E2E8F0]/60 bg-white/40 py-6 px-2">
              <div className="grid grid-cols-1 md:grid-cols-3 gap-8">
                <div className="flex flex-col">
                  <div className="mb-1 flex items-center justify-between">
                    <span className="text-xs font-semibold uppercase tracking-wider text-[#4A5568]">Pending requests</span>
                    <Hourglass className="h-5 w-5 text-[#4A5568]" />
                  </div>
                  <div className="flex items-baseline gap-2">
                    <span className="text-4xl font-bold text-[#1A202C]">{pending}</span>
                    <span className="text-xs font-medium text-[#4A5568]">open in workflow</span>
                  </div>
                </div>
                <div className="flex flex-col">
                  <div className="mb-1 flex items-center justify-between">
                    <span className="text-xs font-semibold uppercase tracking-wider text-[#4A5568]">Awaiting approval</span>
                    <Clock className="h-5 w-5 text-[#4A5568]" />
                  </div>
                  <div className="flex items-baseline gap-2">
                    <span className="text-4xl font-bold text-[#1A202C]">{awaiting}</span>
                    <span className="text-xs font-medium text-[#4A5568]">Requires R05 review</span>
                  </div>
                </div>
                <div className="flex flex-col">
                  <div className="mb-1 flex items-center justify-between">
                    <span className="text-xs font-semibold uppercase tracking-wider text-[#4A5568]">Active assignments</span>
                    <CheckCircle2 className="h-5 w-5 text-[#1F6FEB]" />
                  </div>
                  <div className="flex items-baseline gap-2">
                    <span className="text-4xl font-bold text-[#1A202C]">{active}</span>
                    <span className="text-xs font-semibold text-[#1F6FEB]">College-scoped</span>
                  </div>
                </div>
              </div>
            </div>

            {/* 2-column Stitch S01 body */}
            <div className="grid gap-8 lg:grid-cols-3">
              <div className="lg:col-span-2 space-y-6">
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
                  <p className="rounded-2xl bg-white p-4 text-xs text-[#4A5568] shadow-[0_1px_4px_rgba(0,0,0,0.02)]">
                    {data.message}
                  </p>
                ) : null}
                {data.assignmentApplyAvailable === false && (
                  <p className="text-xs text-[#4A5568]">Apply-to-token is not available in this release (read only).</p>
                )}
              </div>

              <aside className="space-y-6">
                {/* College Scope Guard card */}
                <div className="rounded-2xl bg-white p-6 shadow-[0_1px_4px_rgba(0,0,0,0.02)] space-y-4">
                  <div className="inline-flex h-10 w-10 items-center justify-center rounded-xl bg-[#E8F0FE] text-[#1F6FEB]">
                    <Shield className="h-5 w-5" />
                  </div>
                  <div className="space-y-1.5">
                    <h2 className="text-xl font-bold text-[#1A202C]">College Scope Guard</h2>
                    <p className="text-sm leading-relaxed text-[#4A5568]">
                      You are currently managing permissions restricted strictly to your assigned college scope. All role grants undergo verification against institutional ceiling policy.
                    </p>
                  </div>
                  <div className="space-y-2 border-t border-[#E2E8F0]/60 pt-4 text-xs">
                    <div data-testid="cadm03-overview-college" className="flex items-center justify-between gap-2">
                      <span className="font-semibold uppercase tracking-wider text-[#4A5568]">College</span>
                      <span className="truncate font-mono text-[#1A202C] max-w-[170px]">{data.collegeId || '—'}</span>
                    </div>
                    <div data-testid="cadm03-overview-actor" className="flex items-center justify-between gap-2">
                      <span className="font-semibold uppercase tracking-wider text-[#4A5568]">Your role</span>
                      <span className="font-semibold text-[#1A202C]">{data.actorRole || '—'}</span>
                    </div>
                    <div data-testid="cadm03-overview-ceiling" className="pt-1">
                      <span className="block font-semibold uppercase tracking-wider text-[#4A5568]">Ceiling</span>
                      <span className="mt-0.5 block text-[#1A202C]">{ceilingNote}</span>
                    </div>
                  </div>
                </div>

                {/* Quick Navigation card */}
                <div className="rounded-2xl bg-white p-6 shadow-[0_1px_4px_rgba(0,0,0,0.02)] space-y-3">
                  <h3 className="text-base font-bold text-[#1A202C]">Quick Navigation</h3>
                  <div className="space-y-1">
                    <Link
                      data-testid="cadm03-overview-link-catalogue"
                      href="/college/access/catalogue"
                      className="flex items-center justify-between rounded-xl px-3 py-2.5 text-sm font-medium text-[#4A5568] hover:bg-[#F4F7FB] hover:text-[#1A202C]"
                    >
                      <span className="flex items-center gap-2.5">
                        <BookOpen className="h-4 w-4 text-[#1F6FEB]" />
                        Role Catalogue
                      </span>
                      <ChevronRight className="h-4 w-4 text-slate-400" />
                    </Link>
                    <Link
                      data-testid="cadm03-overview-link-assignments"
                      href="/college/access/assignments"
                      className="flex items-center justify-between rounded-xl px-3 py-2.5 text-sm font-medium text-[#4A5568] hover:bg-[#F4F7FB] hover:text-[#1A202C]"
                    >
                      <span className="flex items-center gap-2.5">
                        <CheckCircle2 className="h-4 w-4 text-[#1F6FEB]" />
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
    <div data-testid="cadm03-notification-queue" className="rounded-2xl bg-white p-6 shadow-[0_1px_4px_rgba(0,0,0,0.02)]">
      <div className="flex items-center justify-between mb-4">
        <div>
          <h2 className="text-xl font-bold text-[#1A202C]">Recent activity</h2>
          <p className="text-sm text-[#4A5568]">Latest role assignment updates and pending approvals within your college.</p>
        </div>
        <Link href="/college/access/assignments" className="text-xs font-semibold text-[#1F6FEB] hover:underline">
          View all history
        </Link>
      </div>
      <ul className="divide-y divide-[#E2E8F0]/40 text-sm">
        {awaiting > 0 && (
          <li data-testid="cadm03-notify-awaiting" className="flex items-center justify-between py-3">
            <span className="inline-flex items-center gap-1.5 rounded-full bg-amber-100 px-2.5 py-1 text-xs font-semibold text-amber-800">
              <span className="h-1.5 w-1.5 rounded-full bg-amber-600" />
              Awaiting approval
            </span>
            <span className="font-semibold text-[#1A202C]">{awaiting}</span>
          </li>
        )}
        {pending > 0 && (
          <li data-testid="cadm03-notify-pending" className="flex items-center justify-between py-3">
            <span className="inline-flex items-center gap-1.5 rounded-full bg-amber-100 px-2.5 py-1 text-xs font-semibold text-amber-800">
              <span className="h-1.5 w-1.5 rounded-full bg-amber-600" />
              Open requests
            </span>
            <span className="font-semibold text-[#1A202C]">{pending}</span>
          </li>
        )}
        {active > 0 && (
          <li data-testid="cadm03-notify-active" className="flex items-center justify-between py-3">
            <span className="inline-flex items-center gap-1.5 rounded-full bg-emerald-100 px-2.5 py-1 text-xs font-semibold text-emerald-800">
              <span className="h-1.5 w-1.5 rounded-full bg-emerald-600" />
              Active assignments
            </span>
            <span className="font-semibold text-[#1A202C]">{active}</span>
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
    <div data-testid={testId} className="rounded-2xl bg-white p-6 shadow-[0_1px_4px_rgba(0,0,0,0.02)]">
      <p className="text-xs font-semibold uppercase tracking-wider text-[#4A5568]">{label}</p>
      {empty ? (
        <p className="mt-2 text-sm text-amber-900">{CADM03_STATE_COPY.allowlistEmpty}</p>
      ) : list.length === 0 ? (
        <p className="mt-2 text-sm text-[#4A5568]">—</p>
      ) : (
        <div className="mt-3 flex flex-wrap gap-2">
          {list.map((k) => (
            <span
              key={k}
              className="rounded-lg bg-[#F4F7FB] px-2.5 py-1 font-mono text-xs font-medium text-[#1A202C]"
            >
              {k}
            </span>
          ))}
        </div>
      )}
    </div>
  );
}
