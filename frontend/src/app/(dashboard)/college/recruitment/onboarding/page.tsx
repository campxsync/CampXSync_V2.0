'use client';

import { useEffect, useState } from 'react';
import { RecruitmentNav } from '@/components/hrm06/RecruitmentNav';

interface ReadinessSummary {
  projectionTier: string;
  openRequisitions: number;
  approvedVacancies: number;
  reservedVacancies: number;
  filledVacancies: number;
  upcomingJoiners: Array<{
    onboardingCaseId: string;
    expectedJoiningDate: string;
    handoffStatus: string;
    readinessTasksCompleted: number;
    readinessTasksTotal: number;
  }>;
}

export default function Hrm06OnboardingPage() {
  const [readiness, setReadiness] = useState<ReadinessSummary | null>(null);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    fetch('/api/hrm/06/campus-readiness', { cache: 'no-store' })
      .then((r) => r.json().then((d) => ({ ok: r.ok, d })))
      .then(({ ok, d }) => {
        if (!ok) throw new Error(d.detail || 'Unable to load campus readiness');
        setReadiness(d);
      })
      .catch((e: unknown) => setError(e instanceof Error ? e.message : 'Readiness unavailable'));
  }, []);

  return (
    <div className="min-h-screen bg-slate-50" data-testid="hrm06-onboarding-page">
      <RecruitmentNav />
      <div className="mx-auto max-w-7xl space-y-6 p-6">
        <div className="grid grid-cols-1 gap-4 md:grid-cols-4">
          <div className="rounded-xl border border-slate-200 bg-white p-4 shadow-sm">
            <div className="text-xs font-semibold uppercase text-slate-500">Projection Tier</div>
            <div className="mt-1 text-xl font-bold text-indigo-700" data-testid="hrm06-readiness-tier">
              {readiness?.projectionTier ?? 'R2'}
            </div>
          </div>
          <div className="rounded-xl border border-slate-200 bg-white p-4 shadow-sm">
            <div className="text-xs font-semibold uppercase text-slate-500">Approved Vacancies</div>
            <div className="mt-1 text-xl font-bold tabular-nums text-slate-900">{readiness?.approvedVacancies ?? 0}</div>
          </div>
          <div className="rounded-xl border border-slate-200 bg-white p-4 shadow-sm">
            <div className="text-xs font-semibold uppercase text-slate-500">Reserved (Offers)</div>
            <div className="mt-1 text-xl font-bold tabular-nums text-amber-600">{readiness?.reservedVacancies ?? 0}</div>
          </div>
          <div className="rounded-xl border border-slate-200 bg-white p-4 shadow-sm">
            <div className="text-xs font-semibold uppercase text-slate-500">Filled (Day-1 Handed Off)</div>
            <div className="mt-1 text-xl font-bold tabular-nums text-emerald-600">{readiness?.filledVacancies ?? 0}</div>
          </div>
        </div>

        {error && <div className="rounded-lg border border-amber-200 bg-amber-50 px-4 py-3 text-sm text-amber-800">{error}</div>}

        <div className="overflow-hidden rounded-xl border border-slate-200 bg-white shadow-sm">
          <div className="border-b border-slate-200 px-5 py-4">
            <h2 className="text-base font-semibold text-slate-900">Campus Onboarding Readiness Checklist (R2 View · Zero R3/R4 PII)</h2>
          </div>
          <table className="min-w-full divide-y divide-slate-200 text-sm">
            <thead className="bg-slate-50 text-left text-xs font-semibold uppercase tracking-wider text-slate-500">
              <tr>
                <th className="px-4 py-3">Onboarding Case Ref</th>
                <th className="px-4 py-3">Expected Joining Date</th>
                <th className="px-4 py-3">IT / Library / Facilities Tasks</th>
                <th className="px-4 py-3">Day-1 Handoff Status</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-100">
              {(readiness?.upcomingJoiners ?? []).length === 0 ? (
                <tr><td colSpan={4} className="px-4 py-8 text-center text-slate-400">No upcoming joiners in readiness queue.</td></tr>
              ) : (
                readiness!.upcomingJoiners.map((j) => (
                  <tr key={j.onboardingCaseId}>
                    <td className="px-4 py-3 font-mono text-xs text-slate-700">{j.onboardingCaseId}</td>
                    <td className="px-4 py-3 tabular-nums">{j.expectedJoiningDate}</td>
                    <td className="px-4 py-3 font-mono text-xs tabular-nums">
                      {j.readinessTasksCompleted} / {j.readinessTasksTotal}
                    </td>
                    <td className="px-4 py-3">
                      <span className="inline-flex rounded-full bg-emerald-50 px-2.5 py-0.5 text-xs font-semibold text-emerald-700">
                        {j.handoffStatus}
                      </span>
                    </td>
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
