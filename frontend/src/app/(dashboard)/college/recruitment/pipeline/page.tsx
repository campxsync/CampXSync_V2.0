'use client';

import { useEffect, useState } from 'react';
import { RecruitmentNav } from '@/components/hrm06/RecruitmentNav';

interface ApplicationRow {
  id: string;
  candidateName: string;
  isInternal: boolean;
  stage: string;
  meritRank: number | null;
  duplicateFlag: boolean;
  appliedAt: string;
}

export default function Hrm06PipelinePage() {
  const [items, setItems] = useState<ApplicationRow[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    fetch('/api/hrm/06/applications', { cache: 'no-store' })
      .then((r) => r.json().then((d) => ({ ok: r.ok, d })))
      .then(({ ok, d }) => {
        if (!ok) throw new Error(d.detail || 'Access denied or service unavailable');
        setItems(Array.isArray(d.items) ? d.items : []);
      })
      .catch((e: unknown) => setError(e instanceof Error ? e.message : 'Failed to load ATS pipeline'))
      .finally(() => setLoading(false));
  }, []);

  return (
    <div className="min-h-screen bg-slate-50" data-testid="hrm06-pipeline-page">
      <RecruitmentNav />
      <div className="mx-auto max-w-7xl space-y-6 p-6">
        <div className="flex items-center justify-between">
          <div>
            <h2 className="text-lg font-semibold text-slate-900">ATS Candidate Pipeline (R3 Protected)</h2>
            <p className="text-xs text-slate-500">State x Role x Guard transitions enforced in Java · Append-only rec_stage_history</p>
          </div>
        </div>
        {error && <div className="rounded-lg border border-amber-200 bg-amber-50 px-4 py-3 text-sm text-amber-800">{error}</div>}
        <div className="overflow-hidden rounded-xl border border-slate-200 bg-white shadow-sm">
          <table className="min-w-full divide-y divide-slate-200 text-sm">
            <thead className="bg-slate-50 text-left text-xs font-semibold uppercase tracking-wider text-slate-500">
              <tr>
                <th className="px-4 py-3">Candidate</th>
                <th className="px-4 py-3">Track</th>
                <th className="px-4 py-3">ATS Stage</th>
                <th className="px-4 py-3">Merit Rank</th>
                <th className="px-4 py-3">Duplicate</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-100">
              {loading ? (
                <tr><td colSpan={5} className="px-4 py-8 text-center text-slate-400">Loading pipeline...</td></tr>
              ) : items.length === 0 ? (
                <tr><td colSpan={5} className="px-4 py-8 text-center text-slate-400">No applications in pipeline yet.</td></tr>
              ) : (
                items.map((a) => (
                  <tr key={a.id} className="hover:bg-slate-50">
                    <td className="px-4 py-3 font-medium text-slate-900">{a.candidateName}</td>
                    <td className="px-4 py-3 text-xs">{a.isInternal ? 'INTERNAL (HRM-01)' : 'EXTERNAL'}</td>
                    <td className="px-4 py-3">
                      <span className="inline-flex rounded-full bg-slate-100 px-2.5 py-0.5 text-xs font-semibold text-slate-700">{a.stage}</span>
                    </td>
                    <td className="px-4 py-3 font-mono text-xs">{a.meritRank ?? '—'}</td>
                    <td className="px-4 py-3 text-xs">{a.duplicateFlag ? 'Flagged' : 'Clean'}</td>
                  </tr>
                ))
              )}
            </tbody>
          </table>
        </div>
      </div>
    </div>
  );
}
