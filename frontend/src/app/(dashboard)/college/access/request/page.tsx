'use client';

import { useEffect, useState } from 'react';
import { useSearchParams } from 'next/navigation';
import Link from 'next/link';
import { CheckCircle2, HelpCircle, Send } from 'lucide-react';
import { AccessDeskChrome } from '../access-shell';
import { CADM03_STATE_COPY, Cadm03StateBanner, cadm03ErrorMessage } from '@/components/cadm/Cadm03UiStates';

type CatalogueItem = { roleCode?: string; displayName?: string; assignableByMe?: boolean };

/** CADM-03 — New role assignment request (S04 Stitch layout + US-033 validity window). */
export default function CollegeAccessNewRequestPage() {
  const search = useSearchParams();
  const targetFromQuery = search.get('targetUserId') || '';
  const [subjectUserId, setSubjectUserId] = useState(targetFromQuery);
  const [roleCode, setRoleCode] = useState('R10');
  const [validFrom, setValidFrom] = useState('');
  const [validTo, setValidTo] = useState('');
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
      const payload: Record<string, unknown> = {
        subjectUserId: subjectUserId.trim(),
        roleCode: roleCode.trim(),
        reason: reason.trim(),
        idempotencyKey: crypto.randomUUID(),
      };
      if (validFrom.trim()) payload.validFrom = validFrom.trim();
      if (validTo.trim()) payload.validTo = validTo.trim();

      const res = await fetch('/api/college/access/requests', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify(payload),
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
    <AccessDeskChrome deskKey="access-request" eyebrow="ROLES AND ACCESS > NEW REQUEST">
      <section data-testid="cadm03-new-request" className="grid gap-6 lg:grid-cols-[1fr_320px]">
        <div className="rounded-2xl border border-slate-200/80 bg-white p-6 shadow-sm space-y-5">
          {error ? <Cadm03StateBanner state="unavailable" testId="cadm03-request-error" message={error} /> : null}
          {message ? (
            <div
              data-testid="cadm03-request-success"
              className="rounded-xl border border-emerald-200 bg-emerald-50 px-4 py-3 text-sm text-emerald-900"
            >
              {message}
            </div>
          ) : null}

          <form className="space-y-4" onSubmit={onSubmit}>
            <label className="block space-y-1.5 text-sm">
              <div className="flex items-center justify-between">
                <span className="font-semibold text-slate-800">Target Person (Subject user ID)</span>
                <span className="text-xs text-slate-400">College Directory</span>
              </div>
              <input
                data-testid="cadm03-request-subject"
                value={subjectUserId}
                onChange={(e) => setSubjectUserId(e.target.value)}
                placeholder="UUID of person in this college"
                className="w-full rounded-xl border border-slate-200 bg-slate-50/70 px-3.5 py-2.5 font-mono text-xs text-slate-900 focus:border-slate-400 focus:outline-none"
                required
              />
            </label>

            <label className="block space-y-1.5 text-sm">
              <span className="font-semibold text-slate-800">Role Catalogue</span>
              <select
                data-testid="cadm03-request-role"
                value={roleCode}
                onChange={(e) => setRoleCode(e.target.value)}
                className="w-full rounded-xl border border-slate-200 bg-slate-50/70 px-3.5 py-2.5 text-sm text-slate-900 focus:border-slate-400 focus:outline-none"
              >
                {(catalogue.length ? catalogue : [{ roleCode: 'R10', displayName: 'Faculty (R10)' }]).map((row) => (
                  <option key={row.roleCode} value={row.roleCode}>
                    {row.displayName || row.roleCode}
                  </option>
                ))}
              </select>
            </label>

            <div className="grid gap-4 sm:grid-cols-2">
              <label className="block space-y-1.5 text-sm">
                <span className="font-semibold text-slate-800">Valid from (optional)</span>
                <input
                  type="date"
                  data-testid="cadm03-request-valid-from"
                  value={validFrom}
                  onChange={(e) => setValidFrom(e.target.value)}
                  className="w-full rounded-xl border border-slate-200 bg-slate-50/70 px-3.5 py-2 text-sm text-slate-900 focus:border-slate-400 focus:outline-none"
                />
              </label>
              <label className="block space-y-1.5 text-sm">
                <span className="font-semibold text-slate-800">Valid to (optional)</span>
                <input
                  type="date"
                  data-testid="cadm03-request-valid-to"
                  value={validTo}
                  onChange={(e) => setValidTo(e.target.value)}
                  className="w-full rounded-xl border border-slate-200 bg-slate-50/70 px-3.5 py-2 text-sm text-slate-900 focus:border-slate-400 focus:outline-none"
                />
              </label>
            </div>

            <label className="block space-y-1.5 text-sm">
              <span className="font-semibold text-slate-800">Reason for Request</span>
              <textarea
                data-testid="cadm03-request-reason"
                value={reason}
                onChange={(e) => setReason(e.target.value)}
                rows={4}
                placeholder="Describe why this role assignment is needed..."
                className="w-full rounded-xl border border-slate-200 bg-slate-50/70 px-3.5 py-2.5 text-sm text-slate-900 focus:border-slate-400 focus:outline-none"
                required
              />
              <div className="flex items-center justify-between text-xs text-slate-400">
                <span>Recorded in workflow status history &amp; audit.</span>
                <span>{reason.length} chars</span>
              </div>
            </label>

            <button
              type="submit"
              data-testid="cadm03-request-submit"
              disabled={submitting}
              className="flex w-full items-center justify-center gap-2 rounded-xl border border-slate-200 bg-white px-4 py-2.5 text-sm font-semibold text-slate-900 shadow-sm hover:bg-slate-50 disabled:opacity-50"
            >
              <Send className="h-4 w-4" />
              {submitting ? 'Submitting…' : 'Submit Access Request'}
            </button>
          </form>

          <p className="border-t border-slate-100 pt-3 text-xs text-slate-500">
            <strong>Assigned</strong> — takes effect at next sign-in/refresh. If account is currently inactive, execution waits for account activation.
          </p>
        </div>

        <aside className="space-y-5">
          <div className="rounded-2xl border border-slate-200/80 bg-white p-6 shadow-sm space-y-4">
            <h2 className="text-sm font-bold text-slate-900">Validation Summary</h2>
            <ul className="space-y-2.5 text-xs text-slate-700">
              <li className="flex items-center gap-2">
                <CheckCircle2 className="h-4 w-4 text-emerald-600" />
                College scope verified
              </li>
              <li className="flex items-center gap-2">
                <CheckCircle2 className="h-4 w-4 text-emerald-600" />
                Catalogue &amp; ceiling match
              </li>
              <li className="flex items-center gap-2">
                <CheckCircle2 className="h-4 w-4 text-emerald-600" />
                Idempotent request key
              </li>
            </ul>
          </div>

          <div className="rounded-2xl border border-slate-200/80 bg-white p-6 shadow-sm space-y-3">
            <div className="flex items-center gap-2 text-sm font-bold text-slate-900">
              <HelpCircle className="h-4 w-4 text-slate-500" />
              Need Assistance?
            </div>
            <p className="text-xs leading-relaxed text-slate-600">
              Only roles inside the governed college allowlist and IADM-03 ceiling can be requested here.
            </p>
            <Link
              href="/college/access/catalogue"
              className="inline-block text-xs font-semibold text-slate-900 hover:underline"
            >
              View Role Catalogue →
            </Link>
          </div>
        </aside>
      </section>
    </AccessDeskChrome>
  );
}
