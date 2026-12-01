'use client';

import { useEffect, useState } from 'react';
import Link from 'next/link';
import { UsersDeskChrome } from './users-shell';
import { collegeDeskSectionClass } from '../college-desk-chrome';
import {
  CADM02_STATE_COPY,
  Cadm02FaultSwitch,
  Cadm02StateBanner,
  useCadm02DevFault,
  withCadm02Fault,
} from '@/components/cadm/Cadm02UiStates';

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
  handoverMessage?: string;
  roleAssignmentAvailable?: boolean;
  roleAssignmentMessage?: string;
  itemCount?: number;
  release1Screens?: string[];
  unavailableScreens?: string[];
  errorCode?: string;
  detail?: string;
  nextStep?: string;
  requestReference?: string;
  action?: string;
};

/**
 * CADM-02 S01 — User Administration Overview (US-015 / US-031 states).
 */
export default function CollegeUsersOverviewPage() {
  const [fault, setFault] = useCadm02DevFault();
  const [state, setState] = useState<'loading' | 'unavailable' | 'forbidden' | 'loaded'>('loading');
  const [data, setData] = useState<OverviewPayload | null>(null);
  const [detail, setDetail] = useState<string>('Loading…');
  const [errorMeta, setErrorMeta] = useState<{
    nextStep?: string;
    requestReference?: string;
    action?: string;
  }>({});

  useEffect(() => {
    if (fault === 'loading') {
      setState('loading');
      setDetail(CADM02_STATE_COPY.loading);
      return;
    }
    if (fault === 'action-in-progress') {
      setState('loading');
      setDetail(CADM02_STATE_COPY.actionInProgress);
      return;
    }
    void (async () => {
      setState('loading');
      try {
        const res = await fetch(withCadm02Fault('/api/college/users?view=overview', fault), {
          cache: 'no-store',
        });
        const body = (await res.json().catch(() => ({}))) as OverviewPayload;
        setErrorMeta({
          nextStep: body.nextStep,
          requestReference: body.requestReference,
          action: body.action,
        });
        if (res.status === 403) {
          setState('forbidden');
          setDetail(String(body.detail || 'You do not have access to this view'));
          setData(body);
          return;
        }
        if (!res.ok) {
          setState('unavailable');
          setDetail(String(body.detail || CADM02_STATE_COPY.network));
          return;
        }
        setData(body);
        setState('loaded');
      } catch {
        setState('unavailable');
        setDetail(CADM02_STATE_COPY.network);
        setErrorMeta({});
      }
    })();
  }, [fault]);

  const handoverOk = data?.handoverCompleted === true;
  const adminAvailable = data?.administrationAvailable === true;
  const readOnly = data?.viewerReadOnly === true;
  const limited = data?.viewerLimitedScope === true;

  const forbiddenCode = String((data as OverviewPayload | null)?.errorCode || '');
  const showWrongCollege =
    state === 'forbidden' &&
    (/outside your college scope/i.test(detail) ||
      forbiddenCode === 'CADM02_SCOPE_VIOLATION' ||
      fault === 'wrong-college');
  const showRevoked =
    state === 'forbidden' &&
    (/authority for this action was withdrawn/i.test(detail) ||
      forbiddenCode === 'CADM02_AUTHORITY_REVOKED' ||
      fault === 'revoked');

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
          <Cadm02FaultSwitch fault={fault} onChange={setFault} />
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
              {data?.handoverMessage ||
                data?.administrationPrerequisite ||
                CADM02_STATE_COPY.handoverAbsent}
            </div>
          )}
          {readOnly ? (
            <Cadm02StateBanner
              state="read-only"
              testId="cadm02-state-readonly"
              message={CADM02_STATE_COPY.readOnly}
            />
          ) : null}
          {limited ? (
            <Cadm02StateBanner
              state="limited"
              testId="cadm02-state-limited"
              message={CADM02_STATE_COPY.limited}
            />
          ) : null}
        </>
      }
    >
      <section data-testid="cadm02-overview" className={`${collegeDeskSectionClass} space-y-4 p-4`}>
        {state === 'loading' && (
          <p data-testid="cadm02-state-loading">
            {fault === 'action-in-progress'
              ? CADM02_STATE_COPY.actionInProgress
              : CADM02_STATE_COPY.loading}
          </p>
        )}
        {state === 'unavailable' && (
          <Cadm02StateBanner
            state={
              fault === 'auth-unavailable'
                ? 'auth-unavailable'
                : fault === 'audit-unavailable'
                  ? 'audit-unavailable'
                  : 'unavailable'
            }
            testId={
              fault === 'auth-unavailable'
                ? 'cadm02-state-auth-unavailable'
                : fault === 'audit-unavailable'
                  ? 'cadm02-state-audit-unavailable'
                  : 'cadm02-state-unavailable'
            }
            message={detail}
            nextStep={errorMeta.nextStep}
            requestReference={errorMeta.requestReference}
            action={errorMeta.action}
          />
        )}
        {state === 'forbidden' && showWrongCollege && (
          <Cadm02StateBanner
            state="wrong-college"
            testId="cadm02-state-wrong-college"
            message={CADM02_STATE_COPY.wrongCollege}
            nextStep={errorMeta.nextStep}
            requestReference={errorMeta.requestReference}
            action={errorMeta.action}
          />
        )}
        {state === 'forbidden' && showRevoked && (
          <Cadm02StateBanner
            state="revoked"
            testId="cadm02-state-revoked"
            message={CADM02_STATE_COPY.revoked}
            nextStep={errorMeta.nextStep}
            requestReference={errorMeta.requestReference}
            action={errorMeta.action}
          />
        )}
        {state === 'forbidden' && !showWrongCollege && !showRevoked && (
          <Cadm02StateBanner
            state="forbidden"
            testId="cadm02-state-forbidden"
            message={detail}
            nextStep={errorMeta.nextStep}
            requestReference={errorMeta.requestReference}
            action={errorMeta.action}
          />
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
