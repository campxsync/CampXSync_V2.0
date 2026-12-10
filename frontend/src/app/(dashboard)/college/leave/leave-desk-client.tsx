'use client';

import React, { useState } from 'react';
import { Calendar, CheckCircle2, FileText, ShieldAlert, Users, XCircle } from 'lucide-react';

export interface LeaveApplicationItem {
  id: string;
  employeeId: string;
  employeeNo?: string;
  employeeName?: string;
  leaveTypeId: string;
  leaveTypeCode?: string;
  leaveTypeName?: string;
  fromDate: string;
  toDate: string;
  totalDays: number;
  status: string;
  policyVersionId?: string;
  reason?: string;
}

export interface LeaveTypeItem {
  id: string;
  code: string;
  name: string;
  isPaid: boolean;
  halfDayEnabled: boolean;
  isActive: boolean;
}

export interface LeavePolicyItem {
  id: string;
  name: string;
  leaveTypeCode?: string;
  annualQuota: number;
  sandwichRule: boolean;
  currentVersionId?: string;
  isActive: boolean;
}

export interface LeaveDeskClientProps {
  initialState: 'loaded' | 'empty' | 'access-denied' | 'service-unavailable';
  initialApplications: LeaveApplicationItem[];
  initialLeaveTypes: LeaveTypeItem[];
  initialPolicies: LeavePolicyItem[];
  callerRoleCode: string;
  isHrOperator: boolean;
  isHrManager: boolean;
  isApprover: boolean;
  isReadOnly: boolean;
  errorMessage?: string;
}

export function LeaveDeskClient({
  initialState,
  initialApplications,
  initialLeaveTypes,
  initialPolicies,
  callerRoleCode,
  isHrOperator,
  isHrManager,
  isApprover,
  isReadOnly,
  errorMessage,
}: LeaveDeskClientProps) {
  const [applications, setApplications] = useState<LeaveApplicationItem[]>(initialApplications);
  const [leaveTypes] = useState<LeaveTypeItem[]>(initialLeaveTypes);
  const [policies] = useState<LeavePolicyItem[]>(initialPolicies);
  const [activeTab, setActiveTab] = useState<'register' | 'policies' | 'away' | 'delegations'>('register');
  const [banner, setBanner] = useState<{ kind: 'success' | 'error' | 'conflict'; text: string } | null>(null);
  const [busyId, setBusyId] = useState<string | null>(null);
  const [delegatorId, setDelegatorId] = useState<string>('');
  const [delegateId, setDelegateId] = useState<string>('');
  const [delFromDate, setDelFromDate] = useState<string>('2033-09-01');
  const [delToDate, setDelToDate] = useState<string>('2033-09-05');

  if (initialState === 'access-denied') {
    return (
      <div data-testid="hrm02-access-denied" className="rounded-xl border border-amber-200 bg-amber-50 p-6 text-amber-900">
        <div className="flex items-center gap-3">
          <ShieldAlert className="h-5 w-5 text-amber-600" />
          <h2 className="text-base font-semibold">Access Denied (HRM-02)</h2>
        </div>
        <p className="mt-2 text-sm">{errorMessage || 'Your role does not have permission to view this leave desk.'}</p>
      </div>
    );
  }

  if (initialState === 'service-unavailable') {
    return (
      <div data-testid="hrm02-service-unavailable" className="rounded-xl border border-rose-200 bg-rose-50 p-6 text-rose-900">
        <div className="flex items-center gap-3">
          <XCircle className="h-5 w-5 text-rose-600" />
          <h2 className="text-base font-semibold">HRM-02 Leave Service Unavailable</h2>
        </div>
        <p className="mt-2 text-sm">{errorMessage || 'Could not reach HRM-02 Leave Management Service (:8116) via API Gateway.'}</p>
      </div>
    );
  }

  async function handleDecision(appId: string, action: 'approve' | 'reject' | 'return') {
    setBusyId(appId);
    setBanner(null);
    try {
      const payload = action === 'approve' ? { remarks: 'Approved via desk' } : { remarks: `${action} via desk` };
      const res = await fetch('/api/college/leave', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json', 'Idempotency-Key': `ui-${action}-${appId}-${Date.now()}` },
        body: JSON.stringify({ targetPath: `/api/v1/hrm/02/applications/${appId}/${action}`, payload }),
      });
      const data = await res.json().catch(() => ({}));
      if (res.status === 409) {
        setBanner({ kind: 'conflict', text: data?.detail || 'Conflict while processing decision.' });
      } else if (!res.ok) {
        setBanner({ kind: 'error', text: data?.detail || `Failed (${res.status})` });
      } else {
        setApplications((prev) => prev.map((a) => (a.id === appId ? { ...a, status: data.status || a.status } : a)));
        setBanner({ kind: 'success', text: `Application updated to ${data.status || action.toUpperCase()}.` });
      }
    } catch (e: any) {
      setBanner({ kind: 'error', text: e?.message || 'Network error' });
    } finally {
      setBusyId(null);
    }
  }

  return (
    <div data-testid="hrm02-college-desk" className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-3 rounded-xl border border-slate-200 bg-white p-4 shadow-sm">
        <div className="flex items-center gap-2">
          <span data-testid="hrm02-role-badge" className="rounded-full bg-indigo-50 px-3 py-1 text-xs font-semibold text-indigo-700">
            Role: {callerRoleCode}
          </span>
          {isReadOnly && (
            <span data-testid="hrm02-readonly-badge" className="rounded-full bg-slate-100 px-3 py-1 text-xs font-medium text-slate-700">
              View-Only Posture (No Medical Reasons / Docs)
            </span>
          )}
          {isHrManager && (
            <span className="rounded-full bg-emerald-50 px-3 py-1 text-xs font-medium text-emerald-700">
              HR Manager (Policy &amp; Entitlements)
            </span>
          )}
          {isHrOperator && !isHrManager && (
            <span className="rounded-full bg-sky-50 px-3 py-1 text-xs font-medium text-sky-700">
              HR Officer (Operational Admin)
            </span>
          )}
          {isApprover && (
            <span className="rounded-full bg-violet-50 px-3 py-1 text-xs font-medium text-violet-700">
              Approval Authority
            </span>
          )}
        </div>

        <div className="flex gap-2">
          <button
            type="button"
            onClick={() => setActiveTab('register')}
            className={`rounded-lg px-3 py-1.5 text-sm font-medium ${activeTab === 'register' ? 'bg-indigo-600 text-white' : 'bg-slate-100 text-slate-700'}`}
          >
            <FileText className="mr-1.5 inline h-4 w-4" />
            Leave Register ({applications.length})
          </button>
          <button
            type="button"
            onClick={() => setActiveTab('policies')}
            className={`rounded-lg px-3 py-1.5 text-sm font-medium ${activeTab === 'policies' ? 'bg-indigo-600 text-white' : 'bg-slate-100 text-slate-700'}`}
          >
            <Users className="mr-1.5 inline h-4 w-4" />
            Types &amp; Policies ({policies.length})
          </button>
          <button
            type="button"
            onClick={() => setActiveTab('away')}
            className={`rounded-lg px-3 py-1.5 text-sm font-medium ${activeTab === 'away' ? 'bg-indigo-600 text-white' : 'bg-slate-100 text-slate-700'}`}
          >
            <Calendar className="mr-1.5 inline h-4 w-4" />
            Away Calendar
          </button>
          {(isHrManager || isApprover) && (
            <button
              type="button"
              data-testid="hrm02-tab-delegations"
              onClick={() => setActiveTab('delegations')}
              className={`rounded-lg px-3 py-1.5 text-sm font-medium ${activeTab === 'delegations' ? 'bg-indigo-600 text-white' : 'bg-slate-100 text-slate-700'}`}
            >
              Delegations
            </button>
          )}
        </div>
      </div>

      <div data-testid="hrm02-temporary-holiday-notice" className="rounded-lg border border-amber-200 bg-amber-50 px-3 py-2 text-xs text-amber-900">
        Holiday Calendar Notice: Temporary HRM-02 holiday list active until Academic Calendar (ACD-07) authority is connected.
      </div>

      {banner && (
        <div
          data-testid={`hrm02-banner-${banner.kind}`}
          className={`rounded-lg border px-4 py-3 text-sm ${
            banner.kind === 'success'
              ? 'border-emerald-200 bg-emerald-50 text-emerald-900'
              : banner.kind === 'conflict'
                ? 'border-amber-200 bg-amber-50 text-amber-900'
                : 'border-rose-200 bg-rose-50 text-rose-900'
          }`}
        >
          {banner.text}
        </div>
      )}

      {activeTab === 'register' && (
        <div className="overflow-hidden rounded-xl border border-slate-200 bg-white shadow-sm">
          {applications.length === 0 ? (
            <div data-testid="hrm02-empty-state" className="p-8 text-center text-slate-500">
              <CheckCircle2 className="mx-auto mb-2 h-8 w-8 text-slate-300" />
              <p className="text-sm font-medium">No leave applications found in your scope.</p>
            </div>
          ) : (
            <table data-testid="hrm02-register-table" className="min-w-full divide-y divide-slate-200 text-sm">
              <thead className="bg-slate-50 text-left text-xs font-semibold uppercase text-slate-500">
                <tr>
                  <th className="px-4 py-3">Employee</th>
                  <th className="px-4 py-3">Type</th>
                  <th className="px-4 py-3">Dates</th>
                  <th className="px-4 py-3">Days</th>
                  <th className="px-4 py-3">Status</th>
                  {isApprover && <th className="px-4 py-3">Decision</th>}
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-100">
                {applications.map((app) => (
                  <tr key={app.id} className="hover:bg-slate-50">
                    <td className="px-4 py-3 font-medium text-slate-900">
                      {app.employeeName || app.employeeNo || app.employeeId}
                    </td>
                    <td className="px-4 py-3 text-slate-700">{app.leaveTypeCode || app.leaveTypeName}</td>
                    <td className="px-4 py-3 text-slate-600">{app.fromDate} → {app.toDate}</td>
                    <td className="px-4 py-3 text-slate-700">{app.totalDays}</td>
                    <td className="px-4 py-3">
                      <span className="rounded-full bg-slate-100 px-2.5 py-0.5 text-xs font-semibold text-slate-700">
                        {app.status}
                      </span>
                    </td>
                    {isApprover && (
                      <td className="px-4 py-3">
                        {app.status === 'PENDING_APPROVAL' ? (
                          <div className="flex gap-1.5">
                            <button
                              type="button"
                              disabled={busyId === app.id}
                              onClick={() => handleDecision(app.id, 'approve')}
                              className="rounded bg-emerald-600 px-2.5 py-1 text-xs font-medium text-white hover:bg-emerald-700"
                            >
                              Approve
                            </button>
                            <button
                              type="button"
                              disabled={busyId === app.id}
                              onClick={() => handleDecision(app.id, 'reject')}
                              className="rounded bg-rose-600 px-2.5 py-1 text-xs font-medium text-white hover:bg-rose-700"
                            >
                              Reject
                            </button>
                          </div>
                        ) : (
                          <span className="text-xs text-slate-400">—</span>
                        )}
                      </td>
                    )}
                  </tr>
                ))}
              </tbody>
            </table>
          )}
        </div>
      )}

      {activeTab === 'policies' && (
        <div className="grid gap-4 md:grid-cols-2">
          <div className="rounded-xl border border-slate-200 bg-white p-4 shadow-sm">
            <h3 className="mb-3 text-sm font-semibold text-slate-800">Leave Types ({leaveTypes.length})</h3>
            {leaveTypes.length === 0 ? (
              <p className="text-xs text-slate-500">No leave types configured yet.</p>
            ) : (
              <ul className="space-y-2 text-sm">
                {leaveTypes.map((lt) => (
                  <li key={lt.id} className="flex items-center justify-between rounded-lg bg-slate-50 px-3 py-2">
                    <span className="font-medium text-slate-900">{lt.code} — {lt.name}</span>
                    <span className="text-xs text-slate-500">{lt.isPaid ? 'Paid' : 'Unpaid (LWP)'}</span>
                  </li>
                ))}
              </ul>
            )}
          </div>
          <div className="rounded-xl border border-slate-200 bg-white p-4 shadow-sm">
            <h3 className="mb-3 text-sm font-semibold text-slate-800">Versioned Policies ({policies.length})</h3>
            {policies.length === 0 ? (
              <p className="text-xs text-slate-500">No leave policies configured yet.</p>
            ) : (
              <ul className="space-y-2 text-sm">
                {policies.map((p) => (
                  <li key={p.id} className="flex items-center justify-between rounded-lg bg-slate-50 px-3 py-2">
                    <span className="font-medium text-slate-900">{p.name}</span>
                    <span className="text-xs text-slate-500">Quota: {p.annualQuota}d</span>
                  </li>
                ))}
              </ul>
            )}
          </div>
        </div>
      )}

      {activeTab === 'away' && (
        <div className="rounded-xl border border-slate-200 bg-white p-6 shadow-sm">
          <h3 className="mb-2 text-sm font-semibold text-slate-800">Team Away-Calendar</h3>
          <p className="text-xs text-slate-500">
            Showing {applications.filter((a) => ['PENDING_APPROVAL', 'APPROVED', 'SCHEDULED', 'AVAILED'].includes(a.status)).length} active/pending away entries within your scope.
          </p>
        </div>
      )}

      {activeTab === 'delegations' && (
        <form
          data-testid="hrm02-delegation-form"
          onSubmit={async (e) => {
            e.preventDefault();
            setBanner(null);
            const res = await fetch('/api/college/leave', {
              method: 'POST',
              headers: { 'Content-Type': 'application/json' },
              body: JSON.stringify({
                targetPath: '/api/v1/hrm/02/delegations',
                payload: {
                  delegatorId,
                  delegateId,
                  scopeType: 'DEPARTMENT',
                  scopeRefId: 'c08a0000-0000-4000-8000-0000000000d1',
                  validFrom: delFromDate,
                  validTo: delToDate,
                },
              }),
            });
            const data = await res.json().catch(() => ({}));
            if (!res.ok) {
              setBanner({ kind: res.status === 409 ? 'conflict' : 'error', text: data?.detail || 'Delegation failed.' });
            } else {
              setBanner({ kind: 'success', text: `Delegation created (${data.id || 'active'}).` });
            }
          }}
          className="grid gap-3 rounded-xl border border-slate-200 bg-white p-4 shadow-sm md:grid-cols-5"
        >
          <input
            type="text"
            placeholder="Delegator User UUID"
            data-testid="hrm02-del-delegator"
            value={delegatorId}
            onChange={(e) => setDelegatorId(e.target.value)}
            className="rounded-lg border border-slate-300 px-2.5 py-1.5 text-xs"
          />
          <input
            type="text"
            placeholder="Delegate User UUID"
            data-testid="hrm02-del-delegate"
            value={delegateId}
            onChange={(e) => setDelegateId(e.target.value)}
            className="rounded-lg border border-slate-300 px-2.5 py-1.5 text-xs"
          />
          <input
            type="date"
            data-testid="hrm02-del-from"
            value={delFromDate}
            onChange={(e) => setDelFromDate(e.target.value)}
            className="rounded-lg border border-slate-300 px-2.5 py-1.5 text-xs"
          />
          <input
            type="date"
            data-testid="hrm02-del-to"
            value={delToDate}
            onChange={(e) => setDelToDate(e.target.value)}
            className="rounded-lg border border-slate-300 px-2.5 py-1.5 text-xs"
          />
          <button
            type="submit"
            data-testid="hrm02-del-submit-btn"
            className="rounded-lg bg-indigo-600 px-3 py-1.5 text-xs font-semibold text-white hover:bg-indigo-700"
          >
            Create Delegation
          </button>
        </form>
      )}
    </div>
  );
}
