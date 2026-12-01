'use client';

import { useEffect, useState } from 'react';
import { UsersDeskChrome } from '../users-shell';
import { collegeDeskSectionClass } from '../../college-desk-chrome';
import {
  CADM02_STATE_COPY,
  Cadm02FaultSwitch,
  Cadm02StateBanner,
  useCadm02DevFault,
  withCadm02Fault,
} from '@/components/cadm/Cadm02UiStates';

type HistoryItem = {
  auditReference?: string | null;
  time?: string | null;
  actor?: string | null;
  item?: string | null;
  summary?: string | null;
  outcome?: string | null;
  fieldNames?: string | null;
  entityRef?: string | null;
};

type HistoryPayload = {
  collegeId?: string;
  collegeName?: string | null;
  viewerPosture?: string;
  items?: HistoryItem[];
  source?: string;
  valuesRevealed?: boolean;
  detail?: string;
  errorCode?: string;
  emptyDetail?: string;
};

function outcomeClass(outcome?: string | null) {
  const o = (outcome || '').toLowerCase();
  if (o === 'confirmed') return 'text-emerald-800';
  if (o === 'blocked') return 'text-amber-800';
  if (o === 'failed') return 'text-rose-800';
  return 'text-slate-700';
}

export default function CollegeUsersHistoryPage() {
  const [fault, setFault] = useCadm02DevFault();
  const [error, setError] = useState<string | null>(null);
  const [forbidden, setForbidden] = useState(false);
  const [loading, setLoading] = useState(true);
  const [body, setBody] = useState<HistoryPayload | null>(null);
  const [readOnly, setReadOnly] = useState(false);
  const [collegeName, setCollegeName] = useState<string | null>(null);
  const [posture, setPosture] = useState<string | undefined>();

  useEffect(() => {
    if (fault === 'loading' || fault === 'action-in-progress') {
      setLoading(true);
      setError(null);
      setForbidden(false);
      setBody(null);
      return;
    }
    void (async () => {
      setLoading(true);
      try {
        const overviewRes = await fetch(
          withCadm02Fault('/api/college/users?view=overview', fault),
          { cache: 'no-store' }
        );
        const overview = await overviewRes.json().catch(() => ({}));
        if (overviewRes.ok) {
          setReadOnly(overview.viewerReadOnly === true);
          setCollegeName(overview.collegeName || null);
          setPosture(overview.viewerPosture);
        }

        const res = await fetch(withCadm02Fault('/api/college/users?view=history', fault), {
          cache: 'no-store',
        });
        const json = (await res.json().catch(() => ({}))) as HistoryPayload;
        if (res.status === 403) {
          setForbidden(true);
          setError(String(json.detail || 'You do not have access to this view'));
          setBody(json);
          return;
        }
        if (!res.ok) {
          setForbidden(false);
          setError(String(json.detail || CADM02_STATE_COPY.network));
          setBody(null);
          return;
        }
        setBody(json);
        setForbidden(false);
        setError(null);
      } catch {
        setError(CADM02_STATE_COPY.network);
        setBody(null);
      } finally {
        setLoading(false);
      }
    })();
  }, [fault]);

  const items = Array.isArray(body?.items) ? body!.items! : [];
  const wrongCollege =
    /outside your college scope/i.test(error || '') ||
    body?.errorCode === 'CADM02_SCOPE_VIOLATION' ||
    fault === 'wrong-college';
  const revoked =
    /authority for this action was withdrawn/i.test(error || '') ||
    body?.errorCode === 'CADM02_AUTHORITY_REVOKED' ||
    fault === 'revoked';

  return (
    <UsersDeskChrome
      deskKey="users-history"
      collegeName={collegeName || body?.collegeName}
      collegeId={body?.collegeId}
      viewerPosture={posture || body?.viewerPosture}
      showAdminLinks={!readOnly}
      readOnly={readOnly}
      banner={<Cadm02FaultSwitch fault={fault} onChange={setFault} />}
    >
      <section data-testid="cadm02-history" className={`${collegeDeskSectionClass} space-y-3 p-4`}>
        <p className="text-xs text-slate-500" data-testid="cadm02-history-refs-only">
          Audit references and field names only — no personal values
          {body?.source ? ` · ${body.source}` : ''}.
        </p>

        {loading && (
          <p data-testid="cadm02-state-loading">
            {fault === 'action-in-progress'
              ? CADM02_STATE_COPY.actionInProgress
              : CADM02_STATE_COPY.loading}
          </p>
        )}
        {!loading && forbidden && wrongCollege && (
          <Cadm02StateBanner
            state="wrong-college"
            testId="cadm02-state-wrong-college"
            message={CADM02_STATE_COPY.wrongCollege}
          />
        )}
        {!loading && forbidden && revoked && (
          <Cadm02StateBanner
            state="revoked"
            testId="cadm02-state-revoked"
            message={CADM02_STATE_COPY.revoked}
          />
        )}
        {!loading && forbidden && !wrongCollege && !revoked && (
          <p data-testid="cadm02-history-forbidden" className="text-sm text-amber-950">
            {error || 'History is not available for your role.'}
          </p>
        )}
        {!loading && !forbidden && error && (
          <p
            data-testid={
              fault === 'auth-unavailable'
                ? 'cadm02-state-auth-unavailable'
                : fault === 'audit-unavailable'
                  ? 'cadm02-state-audit-unavailable'
                  : 'cadm02-state-unavailable'
            }
          >
            {error}
          </p>
        )}
        {!loading && !forbidden && !error && items.length === 0 && (
          <p data-testid="cadm02-history-empty">
            {body?.emptyDetail || 'No history rows in scope yet.'}
          </p>
        )}
        {!loading && !forbidden && !error && items.length > 0 && (
          <div className="overflow-x-auto" data-testid="cadm02-history-table">
            <table className="w-full min-w-[640px] border-collapse text-left text-sm">
              <thead>
                <tr className="border-b border-slate-200 text-xs uppercase tracking-wide text-slate-500">
                  <th className="py-2 pr-3 font-medium">Time</th>
                  <th className="py-2 pr-3 font-medium">Actor</th>
                  <th className="py-2 pr-3 font-medium">Summary</th>
                  <th className="py-2 pr-3 font-medium">Item</th>
                  <th className="py-2 pr-3 font-medium">Outcome</th>
                  <th className="py-2 font-medium">Audit ref</th>
                </tr>
              </thead>
              <tbody>
                {items.map((row) => (
                  <tr
                    key={String(row.auditReference || `${row.time}-${row.item}`)}
                    className="border-b border-slate-100 align-top"
                    data-testid="cadm02-history-row"
                  >
                    <td className="py-2 pr-3 font-mono text-xs text-slate-700">
                      {row.time ? new Date(row.time).toLocaleString() : '—'}
                    </td>
                    <td className="py-2 pr-3 font-mono text-xs break-all text-slate-800">
                      {row.actor || '—'}
                    </td>
                    <td className="py-2 pr-3 text-slate-900">
                      {row.summary || '—'}
                      {row.fieldNames ? (
                        <span className="mt-0.5 block text-xs text-slate-500">Fields: {row.fieldNames}</span>
                      ) : null}
                    </td>
                    <td className="py-2 pr-3 font-mono text-xs text-slate-700">{row.item || '—'}</td>
                    <td className={`py-2 pr-3 font-medium capitalize ${outcomeClass(row.outcome)}`}>
                      {row.outcome || '—'}
                    </td>
                    <td className="py-2 font-mono text-xs break-all text-slate-600">
                      {row.auditReference || '—'}
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </section>
    </UsersDeskChrome>
  );
}
