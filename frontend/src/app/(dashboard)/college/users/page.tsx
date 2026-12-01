'use client';

import { useEffect, useState } from 'react';
import Link from 'next/link';
import { UsersDeskChrome } from './users-shell';
import { collegeDeskSectionClass } from '../college-desk-chrome';

type OverviewPayload = {
  collegeId?: string;
  collegeName?: string | null;
  viewerRole?: string;
  viewerPosture?: string;
  viewerReadOnly?: boolean;
  viewerLimitedScope?: boolean;
  handoverCompleted?: boolean;
  administrationAvailable?: boolean;
  administrationPrerequisite?: string;
  roleAssignmentAvailable?: boolean;
  roleAssignmentMessage?: string;
  itemCount?: number;
  release1Screens?: string[];
  unavailableScreens?: string[];
  errorCode?: string;
  detail?: string;
};

/**
 * CADM-02 S01 — User Administration Overview (US-015).
 * College context + posture + handover; no fake admin actions.
 */
export default function CollegeUsersOverviewPage() {
  const [state, setState] = useState<'loading' | 'unavailable' | 'forbidden' | 'loaded'>('loading');
  const [data, setData] = useState<OverviewPayload | null>(null);
  const [detail, setDetail] = useState<string>('Loading…');

  useEffect(() => {
    void (async () => {
      try {
        const res = await fetch('/api/college/users?view=overview', { cache: 'no-store' });
        const body = (await res.json().catch(() => ({}))) as OverviewPayload;
        if (res.status === 403) {
          setState('forbidden');
          setDetail(String(body.detail || 'You do not have access to this view'));
          setData(body);
          return;
        }
        if (!res.ok) {
          setState('unavailable');
          setDetail(String(body.detail || 'User administration service is not ready yet'));
          return;
        }
        setData(body);
        setState('loaded');
      } catch {
        setState('unavailable');
        setDetail('User administration service is not ready yet');
      }
    })();
  }, []);

  const handoverOk = data?.handoverCompleted === true;
  const adminAvailable = data?.administrationAvailable === true;
  const readOnly = data?.viewerReadOnly === true;

  return (
    <UsersDeskChrome
      deskKey="users"
      collegeName={data?.collegeName}
      collegeId={data?.collegeId}
      viewerPosture={data?.viewerPosture}
      administrationAvailable={adminAvailable}
      showAdminLinks={adminAvailable && !readOnly}
      readOnly={readOnly}
      banner={
        <>
          <div
            data-testid="cadm02-role-assignment-unavailable"
            className={`${collegeDeskSectionClass} border-amber-200 bg-amber-50 px-4 py-3 text-sm text-amber-950`}
          >
            {data?.roleAssignmentMessage || 'Role assignment is not available yet.'}
          </div>
          {state === 'loaded' && !handoverOk && (
            <div
              data-testid="cadm02-handover-absent"
              className={`${collegeDeskSectionClass} border-amber-300 bg-amber-50 px-4 py-3 text-sm text-amber-950`}
            >
              {data?.administrationPrerequisite ||
                'College handover is not complete for this institution'}
            </div>
          )}
        </>
      }
    >
      <section data-testid="cadm02-overview" className={`${collegeDeskSectionClass} space-y-4 p-4`}>
        {state === 'loading' && <p data-testid="cadm02-state-loading">Loading…</p>}
        {state === 'unavailable' && (
          <p data-testid="cadm02-state-unavailable">{detail}</p>
        )}
        {state === 'forbidden' && (
          <p data-testid="cadm02-state-forbidden">{detail}</p>
        )}
        {state === 'loaded' && data && (
          <>
            <div className="grid gap-3 sm:grid-cols-3">
              <div data-testid="cadm02-overview-college" className="rounded border border-slate-200 bg-white p-3">
                <p className="text-xs uppercase tracking-wide text-slate-500">College</p>
                <p className="mt-1 font-medium text-slate-900">
                  {data.collegeName || 'College name unavailable'}
                </p>
                <p className="mt-1 text-xs text-slate-500 break-all">{data.collegeId}</p>
              </div>
              <div data-testid="cadm02-overview-posture" className="rounded border border-slate-200 bg-white p-3">
                <p className="text-xs uppercase tracking-wide text-slate-500">Your posture</p>
                <p className="mt-1 font-medium text-slate-900">{data.viewerPosture || '—'}</p>
                <p className="mt-1 text-xs text-slate-500">{data.viewerRole || '—'}</p>
              </div>
              <div data-testid="cadm02-overview-handover" className="rounded border border-slate-200 bg-white p-3">
                <p className="text-xs uppercase tracking-wide text-slate-500">Handover</p>
                <p className="mt-1 font-medium text-slate-900">
                  {handoverOk ? 'Completed' : 'Not completed'}
                </p>
                <p className="mt-1 text-xs text-slate-500">
                  {adminAvailable
                    ? 'User administration is available for Release 1 screens.'
                    : 'Administration actions stay hidden until handover is completed.'}
                </p>
              </div>
            </div>

            <div data-testid="cadm02-overview-release1" className="rounded border border-slate-200 bg-white p-3">
              <p className="text-xs uppercase tracking-wide text-slate-500">Release 1</p>
              <p className="mt-2 text-sm text-slate-700">
                Available when administration is open: overview, user list, account details
                {readOnly ? '' : ', invite, account action'}, history. Role assignment (S06) is
                unavailable.
              </p>
              {adminAvailable && (
                <div className="mt-3 flex flex-wrap gap-2 text-sm">
                  <Link
                    data-testid="cadm02-overview-link-list"
                    href="/college/users/list"
                    className="rounded border border-[#1F6FEB]/40 bg-[#1F6FEB]/5 px-3 py-1.5 text-[#1F6FEB]"
                  >
                    Open user list
                  </Link>
                  {!readOnly && (
                    <Link
                      data-testid="cadm02-overview-link-invite"
                      href="/college/users/invite"
                      className="rounded border border-slate-200 bg-white px-3 py-1.5 text-slate-700"
                    >
                      Invite
                    </Link>
                  )}
                  <span data-testid="cadm02-overview-account-count" className="px-1 py-1.5 text-slate-500">
                    {typeof data.itemCount === 'number' ? `${data.itemCount} accounts in scope` : null}
                  </span>
                </div>
              )}
            </div>
          </>
        )}
      </section>
    </UsersDeskChrome>
  );
}
