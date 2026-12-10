'use client';

import React, { useEffect, useState } from 'react';

interface GoalDraft {
  title: string;
  category: string;
  weightage: number;
  targetMetric: string;
}

export default function FacultyPerformancePage() {
  const [cycles, setCycles] = useState<any[]>([]);
  const [loading, setLoading] = useState(true);
  const [errorState, setErrorState] = useState<{ status: number; code: string; message: string } | null>(null);
  const [goals, setGoals] = useState<GoalDraft[]>([
    { title: 'Teaching & Curriculum Delivery', category: 'TEACHING', weightage: 60, targetMetric: 'Student feedback >= 4.2/5' },
    { title: 'Research Publications & Grants', category: 'RESEARCH', weightage: 40, targetMetric: '2 peer-reviewed papers' },
  ]);
  const [statusMsg, setStatusMsg] = useState<string | null>(null);

  const totalWeight = goals.reduce((acc, g) => acc + Number(g.weightage || 0), 0);

  useEffect(() => {
    async function load() {
      setLoading(true);
      setErrorState(null);
      try {
        const res = await fetch('/api/faculty/performance', { cache: 'no-store' });
        const data = await res.json().catch(() => ({}));
        if (!res.ok) {
          setErrorState({ status: res.status, code: data.code || `HTTP_${res.status}`, message: data.detail || data.message || 'Access denied.' });
          setLoading(false);
          return;
        }
        setCycles(Array.isArray(data.cycles) ? data.cycles : []);
      } catch (e: any) {
        setErrorState({ status: 503, code: 'HRM04_UNAVAILABLE', message: e?.message || 'Service unavailable.' });
      } finally {
        setLoading(false);
      }
    }
    load();
  }, []);

  async function handleSubmitGoals() {
    setStatusMsg(null);
    if (!cycles.length) {
      setStatusMsg('No active appraisal cycle available.');
      return;
    }
    const res = await fetch('/api/faculty/performance', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({
        targetPath: `/api/v1/hrm/04/cycles/${cycles[0].id}/goals`,
        payload: { goalType: 'KRA', submit: true, goals },
      }),
    });
    const data = await res.json().catch(() => ({}));
    if (!res.ok) {
      setStatusMsg(`Validation/Error (${res.status}): ${data.detail || data.code || 'Submission rejected'}`);
      return;
    }
    setStatusMsg(`Goals submitted (${data.approvalStatus}, total ${data.totalWeightage}%).`);
  }

  if (loading) {
    return <div className="p-6 text-slate-600" data-testid="hrm04-faculty-loading">Loading HRM-04 Faculty Performance Desk...</div>;
  }

  if (errorState) {
    return (
      <div className="p-6 max-w-3xl mx-auto" data-testid={errorState.status === 403 ? 'hrm04-access-denied' : 'hrm04-service-error'}>
        <div className="rounded-lg border border-rose-200 bg-rose-50 p-6">
          <h1 className="text-lg font-semibold text-rose-900">HRM-04 Self-Service — {errorState.code}</h1>
          <p className="mt-2 text-sm text-rose-700">{errorState.message}</p>
        </div>
      </div>
    );
  }

  return (
    <div className="p-6 space-y-6 bg-slate-50 min-h-screen" data-testid="hrm04-faculty-desk">
      <div>
        <p className="text-xs font-medium text-indigo-600 uppercase tracking-wider">/faculty/performance • Own Record Only</p>
        <h1 className="text-2xl font-bold text-slate-900">My Performance &amp; KRAs</h1>
      </div>

      <div className="bg-white p-4 rounded-lg border border-slate-200 flex items-center justify-between">
        <div>
          <p className="text-xs font-medium text-slate-500 uppercase">Active Cycle</p>
          <p className="text-sm font-semibold text-slate-900 mt-0.5">
            {cycles.length > 0 ? `${cycles[0].name} (${cycles[0].phaseState})` : 'No active appraisal cycle'}
          </p>
        </div>
        <span className={`px-3 py-1 rounded-full text-xs font-semibold ${totalWeight === 100 ? 'bg-emerald-50 text-emerald-700' : 'bg-amber-50 text-amber-700'}`}>
          KRA Weightage Sum: {totalWeight}% (OKRs Excluded)
        </span>
      </div>

      {statusMsg && (
        <div className="p-3 rounded-md bg-indigo-50 border border-indigo-200 text-sm text-indigo-900">{statusMsg}</div>
      )}

      <div className="bg-white p-5 rounded-lg border border-slate-200 space-y-4">
        <div className="flex items-center justify-between">
          <h2 className="text-base font-semibold text-slate-900">KRA / KPI Goal Proposal</h2>
          <button
            onClick={handleSubmitGoals}
            className="px-4 py-1.5 text-sm font-medium bg-indigo-600 text-white rounded-md hover:bg-indigo-700"
          >
            Submit KRAs (100%)
          </button>
        </div>
        <div className="space-y-3">
          {goals.map((g, idx) => (
            <div key={idx} className="grid grid-cols-1 md:grid-cols-4 gap-3 p-3 rounded-md bg-slate-50 border border-slate-200">
              <input
                value={g.title}
                onChange={(e) => setGoals(goals.map((x, i) => (i === idx ? { ...x, title: e.target.value } : x)))}
                className="px-2.5 py-1.5 text-sm border border-slate-300 rounded bg-white"
              />
              <select
                value={g.category}
                onChange={(e) => setGoals(goals.map((x, i) => (i === idx ? { ...x, category: e.target.value } : x)))}
                className="px-2.5 py-1.5 text-sm border border-slate-300 rounded bg-white"
              >
                <option value="TEACHING">TEACHING</option>
                <option value="RESEARCH">RESEARCH</option>
                <option value="ADMINISTRATIVE">ADMINISTRATIVE</option>
                <option value="OPERATIONAL">OPERATIONAL</option>
              </select>
              <input
                type="number"
                value={g.weightage}
                onChange={(e) => setGoals(goals.map((x, i) => (i === idx ? { ...x, weightage: Number(e.target.value) } : x)))}
                className="px-2.5 py-1.5 text-sm border border-slate-300 rounded bg-white tabular-nums"
              />
              <input
                value={g.targetMetric}
                onChange={(e) => setGoals(goals.map((x, i) => (i === idx ? { ...x, targetMetric: e.target.value } : x)))}
                className="px-2.5 py-1.5 text-sm border border-slate-300 rounded bg-white"
              />
            </div>
          ))}
        </div>
      </div>

      <div className="bg-white p-5 rounded-lg border border-slate-200">
        <h2 className="text-base font-semibold text-slate-900">Anonymized 360-Degree Peer Feedback</h2>
        <p className="text-sm text-slate-600 mt-1">
          Aggregated 360-degree peer feedback remains masked until at least 3 peer responses are submitted (HRM04-OD-02). Individual peer identities are never shown.
        </p>
      </div>
    </div>
  );
}
