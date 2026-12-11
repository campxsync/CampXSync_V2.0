'use client';

import React, { useEffect, useState } from 'react';

interface SelfFixation {
  id: string;
  fixationReason: string;
  effectiveFrom: string;
  grossMonthly: string;
  totalCtcMonthly: string;
  totalCtcAnnual: string;
  letterDocumentRef?: string | null;
  items?: Array<{ componentCode: string; componentName: string; category: string; monthlyAmount: string; annualAmount: string }>;
}

interface SelfStatProfile {
  versionNo: number;
  effectiveFrom: string;
  epfApplicable: boolean;
  esiApplicable: boolean;
  ptApplicable: boolean;
  ptStateCode?: string | null;
  npsApplicable: boolean;
  uanMasked?: string | null;
  esicMasked?: string | null;
}

export default function MyCompensationPage() {
  const [mounted, setMounted] = useState(false);
  const [currentFixation, setCurrentFixation] = useState<SelfFixation | null>(null);
  const [history, setHistory] = useState<SelfFixation[]>([]);
  const [statProfile, setStatProfile] = useState<SelfStatProfile | null>(null);
  const [error, setError] = useState<string | null>(null);

  const loadSelf = async () => {
    setError(null);
    try {
      const res = await fetch('/api/my/compensation/fixations', { cache: 'no-store' });
      const data = await res.json().catch(() => ({}));
      if (!res.ok) {
        setError(data.detail || `Unable to load compensation profile (HTTP ${res.status})`);
        return;
      }
      setCurrentFixation(data.currentFixation || null);
      setHistory(data.history || []);
      setStatProfile(data.statutoryProfile || null);
    } catch {
      setError('Unable to reach HRM-05 self-service endpoint.');
    }
  };

  useEffect(() => {
    setMounted(true);
    loadSelf();
  }, []);

  if (!mounted) return null;

  return (
    <div className="p-6 max-w-5xl mx-auto space-y-6" data-testid="hrm05-my-compensation-page">
      <div className="border-b pb-4">
        <h1 className="text-2xl font-semibold text-slate-900">My Compensation</h1>
        <p className="text-sm text-slate-600">
          Own-record self-service view of your approved salary structure, fixation letter, and masked statutory applicability profile (HRM05-OD-09). Tax declarations are managed in the Finance (FIN-04) module (HRM05-OD-05).
        </p>
      </div>

      {error && <div role="alert" className="p-3 rounded border border-red-200 bg-red-50 text-red-800 text-sm" data-testid="hrm05-self-error">{error}</div>}

      <section className="rounded-lg border bg-white p-5 shadow-sm space-y-4">
        <h2 className="text-lg font-medium text-slate-900">Current Approved Salary Structure</h2>
        {currentFixation ? (
          <>
            <div className="grid grid-cols-1 md:grid-cols-3 gap-4">
              <div className="p-3 rounded bg-slate-50 border">
                <div className="text-xs text-slate-500">Gross Monthly</div>
                <div className="text-lg font-semibold">{currentFixation.grossMonthly}</div>
              </div>
              <div className="p-3 rounded bg-slate-50 border">
                <div className="text-xs text-slate-500">Total CTC Monthly</div>
                <div className="text-lg font-semibold">{currentFixation.totalCtcMonthly}</div>
              </div>
              <div className="p-3 rounded bg-slate-50 border">
                <div className="text-xs text-slate-500">Total CTC Annual</div>
                <div className="text-lg font-semibold">{currentFixation.totalCtcAnnual}</div>
              </div>
            </div>
            {currentFixation.letterDocumentRef && (
              <div className="text-xs text-slate-600">
                STM-06 Fixation Letter Ref: <span className="font-mono">{currentFixation.letterDocumentRef}</span>
              </div>
            )}
          </>
        ) : (
          <p className="text-sm text-slate-500">No approved salary fixation record is published for your employee profile yet.</p>
        )}
      </section>

      <div className="grid grid-cols-1 md:grid-cols-2 gap-6">
        <section className="rounded-lg border bg-white p-5 shadow-sm space-y-2">
          <h2 className="text-lg font-medium text-slate-900">Statutory Profile (F4 Masked)</h2>
          {statProfile ? (
            <dl className="text-sm space-y-1">
              <div className="flex justify-between"><dt className="text-slate-500">EPF Applicable</dt><dd>{statProfile.epfApplicable ? 'Yes' : 'No'}</dd></div>
              <div className="flex justify-between"><dt className="text-slate-500">ESI Applicable</dt><dd>{statProfile.esiApplicable ? 'Yes' : 'No'}</dd></div>
              <div className="flex justify-between"><dt className="text-slate-500">PT Applicable</dt><dd>{statProfile.ptApplicable ? `Yes (${statProfile.ptStateCode || 'N/A'})` : 'No'}</dd></div>
              <div className="flex justify-between"><dt className="text-slate-500">UAN (Masked)</dt><dd className="font-mono">{statProfile.uanMasked || '—'}</dd></div>
              <div className="flex justify-between"><dt className="text-slate-500">ESIC (Masked)</dt><dd className="font-mono">{statProfile.esicMasked || '—'}</dd></div>
            </dl>
          ) : (
            <p className="text-sm text-slate-500">No statutory profile recorded yet.</p>
          )}
        </section>

        <section className="rounded-lg border bg-white p-5 shadow-sm space-y-3">
          <h2 className="text-lg font-medium text-slate-900">Tax Declarations (FIN-04)</h2>
          <p className="text-sm text-slate-600">
            Annual tax regime and exemption declarations are managed natively in the Finance (FIN-04) module per HRM05-OD-05.
          </p>
        </section>
      </div>

      {history.length > 1 && (
        <section className="rounded-lg border bg-white p-5 shadow-sm">
          <h2 className="text-lg font-medium text-slate-900 mb-2">Effective-Dated History ({history.length})</h2>
          <ul className="text-sm space-y-1">
            {history.map((h) => (
              <li key={h.id} className="flex justify-between py-1 border-b last:border-0">
                <span>{h.effectiveFrom} — {h.fixationReason}</span>
                <span className="font-medium">CTC/yr: {h.totalCtcAnnual}</span>
              </li>
            ))}
          </ul>
        </section>
      )}
    </div>
  );
}
