'use client';

import { RecruitmentNav } from '@/components/hrm06/RecruitmentNav';

export default function Hrm06InterviewsPage() {
  return (
    <div className="min-h-screen bg-slate-50" data-testid="hrm06-interviews-page">
      <RecruitmentNav />
      <div className="mx-auto max-w-7xl space-y-6 p-6">
        <div className="rounded-xl border border-slate-200 bg-white p-6 shadow-sm">
          <h2 className="text-lg font-semibold text-slate-900">Multi-Round Interviews, COI Gate &amp; Blind Scorecards</h2>
          <p className="mt-1 text-sm text-slate-600">
            Assigned panelists (R10 Faculty, R08 HOD, and EXTERNAL_PANELIST round-scoped tokens) must submit a mandatory Conflict-of-Interest declaration before viewing candidate dossiers. Peer scores stay blind until own scorecard submission (HRM06-OD-01).
          </p>
          <div className="mt-4 grid grid-cols-1 gap-4 md:grid-cols-3">
            <div className="rounded-lg border border-slate-200 bg-slate-50 p-4">
              <div className="text-xs font-semibold uppercase text-slate-500">COI Gate</div>
              <div className="mt-1 text-sm font-medium text-slate-900">403 CONFLICT_DECLARATION_REQUIRED</div>
            </div>
            <div className="rounded-lg border border-slate-200 bg-slate-50 p-4">
              <div className="text-xs font-semibold uppercase text-slate-500">Blind Review (OD-01)</div>
              <div className="mt-1 text-sm font-medium text-slate-900">Peer Scores Hidden Pre-Submission</div>
            </div>
            <div className="rounded-lg border border-slate-200 bg-slate-50 p-4">
              <div className="text-xs font-semibold uppercase text-slate-500">Quorum &amp; Veto (OD-11)</div>
              <div className="mt-1 text-sm font-medium text-slate-900">Majority HIRE · Zero NO_HIRE Vetoes</div>
            </div>
          </div>
        </div>
      </div>
    </div>
  );
}
