'use client';

import { useEffect, useState } from 'react';

interface InternalPosting {
  id: string;
  postingCode: string;
  title: string;
  channel: string;
  closeAt: string;
}

export default function InternalCareersPage() {
  const [items, setItems] = useState<InternalPosting[]>([]);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    fetch('/api/hrm/06/internal/postings', { cache: 'no-store' })
      .then((r) => r.json().then((d) => ({ ok: r.ok, d })))
      .then(({ ok, d }) => {
        if (!ok) throw new Error(d.detail || 'Unable to load internal postings');
        setItems(Array.isArray(d.items) ? d.items : []);
      })
      .catch((e: unknown) => setError(e instanceof Error ? e.message : 'Unable to load internal postings'));
  }, []);

  return (
    <div className="min-h-screen bg-slate-50 p-6" data-testid="hrm06-internal-careers-page">
      <div className="mx-auto max-w-5xl space-y-6">
        <div className="rounded-xl border border-slate-200 bg-white p-6 shadow-sm">
          <p className="text-xs font-semibold uppercase tracking-wider text-indigo-600">HRM-06 · Internal Mobility &amp; Re-Hires (OD-13)</p>
          <h1 className="mt-1 text-2xl font-bold text-slate-900">Internal Careers Portal (/my/careers)</h1>
          <p className="mt-1 text-sm text-slate-600">
            Browse OPEN INTERNAL and BOTH postings linked to your HRM-01 employee record. Internal selections trigger UPDATE_EXISTING_MASTER on Day-1 handoff.
          </p>
        </div>

        {error && <div className="rounded-lg border border-amber-200 bg-amber-50 px-4 py-3 text-sm text-amber-800">{error}</div>}

        <div className="space-y-3">
          {items.length === 0 ? (
            <div className="rounded-xl border border-slate-200 bg-white p-8 text-center text-sm text-slate-500">
              No internal postings currently open.
            </div>
          ) : (
            items.map((p) => (
              <div key={p.id} className="flex items-center justify-between rounded-xl border border-slate-200 bg-white p-5 shadow-sm">
                <div>
                  <div className="font-mono text-xs text-indigo-600">{p.postingCode} · {p.channel}</div>
                  <div className="text-base font-semibold text-slate-900">{p.title}</div>
                </div>
                <span className="rounded-full bg-emerald-50 px-3 py-1 text-xs font-semibold text-emerald-700">
                  Closes {new Date(p.closeAt).toLocaleDateString()}
                </span>
              </div>
            ))
          )}
        </div>
      </div>
    </div>
  );
}
