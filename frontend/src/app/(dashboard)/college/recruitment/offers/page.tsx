'use client';

import { RecruitmentNav } from '@/components/hrm06/RecruitmentNav';

export default function Hrm06OffersPage() {
  return (
    <div className="min-h-screen bg-slate-50" data-testid="hrm06-offers-page">
      <RecruitmentNav />
      <div className="mx-auto max-w-7xl space-y-6 p-6">
        <div className="rounded-xl border border-slate-200 bg-white p-6 shadow-sm">
          <h2 className="text-lg font-semibold text-slate-900">Offers, Strict SoD &amp; Atomic Vacancy Lock (R4 Protected)</h2>
          <p className="mt-1 text-sm text-slate-600">
            Supports CTC-band (HRM-05 pay grades) and Consolidated-Pay contracts (OD-15). Principal (R05) approval enforces strict SoD (approver != drafter/reviewer/panelist) with automatic fallback to R06 Vice-Principal / R31 Registrar / Board resolution when R05 sat on the interview panel (OD-09). Releasing an offer atomically reserves 1 vacancy slot via SELECT ... FOR UPDATE (OD-14).
          </p>
          <div className="mt-4 grid grid-cols-1 gap-4 md:grid-cols-3">
            <div className="rounded-lg border border-indigo-100 bg-indigo-50/50 p-4">
              <div className="text-xs font-semibold uppercase text-indigo-600">SoD + Fallback (OD-09)</div>
              <div className="mt-1 text-sm font-medium text-slate-900">R05 Principal → R06 / R31 / Board</div>
            </div>
            <div className="rounded-lg border border-emerald-100 bg-emerald-50/50 p-4">
              <div className="text-xs font-semibold uppercase text-emerald-700">Vacancy Lock (OD-14)</div>
              <div className="mt-1 text-sm font-medium text-slate-900">Atomic Reserve on Release · Auto-Release on Exit</div>
            </div>
            <div className="rounded-lg border border-slate-200 bg-slate-50 p-4">
              <div className="text-xs font-semibold uppercase text-slate-500">Acceptance (OD-16)</div>
              <div className="mt-1 text-sm font-medium text-slate-900">OTP Digital (IP + SHA-256) or Signed STM-06 PDF</div>
            </div>
          </div>
        </div>
      </div>
    </div>
  );
}
