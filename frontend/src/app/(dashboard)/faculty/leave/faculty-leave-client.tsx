'use client';

import React, { useState } from 'react';
import { CalendarDays, CheckCircle2, Clock, ShieldAlert, XCircle } from 'lucide-react';

export interface FacultyBalanceItem {
  id: string;
  leaveTypeId: string;
  leaveTypeCode: string;
  leaveTypeName: string;
  opening: number;
  allocated: number;
  consumed: number;
  reserved: number;
  available: number;
}

export interface FacultyApplicationItem {
  id: string;
  leaveTypeCode?: string;
  leaveTypeName?: string;
  fromDate: string;
  toDate: string;
  totalDays: number;
  status: string;
}

export interface FacultyLeaveClientProps {
  initialState: 'loaded' | 'empty' | 'access-denied' | 'service-unavailable';
  initialBalances: FacultyBalanceItem[];
  initialApplications: FacultyApplicationItem[];
  errorMessage?: string;
}

export function FacultyLeaveClient({
  initialState,
  initialBalances,
  initialApplications,
  errorMessage,
}: FacultyLeaveClientProps) {
  const [balances] = useState<FacultyBalanceItem[]>(initialBalances);
  const [applications, setApplications] = useState<FacultyApplicationItem[]>(initialApplications);
  const [banner, setBanner] = useState<{ kind: 'success' | 'error'; text: string } | null>(null);
  const [leaveTypeId, setLeaveTypeId] = useState<string>(initialBalances[0]?.leaveTypeId || '');
  const [fromDate, setFromDate] = useState<string>('2033-08-08');
  const [toDate, setToDate] = useState<string>('2033-08-08');
  const [reason, setReason] = useState<string>('Personal work');
  const [submitting, setSubmitting] = useState<boolean>(false);

  if (initialState === 'access-denied') {
    return (
      <div data-testid="hrm02-faculty-denied" className="rounded-xl border border-amber-200 bg-amber-50 p-6 text-amber-900">
        <ShieldAlert className="mb-2 h-5 w-5 text-amber-600" />
        <p className="text-sm font-medium">{errorMessage || 'Access denied for self-service leave.'}</p>
      </div>
    );
  }

  if (initialState === 'service-unavailable') {
    return (
      <div data-testid="hrm02-faculty-unavailable" className="rounded-xl border border-rose-200 bg-rose-50 p-6 text-rose-900">
        <XCircle className="mb-2 h-5 w-5 text-rose-600" />
        <p className="text-sm font-medium">{errorMessage || 'HRM-02 Leave Service unavailable.'}</p>
      </div>
    );
  }

  async function handleApplySubmit(e: React.FormEvent) {
    e.preventDefault();
    if (!leaveTypeId) {
      setBanner({ kind: 'error', text: 'Select a leave type with available balance.' });
      return;
    }
    setSubmitting(true);
    setBanner(null);
    try {
      const createRes = await fetch('/api/faculty/leave', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({
          targetPath: '/api/v1/hrm/02/applications',
          payload: { leaveTypeId, fromDate, toDate, reason },
        }),
      });
      const created = await createRes.json().catch(() => ({}));
      if (!createRes.ok || !created?.id) {
        setBanner({ kind: 'error', text: created?.detail || 'Could not create leave draft.' });
        return;
      }
      const subRes = await fetch('/api/faculty/leave', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json', 'Idempotency-Key': `ui-sub-${created.id}` },
        body: JSON.stringify({
          targetPath: `/api/v1/hrm/02/applications/${created.id}/submit`,
          payload: {},
        }),
      });
      const submitted = await subRes.json().catch(() => ({}));
      if (!subRes.ok) {
        setBanner({ kind: 'error', text: submitted?.detail || 'Could not submit leave application.' });
        return;
      }
      setApplications((prev) => [submitted, ...prev]);
      setBanner({ kind: 'success', text: `Leave application submitted (${submitted.status || 'PENDING_APPROVAL'}).` });
    } finally {
      setSubmitting(false);
    }
  }

  async function handleWithdraw(appId: string) {
    setBanner(null);
    const res = await fetch('/api/faculty/leave', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ targetPath: `/api/v1/hrm/02/applications/${appId}/withdraw`, payload: {} }),
    });
    const data = await res.json().catch(() => ({}));
    if (!res.ok) {
      setBanner({ kind: 'error', text: data?.detail || 'Could not withdraw leave.' });
    } else {
      setApplications((prev) => prev.map((a) => (a.id === appId ? { ...a, status: 'WITHDRAWN' } : a)));
      setBanner({ kind: 'success', text: 'Leave application withdrawn and reserved balance released.' });
    }
  }

  return (
    <div data-testid="hrm02-faculty-desk" className="space-y-6">
      {banner && (
        <div className={`rounded-lg border px-4 py-3 text-sm ${banner.kind === 'success' ? 'border-emerald-200 bg-emerald-50 text-emerald-900' : 'border-rose-200 bg-rose-50 text-rose-900'}`}>
          {banner.text}
        </div>
      )}

      <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
        {balances.length === 0 ? (
          <div data-testid="hrm02-faculty-empty-balances" className="col-span-full rounded-xl border border-slate-200 bg-white p-6 text-center text-sm text-slate-500">
            <Clock className="mx-auto mb-2 h-6 w-6 text-slate-300" />
            No leave balances allocated for the current period yet.
          </div>
        ) : (
          balances.map((b) => (
            <div key={b.id} className="rounded-xl border border-slate-200 bg-white p-4 shadow-sm">
              <div className="flex items-center justify-between">
                <span className="text-xs font-semibold uppercase text-indigo-600">{b.leaveTypeCode}</span>
                <CalendarDays className="h-4 w-4 text-slate-400" />
              </div>
              <p className="mt-1 text-2xl font-bold text-slate-900">{b.available}d</p>
              <p className="text-xs text-slate-500">{b.leaveTypeName}</p>
              <div className="mt-3 flex justify-between border-t border-slate-100 pt-2 text-[11px] text-slate-500">
                <span>Alloc: {b.allocated}</span>
                <span>Used: {b.consumed}</span>
                <span>Rsrv: {b.reserved}</span>
              </div>
            </div>
          ))
        )}
      </div>

      <form onSubmit={handleApplySubmit} data-testid="hrm02-faculty-apply-form" className="grid gap-3 rounded-xl border border-slate-200 bg-white p-4 shadow-sm md:grid-cols-5">
        <div>
          <label className="mb-1 block text-xs font-medium text-slate-600">Leave Type</label>
          <select
            data-testid="hrm02-apply-leave-type"
            value={leaveTypeId}
            onChange={(e) => setLeaveTypeId(e.target.value)}
            className="w-full rounded-lg border border-slate-300 px-2.5 py-1.5 text-sm"
          >
            {balances.map((b) => (
              <option key={b.leaveTypeId} value={b.leaveTypeId}>
                {b.leaveTypeCode} ({b.available}d)
              </option>
            ))}
          </select>
        </div>
        <div>
          <label className="mb-1 block text-xs font-medium text-slate-600">From Date</label>
          <input
            type="date"
            data-testid="hrm02-apply-from"
            value={fromDate}
            onChange={(e) => setFromDate(e.target.value)}
            className="w-full rounded-lg border border-slate-300 px-2.5 py-1.5 text-sm"
          />
        </div>
        <div>
          <label className="mb-1 block text-xs font-medium text-slate-600">To Date</label>
          <input
            type="date"
            data-testid="hrm02-apply-to"
            value={toDate}
            onChange={(e) => setToDate(e.target.value)}
            className="w-full rounded-lg border border-slate-300 px-2.5 py-1.5 text-sm"
          />
        </div>
        <div>
          <label className="mb-1 block text-xs font-medium text-slate-600">Reason</label>
          <input
            type="text"
            data-testid="hrm02-apply-reason"
            value={reason}
            onChange={(e) => setReason(e.target.value)}
            className="w-full rounded-lg border border-slate-300 px-2.5 py-1.5 text-sm"
          />
        </div>
        <div className="flex items-end">
          <button
            type="submit"
            disabled={submitting || balances.length === 0}
            data-testid="hrm02-apply-submit-btn"
            className="w-full rounded-lg bg-indigo-600 px-3 py-2 text-sm font-semibold text-white hover:bg-indigo-700 disabled:opacity-50"
          >
            {submitting ? 'Submitting...' : 'Submit Leave'}
          </button>
        </div>
      </form>

      <div className="overflow-hidden rounded-xl border border-slate-200 bg-white shadow-sm">
        <div className="border-b border-slate-200 px-4 py-3">
          <h3 className="text-sm font-semibold text-slate-800">My Leave Applications ({applications.length})</h3>
        </div>
        {applications.length === 0 ? (
          <div data-testid="hrm02-faculty-empty-apps" className="p-8 text-center text-sm text-slate-500">
            <CheckCircle2 className="mx-auto mb-2 h-6 w-6 text-slate-300" />
            You have no leave applications yet.
          </div>
        ) : (
          <table className="min-w-full divide-y divide-slate-200 text-sm">
            <thead className="bg-slate-50 text-left text-xs font-semibold uppercase text-slate-500">
              <tr>
                <th className="px-4 py-3">Type</th>
                <th className="px-4 py-3">Dates</th>
                <th className="px-4 py-3">Days</th>
                <th className="px-4 py-3">Status</th>
                <th className="px-4 py-3">Actions</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-100">
              {applications.map((app) => (
                <tr key={app.id}>
                  <td className="px-4 py-3 font-medium">{app.leaveTypeCode || app.leaveTypeName}</td>
                  <td className="px-4 py-3 text-slate-600">{app.fromDate} → {app.toDate}</td>
                  <td className="px-4 py-3">{app.totalDays}</td>
                  <td className="px-4 py-3">
                    <span className="rounded-full bg-slate-100 px-2.5 py-0.5 text-xs font-semibold text-slate-700">{app.status}</span>
                  </td>
                  <td className="px-4 py-3">
                    {['DRAFT', 'SUBMITTED', 'PENDING_APPROVAL'].includes(app.status) ? (
                      <button
                        type="button"
                        onClick={() => handleWithdraw(app.id)}
                        className="rounded bg-slate-200 px-2.5 py-1 text-xs font-medium text-slate-800 hover:bg-slate-300"
                      >
                        Withdraw
                      </button>
                    ) : (
                      <span className="text-xs text-slate-400">—</span>
                    )}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        )}
      </div>
    </div>
  );
}
