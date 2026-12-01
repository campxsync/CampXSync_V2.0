'use client';

import { useEffect, useState } from 'react';
import { useParams } from 'next/navigation';
import Link from 'next/link';
import { UsersDeskChrome } from '../../users-shell';
import { collegeDeskSectionClass } from '../../../college-desk-chrome';
import { ChangeResultPanel, type SaveResult } from '@/components/cadm/ChangeResultPanel';
import {
  CADM02_STATE_COPY,
  Cadm02FaultSwitch,
  Cadm02StateBanner,
  isCadm02AuthorityRevoked,
  useCadm02DevFault,
  withCadm02Fault,
} from '@/components/cadm/Cadm02UiStates';

type Caps = {
  deactivate?: string;
  reactivate?: string;
  sessionRevocation?: string;
  tokenRefreshMaxDelay?: string;
};

export default function CollegeUserActionPage() {
  const params = useParams();
  const userId = String(params?.id || '');
  const [fault, setFault] = useCadm02DevFault();
  const [readOnly, setReadOnly] = useState(false);
  const [collegeName, setCollegeName] = useState<string | null>(null);
  const [caps, setCaps] = useState<Caps>({});
  const [submitting, setSubmitting] = useState(false);
  const [result, setResult] = useState<SaveResult | null>(null);
  const [authorityRevoked, setAuthorityRevoked] = useState(false);

  async function refreshOverview() {
    try {
      const res = await fetch('/api/college/users?view=overview', { cache: 'no-store' });
      const body = await res.json().catch(() => ({}));
      if (res.ok) {
        setReadOnly(body.viewerReadOnly === true);
        setCollegeName(body.collegeName || null);
      }
    } catch {
      /* keep default */
    }
  }

  useEffect(() => {
    void (async () => {
      await refreshOverview();
      try {
        const capRes = await fetch('/api/college/users?view=auth-capabilities', { cache: 'no-store' });
        if (capRes.ok) {
          const capBody = await capRes.json().catch(() => ({}));
          setCaps({
            deactivate: String(capBody.deactivate || 'NOT_SUPPORTED'),
            reactivate: String(capBody.reactivate || 'NOT_SUPPORTED'),
            sessionRevocation: String(capBody.sessionRevocation || 'NOT_SUPPORTED'),
            tokenRefreshMaxDelay: String(capBody.tokenRefreshMaxDelay || 'NOT_VERIFIED'),
          });
        } else {
          setCaps({
            deactivate: 'NOT_SUPPORTED',
            reactivate: 'NOT_SUPPORTED',
            sessionRevocation: 'NOT_SUPPORTED',
            tokenRefreshMaxDelay: 'NOT_VERIFIED',
          });
        }
      } catch {
        setCaps({
          deactivate: 'NOT_SUPPORTED',
          reactivate: 'NOT_SUPPORTED',
          sessionRevocation: 'NOT_SUPPORTED',
          tokenRefreshMaxDelay: 'NOT_VERIFIED',
        });
      }
    })();
  }, []);

  async function runAction(action: 'deactivate' | 'reactivate') {
    setSubmitting(true);
    setResult(null);
    const idempotencyRef =
      typeof crypto !== 'undefined' && crypto.randomUUID
        ? crypto.randomUUID()
        : `${action}-${Date.now()}`;
    try {
      const lifecycleFault =
        fault === 'revoked' ||
        fault === 'auth-ok-profile-fail' ||
        fault === 'profile-ok-auth-fail' ||
        fault === 'profile-fail'
          ? fault
          : '';
      const res = await fetch(
        withCadm02Fault(`/api/college/users?action=${action}`, lifecycleFault),
        {
          method: 'POST',
          headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify({ userId, idempotencyRef }),
        }
      );
      const body = await res.json().catch(() => ({}));
      if (isCadm02AuthorityRevoked(body) || (res.status === 403 && fault === 'revoked')) {
        setAuthorityRevoked(true);
        setResult({
          outcome: 'blocked',
          message: CADM02_STATE_COPY.revoked,
          field: action,
          code: 'CADM02_AUTHORITY_REVOKED',
          auditReference: body.auditReference || body.idempotencyRef || null,
        });
        await refreshOverview();
        return;
      }
      if (res.status === 403 || body.blocked) {
        setResult({
          outcome: 'blocked',
          message: String(body.detail || 'Action blocked by guard rails.'),
          field: action,
          code: body.errorCode || 'FORBIDDEN',
          auditReference: body.auditReference || body.idempotencyRef || null,
        });
        return;
      }
      if (body.unsupported || res.status === 501) {
        setResult({
          outcome: 'technical',
          message: String(
            body.timingNote ||
              body.detail ||
              'This authentication operation is not supported by the verified Auth adapter.'
          ),
          field: action,
          code: body.errorCode || 'CADM02_AUTH_UNSUPPORTED',
          auditReference: body.auditReference || body.idempotencyRef || null,
        });
        return;
      }
      if (res.ok && body.success === true) {
        setResult({
          outcome: 'saved',
          message: String(body.detail || 'Account action confirmed.'),
          field: action,
          auditReference: body.auditReference || body.idempotencyRef || null,
        });
        return;
      }
      setResult({
        outcome: 'technical',
        message: String(body.detail || 'The result could not be confirmed'),
        field: action,
        code: body.errorCode || null,
        auditReference: body.idempotencyRef || null,
      });
    } catch {
      setResult({
        outcome: 'technical',
        message: 'User administration is temporarily unavailable. Try again shortly.',
        field: action,
      });
    } finally {
      setSubmitting(false);
    }
  }

  const deactivateCap = caps.deactivate || 'NOT_SUPPORTED';
  const sessionCap = caps.sessionRevocation || 'NOT_SUPPORTED';

  const locked = readOnly || authorityRevoked;

  return (
    <UsersDeskChrome
      deskKey="users-action"
      collegeName={collegeName}
      readOnly={locked}
      showAdminLinks={!locked}
      banner={<Cadm02FaultSwitch fault={fault} onChange={setFault} />}
    >
      <section data-testid="cadm02-account-action" className={`${collegeDeskSectionClass} space-y-3 p-4`}>
        <div className="flex flex-wrap items-center justify-between gap-2">
          <p className="text-sm">Target account: {userId || '—'}</p>
          <Link
            href={`/college/users/${encodeURIComponent(userId)}`}
            className="text-sm text-[#1F6FEB] underline"
            data-testid="cadm02-action-back-detail"
          >
            Back to details
          </Link>
        </div>

        {authorityRevoked ? (
          <Cadm02StateBanner
            state="revoked"
            testId="cadm02-state-revoked"
            message={CADM02_STATE_COPY.revoked}
          />
        ) : null}

        {result ? (
          <div data-testid="cadm02-action-result">
            <ChangeResultPanel
              result={result}
              onDismiss={() => setResult(null)}
              onReload={() => void refreshOverview()}
            />
          </div>
        ) : null}

        {locked ? (
          <p data-testid="cadm02-action-readonly" className="text-sm text-slate-700">
            {authorityRevoked
              ? CADM02_STATE_COPY.revoked
              : 'Deactivate and reactivate are not available for your role.'}
          </p>
        ) : (
          <>
            <div
              data-testid="cadm02-deactivate-timing"
              className="space-y-1 rounded border border-amber-200 bg-amber-50 p-3 text-sm text-amber-950"
            >
              <p>
                Verified Auth capability: deactivate = <span className="font-mono">{deactivateCap}</span>.
              </p>
              <p>
                Session revocation = <span className="font-mono">{sessionCap}</span>. Token refresh delay ={' '}
                <span className="font-mono">{caps.tokenRefreshMaxDelay || 'NOT_VERIFIED'}</span>.
              </p>
              <p data-testid="cadm02-no-immediate-claim">
                This screen never claims an immediate sign-out. Ban blocks new sign-in and refresh;
                existing access tokens remain until expiry. Session revocation remains NOT_SUPPORTED.
              </p>
            </div>
            <div className="flex flex-wrap gap-2">
              <button
                type="button"
                data-testid="cadm02-deactivate"
                className="rounded border border-slate-300 bg-white px-3 py-2 text-sm"
                disabled={submitting}
                onClick={() => void runAction('deactivate')}
              >
                {submitting ? 'Working…' : 'Request deactivate'}
              </button>
              <button
                type="button"
                data-testid="cadm02-reactivate"
                className="rounded border border-slate-300 bg-white px-3 py-2 text-sm"
                disabled={submitting}
                onClick={() => void runAction('reactivate')}
              >
                Request reactivate
              </button>
            </div>
          </>
        )}
      </section>
    </UsersDeskChrome>
  );
}
