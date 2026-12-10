'use client';

import React, { useEffect, useState } from 'react';

interface CycleItem {
  id: string;
  code: string;
  name: string;
  cycleType: string;
  phaseState: string;
  startDate: string;
  endDate: string;
  minPeerResponders: number;
  rowVersion: number;
}

interface AuditItem {
  id: string;
  action: string;
  actorRole: string;
  correlationId: string;
  createdAt: string;
}

export default function CollegePerformancePage() {
  const [cycles, setCycles] = useState<CycleItem[]>([]);
  const [auditEvents, setAuditEvents] = useState<AuditItem[]>([]);
  const [analytics, setAnalytics] = useState<{ byState?: Record<string, number>; byRatingBand?: Record<string, number> }>({});
  const [loading, setLoading] = useState(true);
  const [errorState, setErrorState] = useState<{ status: number; code: string; message: string } | null>(null);
  const [activeTab, setActiveTab] = useState<'cycles' | 'calibration' | 'audit'>('cycles');

  const [newCode, setNewCode] = useState('');
  const [newName, setNewName] = useState('');
  const [actionMsg, setActionMsg] = useState<string | null>(null);

  async function loadAll() {
    setLoading(true);
    setErrorState(null);
    try {
      const res = await fetch('/api/college/performance?endpoint=cycles', { cache: 'no-store' });
      const data = await res.json().catch(() => ({}));
      if (!res.ok) {
        setErrorState({ status: res.status, code: data.code || `HTTP_${res.status}`, message: data.detail || data.message || 'Access denied or unavailable.' });
        setLoading(false);
        return;
      }
      setCycles(Array.isArray(data.cycles) ? data.cycles : []);

      const [anlRes, audRes] = await Promise.all([
        fetch('/api/college/performance?endpoint=integrations/analytics/summary', { cache: 'no-store' }),
        fetch('/api/college/performance?endpoint=audit', { cache: 'no-store' }),
      ]);
      if (anlRes.ok) {
        setAnalytics(await anlRes.json().catch(() => ({})));
      }
      if (audRes.ok) {
        const audData = await audRes.json().catch(() => ({}));
        setAuditEvents(Array.isArray(audData.auditEvents) ? audData.auditEvents : []);
      }
    } catch (e: any) {
      setErrorState({ status: 503, code: 'HRM04_UNAVAILABLE', message: e?.message || 'Service unavailable.' });
    } finally {
      setLoading(false);
    }
  }

  useEffect(() => {
    loadAll();
  }, []);

  async function handleCreateCycle(e: React.FormEvent) {
    e.preventDefault();
    setActionMsg(null);
    const res = await fetch('/api/college/performance', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({
        targetPath: '/api/v1/hrm/04/cycles',
        payload: { code: newCode, name: newName, startDate: '2026-01-01', endDate: '2026-12-31' },
      }),
    });
    const data = await res.json().catch(() => ({}));
    if (!res.ok) {
      setActionMsg(`Error (${res.status}): ${data.detail || data.code || 'Failed to create cycle'}`);
      return;
    }
    setNewCode('');
    setNewName('');
    setActionMsg(`Cycle ${data.code} created in DRAFT.`);
    loadAll();
  }

  if (loading) {
    return <div className="p-6 text-slate-600" data-testid="hrm04-college-loading">Loading HRM-04 Performance Management Desk...</div>;
  }

  if (errorState) {
    const stateTestId = errorState.status === 403 ? 'hrm04-access-denied' : errorState.status === 409 ? 'hrm04-conflict' : 'hrm04-service-error';
    return (
      <div className="p-6 max-w-3xl mx-auto" data-testid={stateTestId}>
        <div className="rounded-lg border border-rose-200 bg-rose-50 p-6">
          <h1 className="text-lg font-semibold text-rose-900">HRM-04 Performance Management — {errorState.code}</h1>
          <p className="mt-2 text-sm text-rose-700">{errorState.message}</p>
        </div>
      </div>
    );
  }

  return (
    <div className="p-6 space-y-6 bg-slate-50 min-h-screen" data-testid="hrm04-college-desk">
      <div className="flex items-center justify-between">
        <div>
          <p className="text-xs font-medium text-indigo-600 uppercase tracking-wider">/college/performance • HRM-04</p>
          <h1 className="text-2xl font-bold text-slate-900">Performance Management Desk</h1>
        </div>
        <button onClick={loadAll} className="px-3 py-2 text-sm font-medium bg-white border border-slate-200 rounded-md hover:bg-slate-50">
          Refresh
        </button>
      </div>

      <div className="grid grid-cols-1 md:grid-cols-4 gap-4">
        <div className="bg-white p-4 rounded-lg border border-slate-200">
          <p className="text-xs font-medium text-slate-500 uppercase">Total Cycles</p>
          <p className="text-2xl font-bold text-slate-900 tabular-nums mt-1">{cycles.length}</p>
        </div>
        <div className="bg-white p-4 rounded-lg border border-slate-200">
          <p className="text-xs font-medium text-slate-500 uppercase">Calibration Pending</p>
          <p className="text-2xl font-bold text-amber-600 tabular-nums mt-1">{analytics.byState?.CALIBRATION_PENDING ?? 0}</p>
        </div>
        <div className="bg-white p-4 rounded-lg border border-slate-200">
          <p className="text-xs font-medium text-slate-500 uppercase">Finalized</p>
          <p className="text-2xl font-bold text-emerald-600 tabular-nums mt-1">{analytics.byState?.FINALIZED ?? 0}</p>
        </div>
        <div className="bg-white p-4 rounded-lg border border-slate-200">
          <p className="text-xs font-medium text-slate-500 uppercase">Audit Trail Events</p>
          <p className="text-2xl font-bold text-indigo-600 tabular-nums mt-1">{auditEvents.length}</p>
        </div>
      </div>

      <div className="flex gap-2 border-b border-slate-200">
        <button onClick={() => setActiveTab('cycles')} className={`px-4 py-2 text-sm font-medium border-b-2 ${activeTab === 'cycles' ? 'border-indigo-600 text-indigo-600' : 'border-transparent text-slate-600'}`}>
          Appraisal Cycles
        </button>
        <button onClick={() => setActiveTab('calibration')} className={`px-4 py-2 text-sm font-medium border-b-2 ${activeTab === 'calibration' ? 'border-indigo-600 text-indigo-600' : 'border-transparent text-slate-600'}`}>
          Calibration &amp; Distribution
        </button>
        <button onClick={() => setActiveTab('audit')} className={`px-4 py-2 text-sm font-medium border-b-2 ${activeTab === 'audit' ? 'border-indigo-600 text-indigo-600' : 'border-transparent text-slate-600'}`}>
          Read-Only Shared Audit Trail
        </button>
      </div>

      {actionMsg && (
        <div className="p-3 rounded-md bg-indigo-50 border border-indigo-200 text-sm text-indigo-900">{actionMsg}</div>
      )}

      {activeTab === 'cycles' && (
        <div className="space-y-4">
          <form onSubmit={handleCreateCycle} className="bg-white p-4 rounded-lg border border-slate-200 flex flex-wrap gap-3 items-end">
            <div>
              <label className="block text-xs font-medium text-slate-600 mb-1">Cycle Code</label>
              <input value={newCode} onChange={(e) => setNewCode(e.target.value)} placeholder="AY-2026-27" className="px-3 py-1.5 text-sm border border-slate-300 rounded-md" required />
            </div>
            <div className="flex-1 min-w-[200px]">
              <label className="block text-xs font-medium text-slate-600 mb-1">Cycle Name</label>
              <input value={newName} onChange={(e) => setNewName(e.target.value)} placeholder="Annual Faculty & Staff Appraisal" className="w-full px-3 py-1.5 text-sm border border-slate-300 rounded-md" required />
            </div>
            <button type="submit" className="px-4 py-1.5 text-sm font-medium bg-indigo-600 text-white rounded-md hover:bg-indigo-700">
              + New Appraisal Cycle
            </button>
          </form>

          {cycles.length === 0 ? (
            <div className="bg-white p-8 rounded-lg border border-slate-200 text-center text-slate-500" data-testid="hrm04-cycles-empty">
              No appraisal cycles configured yet.
            </div>
          ) : (
            <div className="bg-white rounded-lg border border-slate-200 overflow-hidden">
              <table className="w-full text-sm text-left">
                <thead className="bg-slate-50 text-xs uppercase text-slate-500 border-b border-slate-200">
                  <tr>
                    <th className="px-4 py-3">Code</th>
                    <th className="px-4 py-3">Name</th>
                    <th className="px-4 py-3">Type</th>
                    <th className="px-4 py-3">Phase</th>
                    <th className="px-4 py-3">Window</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-200">
                  {cycles.map((c) => (
                    <tr key={c.id} className="hover:bg-slate-50">
                      <td className="px-4 py-3 font-medium text-slate-900">{c.code}</td>
                      <td className="px-4 py-3 text-slate-700">{c.name}</td>
                      <td className="px-4 py-3 text-slate-600">{c.cycleType}</td>
                      <td className="px-4 py-3"><span className="px-2 py-0.5 text-xs font-medium rounded-full bg-indigo-50 text-indigo-700">{c.phaseState}</span></td>
                      <td className="px-4 py-3 text-slate-600 tabular-nums">{c.startDate} → {c.endDate}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}
        </div>
      )}

      {activeTab === 'calibration' && (
        <div className="bg-white p-6 rounded-lg border border-slate-200">
          <h2 className="text-base font-semibold text-slate-900">Rating Band Distribution (P2 Summary)</h2>
          <p className="text-xs text-slate-500 mt-1">P4 pre-calibration notes and 360 peer identities are strictly masked per role &amp; SoD rules.</p>
          <div className="mt-4 grid grid-cols-2 md:grid-cols-5 gap-3">
            {['OS', 'EE', 'ME', 'NI', 'UN'].map((band) => (
              <div key={band} className="p-3 rounded-md bg-slate-50 border border-slate-200 text-center">
                <div className="text-xs font-semibold text-slate-500">{band}</div>
                <div className="text-xl font-bold text-slate-900 tabular-nums mt-1">{analytics.byRatingBand?.[band] ?? 0}</div>
              </div>
            ))}
          </div>
        </div>
      )}

      {activeTab === 'audit' && (
        <div className="bg-white rounded-lg border border-slate-200 overflow-hidden" data-testid="hrm04-audit-tab">
          <table className="w-full text-sm text-left">
            <thead className="bg-slate-50 text-xs uppercase text-slate-500 border-b border-slate-200">
              <tr>
                <th className="px-4 py-3">Action</th>
                <th className="px-4 py-3">Actor Role</th>
                <th className="px-4 py-3">Correlation ID</th>
                <th className="px-4 py-3">Timestamp</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-200">
              {auditEvents.length === 0 ? (
                <tr><td colSpan={4} className="px-4 py-6 text-center text-slate-500">No HRM-04 audit events recorded yet.</td></tr>
              ) : auditEvents.map((ev) => (
                <tr key={ev.id}>
                  <td className="px-4 py-3 font-medium text-slate-900">{ev.action}</td>
                  <td className="px-4 py-3 text-slate-700">{ev.actorRole}</td>
                  <td className="px-4 py-3 text-slate-500 font-mono text-xs">{ev.correlationId}</td>
                  <td className="px-4 py-3 text-slate-600 tabular-nums">{ev.createdAt}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </div>
  );
}
