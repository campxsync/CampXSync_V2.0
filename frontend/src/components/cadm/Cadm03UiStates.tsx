'use client';

export const CADM03_STATE_COPY = {
  loading: 'Loading…',
  network: 'Roles and access is temporarily unavailable. Try again shortly.',
  forbidden: 'You do not have access to this view',
  allowlistEmpty: 'No roles are available on the college allowlist yet.',
  ceiling: 'Role ceiling limits which roles can be assigned in this college.',
  validEmptyCatalogue: 'No catalogue roles are in scope yet.',
  validEmptyAssignments: 'No role assignments are recorded for this college yet.',
  schemaNotReady: 'Access data will appear when the cadm03 schema is deployed.',
} as const;

/** Map gateway error codes to safe user-facing copy (US-040). */
export function cadm03ErrorMessage(body: { errorCode?: string; detail?: string } | null | undefined): string {
  const code = String(body?.errorCode || '');
  const detail = body?.detail;
  switch (code) {
    case 'CADM03_SELF_ASSIGN':
      return 'You cannot request a role for yourself.';
    case 'CADM03_SOD_VIOLATION':
      return 'Requester, approver, and target must be different people.';
    case 'CADM03_SCOPE_VIOLATION':
      return 'That action is outside your college scope.';
    case 'CADM03_CEILING':
    case 'CADM03_ALLOWLIST_DENY':
      return 'That role is outside your assignment authority.';
    case 'CADM03_ALLOWLIST_EMPTY':
      return CADM03_STATE_COPY.allowlistEmpty;
    case 'CADM03_DUPLICATE_REQUEST':
      return 'An open request already exists for this person and role.';
    case 'CADM03_LAST_ADMIN':
      return 'You cannot revoke the last active College Admin.';
    case 'CADM03_STATUS_CONFLICT':
      return detail || 'This request or assignment was updated concurrently. Reload and try again.';
    case 'CADM03_BAD_REQUEST':
      return detail || 'Please check the required fields and try again.';
    case 'CADM03_UNCONFIRMED':
      return 'This change is unconfirmed — access is not active until confirmed.';
    case 'CADM03_FORBIDDEN':
    case 'FORBIDDEN':
      return detail || CADM03_STATE_COPY.forbidden;
    case 'CADM03_R08_REFUSED':
    case 'CADM03_R28_REFUSED':
    case 'CADM03_R03_REFUSED':
      return 'Your role cannot use college roles and access.';
    default:
      return detail || CADM03_STATE_COPY.network;
  }
}

export function Cadm03StateBanner({
  state,
  message,
  testId,
}: {
  state: string;
  message: string;
  testId: string;
}) {
  return (
    <div
      data-testid={testId}
      data-cadm03-state={state}
      className="rounded border border-amber-200 bg-amber-50 px-3 py-2 text-sm text-amber-950"
    >
      <p>{message}</p>
    </div>
  );
}