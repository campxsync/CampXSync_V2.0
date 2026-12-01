'use client';

import { useEffect, useState } from 'react';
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

function validateInvite(fullName: string, email: string, category: string): string | null {
  if (!fullName.trim()) return 'Enter a full name.';
  if (!email.trim()) return 'Enter an email address.';
  if (!/^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}$/.test(email.trim())) {
    return 'Enter a valid email address.';
  }
  if (category !== 'staff' && category !== 'faculty') {
    return 'Choose staff or faculty.';
  }
  return null;
}

/**
 * CADM-02 S04 — invite staff/faculty (US-020).
 * No password. Success only after durable audit outcome confirms.
 */
export default function CollegeUsersInvitePage() {
  const [fault, setFault] = useCadm02DevFault();
  const [readOnly, setReadOnly] = useState(false);
  const [collegeName, setCollegeName] = useState<string | null>(null);
  const [posture, setPosture] = useState<string | undefined>();
  const [fullName, setFullName] = useState('');
  const [email, setEmail] = useState('');
  const [category, setCategory] = useState<'staff' | 'faculty'>('staff');
  const [fieldError, setFieldError] = useState<string | null>(null);
  const [submitting, setSubmitting] = useState(false);
  const [result, setResult] = useState<SaveResult | null>(null);
  const [authorityRevoked, setAuthorityRevoked] = useState(false);
  const actionBusy = submitting || fault === 'action-in-progress' || authorityRevoked;

  async function refreshOverview() {
    try {
      const res = await fetch('/api/college/users?view=overview', { cache: 'no-store' });
      const body = await res.json().catch(() => ({}));
      if (res.ok) {
        setReadOnly(body.viewerReadOnly === true);
        setCollegeName(body.collegeName || null);
        setPosture(body.viewerPosture);
      }
    } catch {
      /* keep defaults */
    }
  }

  useEffect(() => {
    void refreshOverview();
  }, []);

  async function onSubmit(e: React.FormEvent) {
    e.preventDefault();
    const err = validateInvite(fullName, email, category);
    if (err) {
      setFieldError(err);
      setResult({
        outcome: 'validation',
        message: err,
        field: 'invite',
      });
      return;
    }
    setFieldError(null);
    setSubmitting(true);
    setResult(null);
    const idempotencyRef =
      typeof crypto !== 'undefined' && crypto.randomUUID
        ? crypto.randomUUID()
        : `invite-${Date.now()}`;
    try {
      const res = await fetch(
        withCadm02Fault('/api/college/users?action=invite', fault === 'revoked' ? 'revoked' : ''),
        {
          method: 'POST',
          headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify({
            fullName: fullName.trim(),
            email: email.trim(),
            accountCategory: category,
            idempotencyRef,
          }),
        }
      );
      const body = await res.json().catch(() => ({}));
      if (res.ok && body.success === true) {
        setResult({
          outcome: 'saved',
          message: String(body.detail || 'Invitation completed; durable audit outcome confirmed.'),
          field: 'invite',
          newValue: email.trim(),
          auditReference: body.outcomeAuditId || body.intentAuditId || null,
          code: body.authCode || null,
        });
        return;
      }
      if (res.status === 400 || body.errorCode === 'CADM02_BAD_REQUEST') {
        setFieldError(String(body.detail || 'Check the form and try again.'));
        setResult({
          outcome: 'validation',
          message: String(body.detail || 'Validation failed.'),
          field: 'invite',
          code: body.errorCode || null,
        });
        return;
      }
      if (isCadm02AuthorityRevoked(body) || (res.status === 403 && fault === 'revoked')) {
        setAuthorityRevoked(true);
        setResult({
          outcome: 'blocked',
          message: CADM02_STATE_COPY.revoked,
          field: 'invite',
          code: 'CADM02_AUTHORITY_REVOKED',
          nextStep: body.nextStep || null,
          requestReference: body.requestReference || null,
          action: body.action || 'Invite user',
        });
        await refreshOverview();
        return;
      }
      if (res.status === 403 || body.blocked) {
        setResult({
          outcome: 'blocked',
          message: String(body.detail || 'You do not have permission for this action.'),
          field: 'invite',
          code: body.errorCode || 'FORBIDDEN',
          nextStep: body.nextStep || null,
          requestReference: body.requestReference || null,
          action: body.action || null,
        });
        return;
      }
      // US-021 — neutral refusal; keep typed values; never surface college/tenant location.
      if (
        res.status === 409 ||
        body.errorCode === 'CADM02_EMAIL_EXISTS' ||
        body.neutral === true
      ) {
        const neutral = String(body.detail || 'This email cannot be used.');
        setFieldError(neutral);
        setResult({
          outcome: 'blocked',
          message: neutral,
          field: 'invite',
          code: body.errorCode || 'CADM02_EMAIL_EXISTS',
        });
        return;
      }
      if (
        body.errorCode === 'CADM02_AUDIT_OUTCOME_UNCONFIRMED' ||
        String(body.detail || '').includes('could not be confirmed')
      ) {
        setResult({
          outcome: 'unknown',
          message: 'The result could not be confirmed',
          field: 'invite',
          code: body.errorCode || null,
          auditReference: body.intentAuditId || null,
        });
        return;
      }
      setResult({
        outcome: 'technical',
        message: String(body.detail || 'The result could not be confirmed'),
        field: 'invite',
        code: body.errorCode || null,
        auditReference: body.intentAuditId || null,
      });
    } catch {
      setResult({
        outcome: 'technical',
        message: 'User administration is temporarily unavailable. Try again shortly.',
        field: 'invite',
      });
    } finally {
      setSubmitting(false);
    }
  }

  return (
    <UsersDeskChrome
      deskKey="users-invite"
      collegeName={collegeName}
      viewerPosture={posture}
      banner={<Cadm02FaultSwitch fault={fault} onChange={setFault} />}
      readOnly={readOnly || authorityRevoked}
      showAdminLinks={!readOnly && !authorityRevoked}
    >
      {authorityRevoked ? (
        <Cadm02StateBanner
          state="revoked"
          testId="cadm02-state-revoked"
          message={CADM02_STATE_COPY.revoked}
        />
      ) : null}
      {submitting || fault === 'action-in-progress' ? (
        <p data-testid="cadm02-state-action-in-progress" className="mb-2 text-sm text-slate-700">
          {CADM02_STATE_COPY.actionInProgress}
        </p>
      ) : null}

      {result ? (
        <div data-testid="cadm02-invite-result">
          <ChangeResultPanel
            result={result}
            onDismiss={() => setResult(null)}
            onReload={() => void refreshOverview()}
          />
        </div>
      ) : null}

      {readOnly || authorityRevoked ? (
        <section
          data-testid="cadm02-invite-readonly"
          className={`${collegeDeskSectionClass} space-y-2 p-4 text-sm text-slate-700`}
        >
          <p>
            {authorityRevoked
              ? CADM02_STATE_COPY.revoked
              : 'Invite is not available for your role.'}
          </p>
          {!authorityRevoked ? (
            <p className="text-xs text-slate-500">View-only access — no create or edit controls.</p>
          ) : null}
        </section>
      ) : (
        <form
          data-testid="cadm02-invite-form"
          className={`${collegeDeskSectionClass} space-y-4 p-4`}
          onSubmit={onSubmit}
          noValidate
        >
          <label className="block text-sm">
            <span className="text-slate-600">Full name</span>
            <input
              data-testid="cadm02-invite-name"
              name="name"
              value={fullName}
              onChange={(e) => setFullName(e.target.value)}
              className="mt-1 w-full rounded border border-slate-200 px-3 py-2 text-sm"
              autoComplete="off"
            />
          </label>
          <label className="block text-sm">
            <span className="text-slate-600">Email</span>
            <input
              data-testid="cadm02-invite-email"
              name="email"
              type="email"
              value={email}
              onChange={(e) => setEmail(e.target.value)}
              className="mt-1 w-full rounded border border-slate-200 px-3 py-2 text-sm"
              autoComplete="off"
            />
          </label>
          <label className="block text-sm">
            <span className="text-slate-600">Category</span>
            <select
              data-testid="cadm02-invite-category"
              name="category"
              value={category}
              onChange={(e) => setCategory(e.target.value as 'staff' | 'faculty')}
              className="mt-1 w-full rounded border border-slate-200 px-3 py-2 text-sm"
            >
              <option value="staff">Staff</option>
              <option value="faculty">Faculty</option>
            </select>
          </label>
          <p className="text-xs text-slate-500">
            No password field. A new account has no application access until a role is assigned.
          </p>
          {fieldError ? (
            <p data-testid="cadm02-invite-field-error" className="text-sm text-rose-700">
              {fieldError}
            </p>
          ) : null}
          <button
            type="submit"
            data-testid="cadm02-invite-submit"
            disabled={actionBusy}
            className="rounded bg-[#1F6FEB] px-3 py-2 text-sm text-white disabled:opacity-60"
          >
            {actionBusy ? CADM02_STATE_COPY.actionInProgress : 'Send invite'}
          </button>
        </form>
      )}
    </UsersDeskChrome>
  );
}
