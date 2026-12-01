'use client';

import { useEffect, useMemo, useState } from 'react';

/** Panel 8 / US-031 exact and required copy. */
export const CADM02_STATE_COPY = {
  loading: 'Loading…',
  actionInProgress: 'Working…',
  readOnly: 'Actions unavailable in read-only mode',
  limited: 'You can only manage users in your authorised categories',
  handoverAbsent: 'College handover is not complete for this institution',
  wrongCollege: 'This account is outside your college scope',
  revoked: 'Your authority for this action was withdrawn',
  authUnavailable: 'Sign-in services are temporarily unavailable. Try again shortly.',
  auditUnavailable: 'Audit services are temporarily unavailable. Try again shortly.',
  network: 'User administration is temporarily unavailable. Try again shortly.',
  noCategories: 'No authorised categories are available for this view.',
  validEmpty: 'No authorised staff or faculty accounts are in scope yet.',
  noSearchResults: 'No matching results for the current search or filter.',
} as const;

export type Cadm02DevFault =
  | ''
  | 'loading'
  | 'empty'
  | 'no-categories'
  | 'handover-absent'
  | 'wrong-college'
  | 'revoked'
  | 'auth-unavailable'
  | 'audit-unavailable'
  | 'network'
  | 'action-in-progress'
  | 'auth-ok-profile-fail'
  | 'profile-ok-auth-fail'
  | 'profile-fail';

const FAULT_OPTIONS: { value: Cadm02DevFault; label: string }[] = [
  { value: '', label: 'Default (live)' },
  { value: 'loading', label: 'Loading (client)' },
  { value: 'empty', label: 'Valid empty' },
  { value: 'no-categories', label: 'No authorised categories' },
  { value: 'handover-absent', label: 'Handover absent' },
  { value: 'wrong-college', label: 'Wrong college' },
  { value: 'revoked', label: 'Revoked authority' },
  { value: 'auth-unavailable', label: 'Auth unavailable' },
  { value: 'audit-unavailable', label: 'Audit unavailable' },
  { value: 'network', label: 'Network / service failure' },
  { value: 'action-in-progress', label: 'Action in progress (client)' },
  { value: 'auth-ok-profile-fail', label: 'US-028 Auth OK / profile fail' },
  { value: 'profile-ok-auth-fail', label: 'US-028 Profile OK / Auth fail' },
  { value: 'profile-fail', label: 'US-028 Profile fail (Auth not called)' },
];

export function useCadm02DevFault(): [Cadm02DevFault, (f: Cadm02DevFault) => void] {
  const initial = useMemo(() => {
    if (typeof window === 'undefined') return '' as Cadm02DevFault;
    const v = new URLSearchParams(window.location.search).get('fault') || '';
    return (FAULT_OPTIONS.some((o) => o.value === v) ? v : '') as Cadm02DevFault;
  }, []);
  const [fault, setFault] = useState<Cadm02DevFault>(initial);
  useEffect(() => {
    if (typeof window === 'undefined') return;
    const url = new URL(window.location.href);
    if (fault) url.searchParams.set('fault', fault);
    else url.searchParams.delete('fault');
    window.history.replaceState({}, '', url.toString());
  }, [fault]);
  return [fault, setFault];
}

/** DEV-only fault switch (US-031). */
export function Cadm02FaultSwitch({
  fault,
  onChange,
}: {
  fault: Cadm02DevFault;
  onChange: (f: Cadm02DevFault) => void;
}) {
  return (
    <div
      data-testid="cadm02-fault-switch"
      className="mb-3 flex flex-wrap items-center gap-2 rounded border border-dashed border-amber-300 bg-amber-50 px-3 py-2 text-xs text-amber-950"
    >
      <span className="font-medium">DEV fault switch</span>
      <select
        data-testid="cadm02-fault-select"
        value={fault}
        onChange={(e) => onChange(e.target.value as Cadm02DevFault)}
        className="rounded border border-amber-200 bg-white px-2 py-1"
      >
        {FAULT_OPTIONS.map((o) => (
          <option key={o.value || 'default'} value={o.value}>
            {o.label}
          </option>
        ))}
      </select>
    </div>
  );
}

export function Cadm02StateBanner({
  state,
  message,
  testId,
  nextStep,
  requestReference,
  action,
}: {
  state: string;
  message: string;
  testId: string;
  nextStep?: string | null;
  requestReference?: string | null;
  action?: string | null;
}) {
  return (
    <div
      data-testid={testId}
      data-cadm02-state={state}
      className="rounded border border-amber-200 bg-amber-50 px-3 py-2 text-sm text-amber-950"
    >
      <p>{message}</p>
      {action ? (
        <p className="mt-1 text-xs text-amber-900/80" data-testid="cadm02-error-action">
          Action: {action}
        </p>
      ) : null}
      {nextStep ? (
        <p className="mt-1 text-xs text-amber-900/80" data-testid="cadm02-error-next-step">
          Next: {nextStep}
        </p>
      ) : null}
      {requestReference ? (
        <p className="mt-1 font-mono text-xs text-amber-900/70" data-testid="cadm02-error-request-ref">
          Request reference: {requestReference}
        </p>
      ) : null}
    </div>
  );
}

/** Append fault to a college users API URL when it must reach the gateway. */
export function withCadm02Fault(url: string, fault: Cadm02DevFault): string {
  if (!fault || fault === 'loading' || fault === 'action-in-progress') return url;
  const join = url.includes('?') ? '&' : '?';
  return `${url}${join}fault=${encodeURIComponent(fault)}`;
}

/** US-032 — mutation blocked because authority was withdrawn after screen load. */
export function isCadm02AuthorityRevoked(body: {
  errorCode?: string | null;
  detail?: string | null;
  code?: string | null;
} | null | undefined): boolean {
  const code = String(body?.errorCode || body?.code || '');
  const detail = String(body?.detail || '');
  return (
    code === 'CADM02_AUTHORITY_REVOKED' ||
    /authority for this action was withdrawn/i.test(detail)
  );
}
