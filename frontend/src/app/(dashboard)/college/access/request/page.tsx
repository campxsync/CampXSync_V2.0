'use client';

import { useEffect, useState } from 'react';
import { useSearchParams } from 'next/navigation';
import { AccessDeskChrome } from '../access-shell';
import { collegeDeskSectionClass } from '../../college-desk-chrome';
import { CADM03_STATE_COPY, Cadm03StateBanner, cadm03ErrorMessage } from '@/components/cadm/Cadm03UiStates';

type CatalogueItem = { roleCode?: string; displayName?: string; assignableByMe?: boolean };

export default function CollegeAccessNewRequestPage() {
  const search = useSearchParams();
  const targetFromQuery = search.get('targetUserId') || '';
  const [subjectUserId, setSubjectUserId] = useState(targetFromQuery);
  const [roleCode, setRoleCode] = useState('R10');
  const [reason, setReason] = useState('');
  const [catalogue, setCatalogue] = useState<CatalogueItem[]>([]);
  const [submitting, setSubmitting] = useState(false);
  const [message, setMessage] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    void (async () => {
      try {
        const res = await fetch('/api/college/access?view=catalogue', { cache: 'no-store' });
        const body = await res.json().catch(() => ({}));
        if (res.ok && Array.isArray(body.items)) {
          setCatalogue(body.items.filter((x: CatalogueItem) => x.assignableByMe));
        }
      } catch {
        /* catalogue optional */
      }
    })();
  }, []);

  useEffect(() => {
    if (targetFromQuery) setSubjectUserId(targetFromQuery);
  }, [targetFromQuery]);

  async function onSubmit(e: React.FormEvent) {
    e.preventDefault();
    setSubmitting(true);
    setMessage(null);
    setError(null);
    try {
      const res = await fetch('/api/college/access/requests', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({
          subjectUserId: subjectUserId.trim(),
          roleCode: roleCode.trim(),
          reason: reason.trim(),
          idempotencyKey: crypto.randomUUID(),
        }),
      });
      const body = await res.json().catch(() => ({}));
      if (!res.ok) {
        setError(cadm03ErrorMessage(body));
        return;
      }
      const st = String(body.status || 'SUBMITTED');
      if (body.targetAccountActive === false) {
        setMessage(
          `Request recorded (${st}) — waits for account activation. No effective access until the account is activated.`
        );
      } else {
        setMessage(
          st === 'ACTIVE'
            ? `Request applied (${st}). Assigned — takes effect at next sign-in/refresh for web pages; API gateway identity cache may lag up to about 15 seconds.`
            : `Request recorded (${st}).`
        );
      }
    } catch {
      setError(CADM03_STATE_COPY.network);
    } finally {
      setSubmitting(false);
    }
  }

  return (
    <AccessDeskChrome deskKey="access-request">
      <section data-testid="cadm03-new-request" className={`${collegeDeskSectionClass} max-w-xl space-y-4 p-4`}>
        <h2 className="text-lg font-medium text-slate-900">New role assignment request</h2>
        {error ? <Cadm03StateBanner state="unavailable" testId="cadm03-request-error" message={error} /> : null}
        {message ? (
          <p data-testid="cadm03-request-success" className="text-sm text-emerald-800">
            {message}
          </p>
        ) : null}
        <form className="space-y-3" onSubmit={onSubmit}>
          <label className="block text-sm">
            <span className="text-slate-600">Subject user id</span>
            <input
              data-testid="cadm03-request-subject"
              value={subjectUserId}
              onChange={(e) => setSubjectUserId(e.target.value)}
              className="mt-1 w-full rounded border border-slate-200 px-3 py-2 font-mono text-xs"
              required
            />
          </label>
          <label className="block text-sm">
            <span className="text-slate-600">Role</span>
            <select
              data-testid="cadm03-request-role"
              value={roleCode}
              onChange={(e) => setRoleCode(e.target.value)}
              className="mt-1 w-full rounded border border-slate-200 px-3 py-2 text-sm"
            >
              {(catalogue.length ? catalogue : [{ roleCode: 'R10', displayName: 'Faculty (R10)' }]).map((row) => (
                <option key={row.roleCode} value={row.roleCode}>
                  {row.displayName || row.roleCode}
                </option>
              ))}
            </select>
          </label>
          <label className="block text-sm">
            <span className="text-slate-600">Reason</span>
            <textarea
              data-testid="cadm03-request-reason"
              value={reason}
              onChange={(e) => setReason(e.target.value)}
              className="mt-1 w-full rounded border border-slate-200 px-3 py-2 text-sm"
              rows={3}
              required
              minLength={3}
            />
          </label>
          <button
            type="submit"
            data-testid="cadm03-request-submit"
            disabled={submitting}
            className="rounded bg-[#1F6FEB] px-4 py-2 text-sm text-white disabled:opacity-50"
          >
            {submitting ? 'Submitting…' : 'Submit request'}
          </button>
        </form>
      </section>
    </AccessDeskChrome>
  );
}