'use client';

import { useEffect, useState } from 'react';

interface ExitCaseItem {
  id: string;
  caseNumber: string;
  separationType: string;
  status: string;
  proposedLwd?: string | null;
  approvedLwd?: string | null;
  standardLwd?: string | null;
  waivedDays?: number;
  buyoutRecoveryDays?: number;
  personalEmailVerified?: boolean;
  letterTokenExpiresAt?: string | null;
}

interface ClearanceItem {
  id: string;
  unitCode: string;
  unitName: string;
  owningRoleCode: string;
  status: string;
  duesAmount?: string | null;
}

interface NoticePreview {
  noticeDays: number;
  standardLwd: string;
  effectiveLwd: string;
  shortfallDays: number;
  waivedDays: number;
  buyoutRecoveryDays: number;
}

const EXIT_STAGES = [
  'SUBMITTED',
  'HOD_REVIEWED',
  'APPROVED_ON_NOTICE',
  'CLEARANCE_IN_PROGRESS',
  'READY_FOR_CLOSURE',
  'CLOSED_SEPARATED',
];

export default function MyExitPortalPage() {
  const [cases, setCases] = useState<ExitCaseItem[]>([]);
  const [clearances, setClearances] = useState<ClearanceItem[]>([]);
  const [loading, setLoading] = useState(true);
  const [banner, setBanner] = useState<{ type: 'ok' | 'err'; text: string } | null>(null);

  // Resignation form state
  const [cadre, setCadre] = useState('FACULTY');
  const [proposedLwd, setProposedLwd] = useState('');
  const [personalEmail, setPersonalEmail] = useState('');
  const [reasonText, setReasonText] = useState('');
  const [preview, setPreview] = useState<NoticePreview | null>(null);

  // OTP, Handover, E3 Interview, Withdrawal state
  const [otpCode, setOtpCode] = useState('');
  const [handoverNotes, setHandoverNotes] = useState('');
  const [courseRef, setCourseRef] = useState('');
  const [interviewReasonCode, setInterviewReasonCode] = useState('CAREER_GROWTH');
  const [interviewNarrative, setInterviewNarrative] = useState('');
  const [escalateToOmbuds, setEscalateToOmbuds] = useState(false);
  const [withdrawalReason, setWithdrawalReason] = useState('');

  const activeCase = cases[0] || null;

  async function loadData() {
    setLoading(true);
    try {
      const res = await fetch('/api/my/exit', { cache: 'no-store' });
      const data = await res.json();
      if (res.ok) {
        const list: ExitCaseItem[] = Array.isArray(data.items) ? data.items : [];
        setCases(list);
        if (list[0]?.id) {
          const clrRes = await fetch(`/api/my/exit/clearances?caseId=${list[0].id}`, { cache: 'no-store' });
          if (clrRes.ok) {
            const clrData = await clrRes.json();
            setClearances(Array.isArray(clrData.items) ? clrData.items : []);
          }
        }
      } else {
        setBanner({ type: 'err', text: data.detail || 'Sign in with an active employee session to view your exit portal.' });
      }
    } catch {
      setBanner({ type: 'err', text: 'Unable to reach HRM-07 API Gateway.' });
    } finally {
      setLoading(false);
    }
  }

  useEffect(() => {
    loadData();
  }, []);

  async function handlePreviewNotice() {
    setBanner(null);
    const res = await fetch('/api/my/exit/notice/preview', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ cadre, proposedLwd: proposedLwd || undefined }),
    });
    const data = await res.json();
    if (res.ok) setPreview(data);
    else setBanner({ type: 'err', text: data.detail || 'Notice preview failed.' });
  }

  async function handleSubmitResignation() {
    setBanner(null);
    const res = await fetch('/api/my/exit/resignation', {
      method: 'POST',
      headers: {
        'Content-Type': 'application/json',
        'Idempotency-Key': `resign-${Date.now()}`,
      },
      body: JSON.stringify({
        cadre,
        proposedLwd: proposedLwd || undefined,
        personalEmail,
        reasonText,
        submit: true,
      }),
    });
    const data = await res.json();
    if (res.ok) {
      setBanner({ type: 'ok', text: `Resignation submitted (${data.caseNumber || data.id}). Check personal email for OTP.` });
      await loadData();
    } else {
      setBanner({ type: 'err', text: data.detail || 'Resignation submission failed.' });
    }
  }

  async function handleVerifyOtp() {
    if (!activeCase) return;
    const res = await fetch(`/api/my/exit/resignation/${activeCase.id}/verify-email-otp`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ otp: otpCode }),
    });
    const data = await res.json();
    if (res.ok) {
      setBanner({ type: 'ok', text: 'Personal email verified for post-exit letter delivery.' });
      await loadData();
    } else {
      setBanner({ type: 'err', text: data.detail || 'OTP verification failed.' });
    }
  }

  async function handleSubmitHandover() {
    if (!activeCase) return;
    const res = await fetch(`/api/my/exit/cases/${activeCase.id}/handovers`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ summary: handoverNotes, academicCourseRef: courseRef || undefined }),
    });
    const data = await res.json();
    if (res.ok) setBanner({ type: 'ok', text: 'KT handover recorded and routed for attestation.' });
    else setBanner({ type: 'err', text: data.detail || 'Handover submission failed.' });
  }

  async function handleSubmitInterview(declined: boolean) {
    if (!activeCase) return;
    const res = await fetch(`/api/my/exit/exit-interview/${activeCase.id}`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({
        declined,
        attritionReasonCode: interviewReasonCode,
        responses: { narrative: interviewNarrative },
        escalateToBoardOmbuds: escalateToOmbuds,
      }),
    });
    const data = await res.json();
    if (res.ok) {
      setBanner({
        type: 'ok',
        text: declined
          ? 'Exit interview marked DECLINED (never blocks closure).'
          : 'Confidential E3 exit interview submitted securely.',
      });
    } else {
      setBanner({ type: 'err', text: data.detail || 'Exit interview submission failed.' });
    }
  }

  async function handleRequestWithdrawal() {
    if (!activeCase) return;
    const res = await fetch(`/api/my/exit/resignation/${activeCase.id}/withdraw`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ reason: withdrawalReason }),
    });
    const data = await res.json();
    if (res.ok) {
      setBanner({ type: 'ok', text: 'Withdrawal requested and routed to Principal / HR Manager.' });
      await loadData();
    } else {
      setBanner({ type: 'err', text: data.detail || 'Withdrawal request failed.' });
    }
  }

  return (
    <div className="min-h-screen bg-slate-50 p-6" data-testid="hrm07-my-exit-page">
      <div className="mx-auto max-w-6xl space-y-6">
        {/* Header */}
        <div className="flex flex-wrap items-center justify-between gap-4 rounded-xl border border-slate-200 bg-white p-6 shadow-sm">
          <div>
            <p className="text-xs font-semibold uppercase tracking-wider text-indigo-600">
              HRM-07 · Employee Self-Service Exit Portal (US-034)
            </p>
            <h1 className="mt-1 text-2xl font-bold text-slate-900">My Exit &amp; Offboarding (/my/exit)</h1>
            <p className="mt-1 text-sm text-slate-600">
              Submit voluntary resignation with IST notice preview, track multi-department No-Due clearances, complete KT handover &amp; confidential E3 exit interview, and download post-exit letters.
            </p>
          </div>
          <span
            className="rounded-full bg-indigo-50 px-3.5 py-1.5 text-xs font-semibold text-indigo-700"
            data-testid="hrm07-my-exit-status-badge"
          >
            {activeCase ? `${activeCase.caseNumber} · ${activeCase.status}` : 'NO ACTIVE SEPARATION'}
          </span>
        </div>

        {banner && (
          <div
            data-testid="hrm07-my-exit-banner"
            className={`rounded-lg border px-4 py-3 text-sm ${
              banner.type === 'ok'
                ? 'border-emerald-200 bg-emerald-50 text-emerald-800'
                : 'border-amber-200 bg-amber-50 text-amber-800'
            }`}
          >
            {banner.text}
          </div>
        )}

        {/* 14-State Exit Stepper */}
        <div className="rounded-xl border border-slate-200 bg-white p-5 shadow-sm" data-testid="hrm07-exit-stepper">
          <h2 className="text-sm font-semibold text-slate-800">Separation Progress (IST Notice &amp; Clearance Lifecycle)</h2>
          <div className="mt-4 grid grid-cols-2 gap-2 sm:grid-cols-6">
            {EXIT_STAGES.map((stage) => {
              const isCurrent = activeCase?.status === stage;
              return (
                <div
                  key={stage}
                  className={`rounded-lg border px-3 py-2 text-center text-xs font-medium ${
                    isCurrent
                      ? 'border-indigo-500 bg-indigo-50 text-indigo-700'
                      : 'border-slate-200 bg-slate-50 text-slate-500'
                  }`}
                >
                  {stage.replace(/_/g, ' ')}
                </div>
              );
            })}
          </div>
        </div>

        <div className="grid grid-cols-1 gap-6 lg:grid-cols-2">
          {/* Card 1: Resignation & IST Notice Preview */}
          <section className="rounded-xl border border-slate-200 bg-white p-6 shadow-sm" data-testid="hrm07-resignation-card">
            <h2 className="text-base font-semibold text-slate-900">1. Voluntary Resignation &amp; IST Notice Preview</h2>
            <p className="mt-1 text-xs text-slate-500">
              Notice clock is computed strictly in Asia/Kolkata (IST) using tenant exit policy (zero hard-coded policy numbers).
            </p>
            <div className="mt-4 space-y-3">
              <div className="grid grid-cols-2 gap-3">
                <label className="text-xs font-medium text-slate-700">
                  Cadre
                  <select
                    value={cadre}
                    onChange={(e) => setCadre(e.target.value)}
                    className="mt-1 w-full rounded-lg border border-slate-300 px-3 py-2 text-sm"
                  >
                    <option value="FACULTY">Faculty</option>
                    <option value="ADMIN_STAFF">Admin Staff</option>
                    <option value="PROBATION">Probation</option>
                    <option value="CONTRACT">Contract</option>
                  </select>
                </label>
                <label className="text-xs font-medium text-slate-700">
                  Proposed Last Working Day (IST)
                  <input
                    type="date"
                    value={proposedLwd}
                    onChange={(e) => setProposedLwd(e.target.value)}
                    className="mt-1 w-full rounded-lg border border-slate-300 px-3 py-2 text-sm"
                  />
                </label>
              </div>
              <label className="block text-xs font-medium text-slate-700">
                Personal Email (for post-exit letters &amp; OTP verification)
                <input
                  type="email"
                  placeholder="personal@example.com"
                  value={personalEmail}
                  onChange={(e) => setPersonalEmail(e.target.value)}
                  className="mt-1 w-full rounded-lg border border-slate-300 px-3 py-2 text-sm"
                />
              </label>
              <label className="block text-xs font-medium text-slate-700">
                Resignation Remarks
                <textarea
                  rows={2}
                  value={reasonText}
                  onChange={(e) => setReasonText(e.target.value)}
                  className="mt-1 w-full rounded-lg border border-slate-300 px-3 py-2 text-sm"
                  placeholder="Optional remarks for HOD and HR"
                />
              </label>
              <div className="flex flex-wrap gap-2">
                <button
                  type="button"
                  onClick={handlePreviewNotice}
                  data-testid="hrm07-preview-notice-btn"
                  className="rounded-lg border border-indigo-200 bg-indigo-50 px-3.5 py-2 text-xs font-semibold text-indigo-700 hover:bg-indigo-100"
                >
                  Preview IST Notice / LWD
                </button>
                <button
                  type="button"
                  onClick={handleSubmitResignation}
                  data-testid="hrm07-submit-resignation-btn"
                  className="rounded-lg bg-indigo-600 px-4 py-2 text-xs font-semibold text-white hover:bg-indigo-700"
                >
                  Submit Resignation
                </button>
              </div>
              {preview && (
                <div className="rounded-lg border border-slate-200 bg-slate-50 p-3 text-xs text-slate-700">
                  <div>Standard LWD: <strong>{preview.standardLwd}</strong> ({preview.noticeDays} days)</div>
                  <div>Effective LWD: <strong>{preview.effectiveLwd}</strong> · Shortfall: {preview.shortfallDays}d</div>
                </div>
              )}
              {activeCase && !activeCase.personalEmailVerified && (
                <div className="mt-3 flex items-center gap-2 rounded-lg border border-amber-200 bg-amber-50 p-3">
                  <input
                    type="text"
                    placeholder="Enter 6-digit email OTP"
                    value={otpCode}
                    onChange={(e) => setOtpCode(e.target.value)}
                    className="flex-1 rounded border border-amber-300 bg-white px-2.5 py-1.5 text-xs"
                  />
                  <button
                    type="button"
                    onClick={handleVerifyOtp}
                    className="rounded bg-amber-600 px-3 py-1.5 text-xs font-semibold text-white"
                  >
                    Verify OTP
                  </button>
                </div>
              )}
            </div>
          </section>

          {/* Card 2: Multi-Department No-Due Clearance Checklist */}
          <section className="rounded-xl border border-slate-200 bg-white p-6 shadow-sm" data-testid="hrm07-my-clearances-card">
            <h2 className="text-base font-semibold text-slate-900">2. Multi-Department No-Due Clearances</h2>
            <p className="mt-1 text-xs text-slate-500">
              Data-driven clearance units (IT_ASSETS → IT Manager R41, Library R21, Hostel R22, Facilities R24, Finance R15/R16, Dept HOD R08).
            </p>
            <div className="mt-4 space-y-2">
              {loading ? (
                <div className="text-xs text-slate-500">Loading clearance checklist...</div>
              ) : clearances.length === 0 ? (
                <div className="rounded-lg border border-dashed border-slate-200 p-4 text-xs text-slate-500">
                  No-Due clearance items appear automatically once your separation is approved.
                </div>
              ) : (
                clearances.map((cl) => (
                  <div key={cl.id} className="flex items-center justify-between rounded-lg border border-slate-200 px-3.5 py-2.5 text-xs">
                    <div>
                      <div className="font-semibold text-slate-900">{cl.unitName} ({cl.unitCode})</div>
                      <div className="text-slate-500">Signatory Role: {cl.owningRoleCode}</div>
                    </div>
                    <span className="rounded-full bg-slate-100 px-2.5 py-1 font-semibold text-slate-700">
                      {cl.status}
                    </span>
                  </div>
                ))
              )}
            </div>
          </section>

          {/* Card 3: KT Handover & Confidential E3 Exit Interview */}
          <section className="rounded-xl border border-slate-200 bg-white p-6 shadow-sm" data-testid="hrm07-handover-interview-card">
            <h2 className="text-base font-semibold text-slate-900">3. KT Handover &amp; Confidential E3 Exit Interview</h2>
            <div className="mt-3 space-y-3">
              <div className="grid grid-cols-1 gap-2 sm:grid-cols-2">
                <input
                  type="text"
                  placeholder="KT Handover Summary"
                  value={handoverNotes}
                  onChange={(e) => setHandoverNotes(e.target.value)}
                  className="rounded-lg border border-slate-300 px-3 py-2 text-xs"
                />
                <input
                  type="text"
                  placeholder="Academic Course Ref (optional)"
                  value={courseRef}
                  onChange={(e) => setCourseRef(e.target.value)}
                  className="rounded-lg border border-slate-300 px-3 py-2 text-xs"
                />
              </div>
              <button
                type="button"
                onClick={handleSubmitHandover}
                className="rounded-lg border border-slate-300 bg-white px-3.5 py-1.5 text-xs font-semibold text-slate-700 hover:bg-slate-50"
              >
                Submit KT Handover
              </button>

              <hr className="border-slate-200" />
              <p className="text-xs font-semibold text-slate-700">
                Confidential Exit Interview (Tier E3 — strictly isolated from HOD, R18, R04)
              </p>
              <select
                value={interviewReasonCode}
                onChange={(e) => setInterviewReasonCode(e.target.value)}
                className="w-full rounded-lg border border-slate-300 px-3 py-2 text-xs"
              >
                <option value="CAREER_GROWTH">Career Growth</option>
                <option value="COMPENSATION">Compensation</option>
                <option value="RELOCATION">Relocation</option>
                <option value="WORK_ENVIRONMENT">Work Environment</option>
              </select>
              <textarea
                rows={2}
                placeholder="Confidential feedback (readable only by unconflicted R17/R05 or R31 when escalated)"
                value={interviewNarrative}
                onChange={(e) => setInterviewNarrative(e.target.value)}
                className="w-full rounded-lg border border-slate-300 px-3 py-2 text-xs"
              />
              <label className="flex items-center gap-2 text-xs text-slate-700">
                <input
                  type="checkbox"
                  checked={escalateToOmbuds}
                  onChange={(e) => setEscalateToOmbuds(e.target.checked)}
                />
                Escalate to Board / Ombuds (grants Registrar R31 escalated E3 review)
              </label>
              <div className="flex gap-2">
                <button
                  type="button"
                  onClick={() => handleSubmitInterview(false)}
                  className="rounded-lg bg-indigo-600 px-3.5 py-1.5 text-xs font-semibold text-white"
                >
                  Submit Confidential Interview
                </button>
                <button
                  type="button"
                  onClick={() => handleSubmitInterview(true)}
                  className="rounded-lg border border-slate-300 px-3.5 py-1.5 text-xs font-semibold text-slate-600"
                >
                  Decline Interview
                </button>
              </div>
            </div>
          </section>

          {/* Card 4: Withdrawal & 30-Day Post-Exit Letters */}
          <section className="rounded-xl border border-slate-200 bg-white p-6 shadow-sm" data-testid="hrm07-withdrawal-letters-card">
            <h2 className="text-base font-semibold text-slate-900">4. Withdrawal &amp; 30-Day Post-Exit Letters</h2>
            <p className="mt-1 text-xs text-slate-500">
              Post-exit relieving/experience letters remain downloadable for 30 days (max 5 downloads) via STM-06 signed tokens.
            </p>
            <div className="mt-4 space-y-3">
              <input
                type="text"
                placeholder="Withdrawal request reason"
                value={withdrawalReason}
                onChange={(e) => setWithdrawalReason(e.target.value)}
                className="w-full rounded-lg border border-slate-300 px-3 py-2 text-xs"
              />
              <button
                type="button"
                onClick={handleRequestWithdrawal}
                className="rounded-lg border border-rose-200 bg-rose-50 px-3.5 py-2 text-xs font-semibold text-rose-700 hover:bg-rose-100"
              >
                Request Post-Approval Withdrawal
              </button>
              <div className="rounded-lg border border-slate-200 bg-slate-50 p-3 text-xs text-slate-600">
                {activeCase?.status === 'CLOSED_SEPARATED' ? (
                  <div>
                    Letters issued · Token expires: <strong>{activeCase.letterTokenExpiresAt || '30 days'}</strong> (max 5 downloads).
                  </div>
                ) : (
                  <div>Exit letters become available here upon CLOSED_SEPARATED closure.</div>
                )}
              </div>
            </div>
          </section>
        </div>
      </div>
    </div>
  );
}
