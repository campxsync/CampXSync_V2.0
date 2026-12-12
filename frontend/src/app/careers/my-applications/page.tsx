'use client';

import { useEffect, useState } from 'react';

interface CandidateApp {
  id: string;
  postingId: string;
  stage: string;
  appliedAt: string;
}

export default function CandidateMyApplicationsPage() {
  const [items, setItems] = useState<CandidateApp[]>([]);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    fetch('/api/hrm/06/candidate/applications', { cache: 'no-store' })
      .then((r) => r.json().then((d) => ({ ok: r.ok, d })))
      .then(({ ok, d }) => {
        if (!ok) throw new Error(d.detail || 'Sign in as Candidate (R40/R30) to view your applications');
        setItems(Array.isArray(d.items) ? d.items : []);
      })
      .catch((e: unknown) => setError(e instanceof Error ? e.message : 'Unable to load applications'));
  }, []);

  return (
    <div className="min-h-screen bg-slate-50 p-6" data-testid="hrm06-candidate-my-apps-page">
      <div className="mx-auto max-w-4xl space-y-6">
        <div className="rounded-xl border border-slate-200 bg-white p-6 shadow-sm">
          <p className="text-xs font-semibold uppercase tracking-wider text-indigo-600">Candidate Self-Service (R40 / R30 · FORCE RLS Self-Isolated)</p>
          <h1 className="mt-1 text-2xl font-bold text-slate-900">My Job Applications &amp; Offers</h1>
          <p className="mt-1 text-sm text-slate-600">
            Track your application stage, withdraw consent, accept offers via OTP/Signed PDF, and submit your pre-joining form. Separate from STM-02 student admissions.
          </p>
        </div>

        {error && <div className="rounded-lg border border-amber-200 bg-amber-50 px-4 py-3 text-sm text-amber-800">{error}</div>}

        <div className="rounded-xl border border-slate-200 bg-white p-5 shadow-sm">
          {items.length === 0 ? (
            <p className="text-sm text-slate-500">No active applications found for your candidate account.</p>
          ) : (
            <ul className="divide-y divide-slate-100">
              {items.map((a) => (
                <li key={a.id} className="flex items-center justify-between py-3 text-sm">
                  <span className="font-mono text-xs text-slate-700">{a.id}</span>
                  <span className="rounded-full bg-indigo-50 px-2.5 py-0.5 text-xs font-semibold text-indigo-700">{a.stage}</span>
                </li>
              ))}
            </ul>
          )}
        </div>
      </div>
    </div>
  );
}
