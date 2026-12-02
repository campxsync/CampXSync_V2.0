'use client';

import { useEffect, useState } from 'react';
import { useParams } from 'next/navigation';
import Link from 'next/link';
import { UsersDeskChrome } from '../users-shell';
import { collegeDeskSectionClass } from '../../college-desk-chrome';
import { ChangeResultPanel, type SaveResult } from '@/components/cadm/ChangeResultPanel';
import {
  CADM02_STATE_COPY,
  Cadm02FaultSwitch,
  Cadm02StateBanner,
  isCadm02AuthorityRevoked,
  useCadm02DevFault,
  withCadm02Fault,
} from '@/components/cadm/Cadm02UiStates';

type DetailPayload = {
  collegeName?: string | null;
  collegeId?: string;
  viewerPosture?: string;
  viewerReadOnly?: boolean;
  account?: Record<string, unknown>;
  directory?: Record<string, unknown>;
  roles?: {
    assignedRoleCodes?: string[];
    hasApplicationAccess?: boolean;
    accessMessage?: string;
    roleAssignmentAvailable?: boolean;
  };
  detail?: string;
};

function field(label: string, value: unknown) {
  return (
    <div className="grid grid-cols-[8rem_1fr] gap-2 text-sm">
      <dt className="text-slate-500">{label}</dt>
      <dd className="text-slate-900 break-all">{value == null || value === '' ? '—' : String(value)}</dd>
    </div>
  );
}

export default function CollegeUserDetailPage() {
  const params = useParams();
  const userId = String(params?.id || '');
  const [fault, setFault] = useCadm02DevFault();
  const [error, setError] = useState<string | null>(null);
  const [loading, setLoading] = useState(true);
  const [body, setBody] = useState<DetailPayload | null>(null);
  const [fullName, setFullName] = useState('');
  const [username, setUsername] = useState('');
  const [baselineName, setBaselineName] = useState('');
  const [baselineUser, setBaselineUser] = useState('');
  const [rowVersion, setRowVersion] = useState<number | null>(null);
  const [fieldError, setFieldError] = useState<string | null>(null);
  const [submitting, setSubmitting] = useState(false);
  const [result, setResult] = useState<SaveResult | null>(null);
  const [authorityRevoked, setAuthorityRevoked] = useState(false);

  async function loadDetail() {
    if (!userId) return;
    setLoading(true);
    try {
      const res = await fetch(`/api/college/users?view=detail&userId=${encodeURIComponent(userId)}`, {
        cache: 'no-store',
      });
      const json = (await res.json().catch(() => ({}))) as DetailPayload;
      if (!res.ok) {
        setError(String(json.detail || 'User administration service is not ready yet'));
        setBody(null);
        return;
      }
      setBody(json);
      setError(null);
      const name = String(json.directory?.fullName ?? '');
      const user = String(json.account?.username ?? '');
      const ver = Number(json.account?.rowVersion);
      setFullName(name);
      setUsername(user);
      setBaselineName(name);
      setBaselineUser(user);
      setRowVersion(Number.isFinite(ver) ? ver : null);
    } catch {
      setError('User administration service is not ready yet');
      setBody(null);
    } finally {
      setLoading(false);
    }
  }

  useEffect(() => {
    void loadDetail();
    // eslint-disable-next-line react-hooks/exhaustive-deps -- reload when userId changes
  }, [userId]);

  const dirty = fullName !== baselineName || username !== baselineUser;

  useEffect(() => {
    const onBeforeUnload = (e: BeforeUnloadEvent) => {
      if (!dirty || submitting) return;
      e.preventDefault();
      e.returnValue = '';
    };
    window.addEventListener('beforeunload', onBeforeUnload);
    return () => window.removeEventListener('beforeunload', onBeforeUnload);
  }, [dirty, submitting]);

  const roles = body?.roles?.assignedRoleCodes || [];
  const noAccess = body?.roles?.hasApplicationAccess === false;
  const readOnly = body?.viewerReadOnly === true || authorityRevoked;

  function confirmLeave(): boolean {
    if (!dirty) return true;
    return window.confirm('You have unsaved changes. Leave this page without saving?');
  }

  async function onSave(e: React.FormEvent) {
    e.preventDefault();
    if (!fullName.trim()) {
      setFieldError('Enter a full name.');
      setResult({
        outcome: 'validation',
        message: 'Enter a full name.',
        field: 'fullName',
      });
      return;
    }
    if (rowVersion == null) {
      setResult({
        outcome: 'technical',
        message: 'Version is missing; reload and try again.',
        field: 'fullName',
      });
      return;
    }
    setFieldError(null);
    setSubmitting(true);
    setResult(null);
    const idempotencyRef =
      typeof crypto !== 'undefined' && crypto.randomUUID
        ? crypto.randomUUID()
        : `edit-${Date.now()}`;
    try {
      const res = await fetch(
        withCadm02Fault(
          `/api/college/users?userId=${encodeURIComponent(userId)}`,
          fault === 'revoked' ? 'revoked' : ''
        ),
        {
          method: 'PATCH',
          headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify({
            fullName: fullName.trim(),
            username: username.trim() || null,
            expectedVersion: rowVersion,
            idempotencyRef,
          }),
        }
      );
      const json = await res.json().catch(() => ({}));
      if (res.ok && json.success === true) {
        const item = json.item || {};
        setResult({
          outcome: 'saved',
          message: String(json.detail || 'Display fields updated; durable audit outcome confirmed.'),
          field: 'fullName',
          newValue: String(item.fullName || fullName.trim()),
          auditReference: json.outcomeAuditId || json.intentAuditId || null,
          currentVersion: item.rowVersion ?? null,
          code: null,
        });
        setBaselineName(String(item.fullName ?? fullName.trim()));
        setBaselineUser(String(item.username ?? username.trim()));
        setFullName(String(item.fullName ?? fullName.trim()));
        setUsername(String(item.username ?? username.trim()));
        if (item.rowVersion != null) setRowVersion(Number(item.rowVersion));
        return;
      }
      if (res.status === 400 || json.errorCode === 'CADM02_BAD_REQUEST') {
        setFieldError(String(json.detail || 'Check the form and try again.'));
        setResult({
          outcome: 'validation',
          message: String(json.detail || 'Validation failed.'),
          field: 'fullName',
          code: json.errorCode || null,
        });
        return;
      }
      if (res.status === 409 || json.errorCode === 'CADM02_VERSION_CONFLICT') {
        setResult({
          outcome: 'conflict',
          message: String(json.detail || 'That change conflicts with a newer version.'),
          field: 'fullName',
          code: json.errorCode || 'CADM02_VERSION_CONFLICT',
          currentVersion: json.currentVersion ?? null,
          previousValue: baselineName,
        });
        return;
      }
      if (isCadm02AuthorityRevoked(json) || (res.status === 403 && fault === 'revoked')) {
        setAuthorityRevoked(true);
        setResult({
          outcome: 'blocked',
          message: CADM02_STATE_COPY.revoked,
          field: 'fullName',
          code: 'CADM02_AUTHORITY_REVOKED',
          previousValue: baselineName,
        });
        await loadDetail();
        return;
      }
      if (res.status === 403 || json.blocked) {
        setResult({
          outcome: 'blocked',
          message: String(json.detail || 'You do not have permission for this action.'),
          field: 'fullName',
          code: json.errorCode || 'FORBIDDEN',
          previousValue: baselineName,
        });
        return;
      }
      if (
        json.errorCode === 'CADM02_AUDIT_OUTCOME_UNCONFIRMED' ||
        String(json.detail || '').includes('could not be confirmed')
      ) {
        setResult({
          outcome: 'unknown',
          message: 'The result could not be confirmed',
          field: 'fullName',
          code: json.errorCode || null,
          auditReference: json.intentAuditId || null,
          previousValue: baselineName,
        });
        return;
      }
      setResult({
        outcome: 'technical',
        message: String(json.detail || 'The result could not be confirmed'),
        field: 'fullName',
        code: json.errorCode || null,
        auditReference: json.intentAuditId || null,
        previousValue: baselineName,
      });
    } catch {
      setResult({
        outcome: 'technical',
        message: 'User administration is temporarily unavailable. Try again shortly.',
        field: 'fullName',
        previousValue: baselineName,
      });
    } finally {
      setSubmitting(false);
    }
  }

  return (
    <UsersDeskChrome
      deskKey="users-detail"
      collegeName={body?.collegeName}
      collegeId={body?.collegeId}
      viewerPosture={body?.viewerPosture}
      administrationAvailable
      showAdminLinks={!readOnly}
      readOnly={readOnly}
      banner={<Cadm02FaultSwitch fault={fault} onChange={setFault} />}
    >
      <section data-testid="cadm02-user-detail" className={`${collegeDeskSectionClass} space-y-4 p-4`}>
        {authorityRevoked ? (
          <Cadm02StateBanner
            state="revoked"
            testId="cadm02-state-revoked"
            message={CADM02_STATE_COPY.revoked}
          />
        ) : null}
        <div className="flex flex-wrap items-center justify-between gap-2">
          <p className="text-sm text-slate-600">Account id: {userId || '—'}</p>
          <div className="flex flex-wrap gap-3">
            <Link
              href="/college/users/list"
              className="inline-block text-sm text-[#1F6FEB] underline"
              data-testid="cadm02-back-list"
              onClick={(e) => {
                if (!confirmLeave()) e.preventDefault();
              }}
            >
              Back to list
            </Link>
            {!readOnly ? (
              <Link
                href={`/college/users/${encodeURIComponent(userId)}/action`}
                className="inline-block text-sm text-[#1F6FEB] underline"
                data-testid="cadm02-open-action"
                onClick={(e) => {
                  if (!confirmLeave()) e.preventDefault();
                }}
              >
                Account action
              </Link>
            ) : null}
          </div>
        </div>

        {result ? (
          <div data-testid="cadm02-edit-result">
            <ChangeResultPanel
              result={result}
              onDismiss={() => setResult(null)}
              onReload={() => void loadDetail()}
            />
          </div>
        ) : null}

        {loading && <p data-testid="cadm02-state-loading">Loading…</p>}
        {!loading && error && <p data-testid="cadm02-state-unavailable">{error}</p>}

        {!loading && !error && body && (
          <>
            <section data-testid="cadm02-detail-account" className="space-y-2 rounded border border-slate-200 bg-white p-3">
              <h2 className="text-sm font-medium text-slate-800">Account</h2>
              <dl className="space-y-1">
                {field('Email', body.account?.email)}
                {field('Status', body.account?.status)}
                {field('Version', rowVersion)}
              </dl>
              <p className="text-xs text-slate-500" data-testid="cadm02-detail-no-secrets">
                Passwords, tokens and invitation secrets are never shown. Email is display-only in this release.
              </p>
            </section>

            {readOnly ? (
              <section data-testid="cadm02-detail-directory" className="space-y-2 rounded border border-slate-200 bg-white p-3">
                <h2 className="text-sm font-medium text-slate-800">Directory</h2>
                <dl className="space-y-1">
                  {field('Full name', body.directory?.fullName)}
                  {field('Username', body.account?.username)}
                  {field('Department', body.directory?.departmentId)}
                  {field('Category', body.directory?.accountCategoryStatus === 'OWNER-OPEN'
                    ? 'Not confirmed (owner-open)'
                    : body.directory?.accountCategory)}
                </dl>
              </section>
            ) : (
              <form
                data-testid="cadm02-edit-form"
                className="space-y-3 rounded border border-slate-200 bg-white p-3"
                onSubmit={onSave}
                noValidate
              >
                <h2 className="text-sm font-medium text-slate-800">Edit permitted display fields</h2>
                <p className="text-xs text-slate-500">
                  Editable: full name and username. Email, status and account category are not editable here.
                </p>
                <label className="block text-sm">
                  <span className="text-slate-600">Full name</span>
                  <input
                    data-testid="cadm02-edit-fullname"
                    name="fullName"
                    value={fullName}
                    onChange={(e) => setFullName(e.target.value)}
                    className="mt-1 w-full rounded border border-slate-200 px-3 py-2 text-sm"
                    autoComplete="off"
                  />
                </label>
                <label className="block text-sm">
                  <span className="text-slate-600">Username</span>
                  <input
                    data-testid="cadm02-edit-username"
                    name="username"
                    value={username}
                    onChange={(e) => setUsername(e.target.value)}
                    className="mt-1 w-full rounded border border-slate-200 px-3 py-2 text-sm"
                    autoComplete="off"
                  />
                </label>
                {fieldError ? (
                  <p data-testid="cadm02-edit-field-error" className="text-sm text-rose-700">
                    {fieldError}
                  </p>
                ) : null}
                <button
                  type="submit"
                  data-testid="cadm02-edit-submit"
                  disabled={submitting || !dirty}
                  className="rounded bg-slate-900 px-4 py-2 text-sm text-white disabled:opacity-50"
                >
                  {submitting ? 'Saving…' : 'Save changes'}
                </button>
              </form>
            )}

            <section data-testid="cadm02-detail-roles" className="space-y-2 rounded border border-slate-200 bg-white p-3">
              <h2 className="text-sm font-medium text-slate-800">Roles & access</h2>
              {noAccess ? (
                <p data-testid="cadm02-detail-no-role" className="text-sm text-amber-950">
                  {body.roles?.accessMessage || 'No application access until a role is assigned.'}
                </p>
              ) : (
                <ul data-testid="cadm02-detail-role-list" className="list-disc pl-5 text-sm text-slate-800">
                  {roles.map((code) => (
                    <li key={code}>{code}</li>
                  ))}
                </ul>
              )}
              {!readOnly ? (
                <Link
                  href={`/college/access/request?targetUserId=${encodeURIComponent(userId)}`}
                  data-testid="cadm02-request-role-link"
                  className="inline-block text-sm text-[#1F6FEB] underline"
                >
                  Request role (CADM-03)
                </Link>
              ) : (
                <p className="text-xs text-slate-500">Role requests are not available in read-only mode.</p>
              )}
            </section>
          </>
        )}
      </section>
    </UsersDeskChrome>
  );
}
