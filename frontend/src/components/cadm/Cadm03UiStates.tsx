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