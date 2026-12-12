'use client';

import { useEffect, useState } from 'react';
import { useParams } from 'next/navigation';
import Link from 'next/link';

interface PublicPosting {
  id: string;
  postingCode: string;
  title: string;
  channel: string;
  eligibilitySummary?: string;
  descriptionPublic?: string;
  closeAt: string;
}

export default function PublicCareersBoardPage() {
  const params = useParams();
  const tenantSlug = String(params?.tenantSlug || '');
  const [postings, setPostings] = useState<PublicPosting[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    fetch(`/api/hrm/06/public/postings?tenantSlug=${encodeURIComponent(tenantSlug)}`, {
      headers: { 'x-tenant-slug': tenantSlug },
      cache: 'no-store',
    })
      .then((r) => r.json().then((d) => ({ ok: r.ok, d })))
      .then(({ ok, d }) => {
        if (!ok) throw new Error(d.detail || 'Careers portal unavailable for this institution');
        setPostings(Array.isArray(d.items) ? d.items : []);
      })
      .catch((e: unknown) => setError(e instanceof Error ? e.message : 'Unable to load open positions'))
      .finally(() => setLoading(false));
  }, [tenantSlug]);

  return (
    <div className="min-h-screen bg-slate-50" data-testid="hrm06-public-careers-page">
      <header className="border-b border-slate-200 bg-white">
        <div className="mx-auto flex max-w-5xl items-center justify-between px-6 py-5">
          <div>
            <p className="text-xs font-semibold uppercase tracking-wider text-indigo-600">CampXSync Careers · Public R1 Board</p>
            <h1 className="text-2xl font-bold text-slate-900">Open Positions — {tenantSlug || 'Institution'}</h1>
          </div>
          <Link
            href="/careers/my-applications"
            data-testid="hrm06-candidate-portal-link"
            className="rounded-lg bg-indigo-600 px-4 py-2 text-sm font-medium text-white hover:bg-indigo-700"
          >
            Candidate Login (OTP)
          </Link>
        </div>
      </header>

      <main className="mx-auto max-w-5xl space-y-4 p-6">
        {error && (
          <div className="rounded-lg border border-amber-200 bg-amber-50 px-4 py-3 text-sm text-amber-800" data-testid="hrm06-public-error">
            {error}
          </div>
        )}
        {loading ? (
          <div className="rounded-xl border border-slate-200 bg-white p-8 text-center text-sm text-slate-400">
            Loading open faculty &amp; staff positions...
          </div>
        ) : postings.length === 0 ? (
          <div className="rounded-xl border border-slate-200 bg-white p-8 text-center text-sm text-slate-500">
            No open external positions at this time.
          </div>
        ) : (
          postings.map((p) => (
            <div key={p.id} className="rounded-xl border border-slate-200 bg-white p-5 shadow-sm">
              <div className="flex flex-wrap items-start justify-between gap-3">
                <div>
                  <span className="font-mono text-xs text-indigo-600">{p.postingCode}</span>
                  <h2 className="text-lg font-semibold text-slate-900">{p.title}</h2>
                  {p.eligibilitySummary && <p className="mt-1 text-sm text-slate-600">{p.eligibilitySummary}</p>}
                </div>
                <span className="rounded-full bg-emerald-50 px-3 py-1 text-xs font-semibold text-emerald-700">
                  OPEN · Closes {new Date(p.closeAt).toLocaleDateString()}
                </span>
              </div>
            </div>
          ))
        )}
      </main>
    </div>
  );
}
