'use client';

import { useState } from 'react';
import { Card, CardContent, CardHeader, CardTitle } from '@/components/ui/card';
import { Button } from '@/components/ui/button';
import { Badge } from '@/components/ui/badge';
import { Input } from '@/components/ui/input';

export interface AttendanceRecordItem {
  id: string;
  employeeId: string;
  employeeNo?: string;
  attendanceDate: string;
  status: string;
  lifecycleState: string;
  workedMinutes?: number;
  lateMinutes?: number;
  overtimeMinutes?: number;
  isRegularized?: boolean;
}

export interface RegularizationItem {
  id: string;
  employeeId: string;
  employeeNo?: string;
  attendanceDate: string;
  requestType: string;
  status: string;
  rowVersion: number;
}

export interface ShiftItem {
  id: string;
  code: string;
  name: string;
  shiftType: string;
  startTime: string;
  endTime: string;
  isNightShift: boolean;
}

export interface AttendancePolicyItem {
  id: string;
  name: string;
  scopeType: string;
  versionNumber?: number;
  graceMinutes?: number;
  backdateWindowDays?: number;
}

interface Props {
  callerCode: string;
  isHrManager: boolean;
  isHrOperator: boolean;
  isApprover: boolean;
  isReadOnly: boolean;
  initialState: 'loaded' | 'empty' | 'access-denied' | 'service-unavailable';
  initialRecords: AttendanceRecordItem[];
  initialRegularizations: RegularizationItem[];
  initialShifts: ShiftItem[];
  initialPolicies: AttendancePolicyItem[];
  errorMessage?: string;
}

export function AttendanceHrDeskClient({
  callerCode,
  isHrManager,
  isHrOperator,
  isApprover,
  isReadOnly,
  initialState,
  initialRecords,
  initialRegularizations,
  initialShifts,
  initialPolicies,
  errorMessage,
}: Props) {
  const [tab, setTab] = useState<'records' | 'regularizations' | 'shifts' | 'policies'>('records');
  const [records, setRecords] = useState(initialRecords);
  const [regularizations, setRegularizations] = useState(initialRegularizations);
  const [shifts] = useState(initialShifts);
  const [policies] = useState(initialPolicies);
  const [statusBanner, setStatusBanner] = useState<{ kind: 'ok' | 'validation' | 'conflict' | 'error'; msg: string } | null>(
    errorMessage ? { kind: 'error', msg: errorMessage } : null
  );
  const [reconDate, setReconDate] = useState(() => new Date().toISOString().slice(0, 10));
  const [remarks, setRemarks] = useState('');

  if (initialState === 'access-denied') {
    return (
      <Card data-testid="hrm03-access-denied">
        <CardHeader><CardTitle>Access Denied</CardTitle></CardHeader>
        <CardContent><p className="text-sm text-red-600">{errorMessage || 'Forbidden'}</p></CardContent>
      </Card>
    );
  }

  if (initialState === 'service-unavailable') {
    return (
      <Card data-testid="hrm03-service-unavailable">
        <CardHeader><CardTitle>Service Unavailable</CardTitle></CardHeader>
        <CardContent><p className="text-sm text-amber-700">{errorMessage || 'HRM-03 unavailable'}</p></CardContent>
      </Card>
    );
  }

  async function postAction(targetPath: string, payload: Record<string, unknown>, idempotencyKey?: string) {
    setStatusBanner(null);
    const res = await fetch('/api/college/attendance-hr', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ targetPath, payload, idempotencyKey }),
    });
    const data = await res.json().catch(() => ({}));
    if (res.status === 409) {
      setStatusBanner({ kind: 'conflict', msg: data?.detail || 'Conflict occurred.' });
      return null;
    }
    if (res.status === 400 || res.status === 422) {
      setStatusBanner({ kind: 'validation', msg: data?.detail || 'Validation error.' });
      return null;
    }
    if (!res.ok) {
      setStatusBanner({ kind: 'error', msg: data?.detail || `Request failed (${res.status})` });
      return null;
    }
    return data;
  }

  async function refreshData() {
    const [recRes, regRes] = await Promise.all([
      fetch('/api/college/attendance-hr?endpoint=records'),
      fetch('/api/college/attendance-hr?endpoint=regularizations'),
    ]);
    if (recRes.ok) {
      const j = await recRes.json().catch(() => ({}));
      setRecords(Array.isArray(j?.items) ? j.items : []);
    }
    if (regRes.ok) {
      const j = await regRes.json().catch(() => ({}));
      setRegularizations(Array.isArray(j?.items) ? j.items : []);
    }
  }

  async function handleRunReconciliation() {
    const out = await postAction('/api/v1/hrm/03/reconciliation/run', { attendanceDate: reconDate });
    if (out) {
      setStatusBanner({
        kind: 'ok',
        msg: `Reconciliation complete: absent=${out.markedAbsent}, onLeave=${out.markedOnLeave}, deferred=${out.reconciliationDeferred}`,
      });
      await refreshData();
    }
  }

  async function handleFinalizeDay() {
    const out = await postAction('/api/v1/hrm/03/finalization/lock', { fromDate: reconDate, toDate: reconDate });
    if (out) {
      setStatusBanner({ kind: 'ok', msg: `Finalized ${out.finalizedCount} attendance record(s) for ${reconDate}.` });
      await refreshData();
    }
  }

  async function handleDecide(regId: string, action: 'approve' | 'reject' | 'return') {
    const out = await postAction(
      `/api/v1/hrm/03/regularizations/${regId}/${action}`,
      { remarks: remarks || `Decision: ${action}` },
      `reg-${action}-${regId}-${Date.now()}`
    );
    if (out) {
      setStatusBanner({ kind: 'ok', msg: `Regularization ${regId} -> ${out.status}` });
      await refreshData();
    }
  }

  return (
    <div className="space-y-4" data-testid="hrm03-college-desk">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <div className="flex items-center gap-2">
          <Badge variant="outline" data-testid="hrm03-role-badge">Role: {callerCode}</Badge>
          {isReadOnly && <Badge variant="outline" data-testid="hrm03-readonly-badge">Read-Only Administrative View</Badge>}
        </div>
        {isHrOperator && !isReadOnly && (
          <div className="flex items-center gap-2">
            <Input type="date" value={reconDate} onChange={(e) => setReconDate(e.target.value)} className="w-40" />
            <Button size="sm" variant="outline" onClick={handleRunReconciliation} data-testid="hrm03-run-recon-btn">
              Run Reconciliation
            </Button>
            {isHrManager && (
              <Button size="sm" onClick={handleFinalizeDay} data-testid="hrm03-finalize-btn">
                Finalize Day
              </Button>
            )}
          </div>
        )}
      </div>

      {statusBanner && (
        <div
          data-testid={`hrm03-banner-${statusBanner.kind}`}
          className={`rounded-md border p-3 text-sm ${
            statusBanner.kind === 'ok' ? 'border-emerald-300 bg-emerald-50 text-emerald-900'
            : statusBanner.kind === 'conflict' ? 'border-amber-300 bg-amber-50 text-amber-900'
            : 'border-red-300 bg-red-50 text-red-900'
          }`}
        >
          {statusBanner.msg}
        </div>
      )}

      <div className="grid grid-cols-2 gap-3 md:grid-cols-4">
        <Card><CardHeader className="pb-1"><CardTitle className="text-xs text-muted-foreground">Daily Records</CardTitle></CardHeader><CardContent className="text-2xl font-semibold">{records.length}</CardContent></Card>
        <Card><CardHeader className="pb-1"><CardTitle className="text-xs text-muted-foreground">Pending Regularizations</CardTitle></CardHeader><CardContent className="text-2xl font-semibold">{regularizations.filter((r) => r.status === 'PENDING_APPROVAL').length}</CardContent></Card>
        <Card><CardHeader className="pb-1"><CardTitle className="text-xs text-muted-foreground">Shifts</CardTitle></CardHeader><CardContent className="text-2xl font-semibold">{shifts.length}</CardContent></Card>
        <Card><CardHeader className="pb-1"><CardTitle className="text-xs text-muted-foreground">Policies</CardTitle></CardHeader><CardContent className="text-2xl font-semibold">{policies.length}</CardContent></Card>
      </div>

      <div className="flex gap-2">
        {(['records', 'regularizations', 'shifts', 'policies'] as const).map((t) => (
          <Button key={t} size="sm" variant={tab === t ? 'primary' : 'outline'} onClick={() => setTab(t)}>
            {t.charAt(0).toUpperCase() + t.slice(1)}
          </Button>
        ))}
      </div>

      {tab === 'records' && (
        <Card>
          <CardHeader><CardTitle className="text-base">Daily Attendance Records</CardTitle></CardHeader>
          <CardContent>
            {records.length === 0 ? (
              <p className="text-sm text-muted-foreground" data-testid="hrm03-empty-records">No daily attendance records found in scope.</p>
            ) : (
              <div className="overflow-x-auto">
                <table className="w-full text-sm">
                  <thead><tr className="border-b text-left"><th className="py-2">Employee</th><th>Date</th><th>Status</th><th>Lifecycle</th><th>Worked (m)</th><th>Late (m)</th></tr></thead>
                  <tbody>
                    {records.map((r) => (
                      <tr key={r.id} className="border-b">
                        <td className="py-2">{r.employeeNo || r.employeeId}</td>
                        <td>{r.attendanceDate}</td>
                        <td><Badge variant="outline">{r.status}</Badge></td>
                        <td>{r.lifecycleState}</td>
                        <td>{r.workedMinutes ?? 0}</td>
                        <td>{r.lateMinutes ?? 0}</td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            )}
          </CardContent>
        </Card>
      )}

      {tab === 'regularizations' && (
        <Card>
          <CardHeader><CardTitle className="text-base">Attendance Regularizations</CardTitle></CardHeader>
          <CardContent className="space-y-3">
            {isApprover && !isReadOnly && (
              <Input placeholder="Approval / rejection remarks..." value={remarks} onChange={(e) => setRemarks(e.target.value)} />
            )}
            {regularizations.length === 0 ? (
              <p className="text-sm text-muted-foreground" data-testid="hrm03-empty-regularizations">No regularization requests found.</p>
            ) : (
              <div className="overflow-x-auto">
                <table className="w-full text-sm">
                  <thead><tr className="border-b text-left"><th className="py-2">Employee</th><th>Date</th><th>Category</th><th>Status</th><th>Actions</th></tr></thead>
                  <tbody>
                    {regularizations.map((reg) => (
                      <tr key={reg.id} className="border-b">
                        <td className="py-2">{reg.employeeNo || reg.employeeId}</td>
                        <td>{reg.attendanceDate}</td>
                        <td>{reg.requestType}</td>
                        <td><Badge variant="outline">{reg.status}</Badge></td>
                        <td className="flex gap-1 py-1">
                          {isApprover && !isReadOnly && reg.status === 'PENDING_APPROVAL' && (
                            <>
                              <Button size="sm" onClick={() => handleDecide(reg.id, 'approve')}>Approve</Button>
                              <Button size="sm" variant="outline" onClick={() => handleDecide(reg.id, 'return')}>Return</Button>
                              <Button size="sm" variant="danger" onClick={() => handleDecide(reg.id, 'reject')}>Reject</Button>
                            </>
                          )}
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            )}
          </CardContent>
        </Card>
      )}

      {tab === 'shifts' && (
        <Card>
          <CardHeader><CardTitle className="text-base">Shift Definitions</CardTitle></CardHeader>
          <CardContent>
            {shifts.length === 0 ? (
              <p className="text-sm text-muted-foreground">No shift definitions configured.</p>
            ) : (
              <ul className="space-y-2 text-sm">
                {shifts.map((s) => (
                  <li key={s.id} className="flex justify-between rounded border p-2">
                    <span>{s.code} — {s.name} ({s.shiftType})</span>
                    <span>{s.startTime} – {s.endTime} {s.isNightShift ? '(Night)' : ''}</span>
                  </li>
                ))}
              </ul>
            )}
          </CardContent>
        </Card>
      )}

      {tab === 'policies' && (
        <Card>
          <CardHeader><CardTitle className="text-base">Attendance Policies</CardTitle></CardHeader>
          <CardContent>
            {policies.length === 0 ? (
              <p className="text-sm text-muted-foreground">No attendance policies configured.</p>
            ) : (
              <ul className="space-y-2 text-sm">
                {policies.map((p) => (
                  <li key={p.id} className="flex justify-between rounded border p-2">
                    <span>{p.name} ({p.scopeType})</span>
                    <span>v{p.versionNumber ?? 1} · Grace {p.graceMinutes ?? 0}m · Backdate {p.backdateWindowDays ?? 7}d</span>
                  </li>
                ))}
              </ul>
            )}
          </CardContent>
        </Card>
      )}
    </div>
  );
}
