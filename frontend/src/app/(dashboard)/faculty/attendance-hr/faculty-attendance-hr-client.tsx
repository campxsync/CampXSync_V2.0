'use client';

import { useState } from 'react';
import { Card, CardContent, CardHeader, CardTitle } from '@/components/ui/card';
import { Button } from '@/components/ui/button';
import { Badge } from '@/components/ui/badge';
import { Input } from '@/components/ui/input';

export interface MyAttendanceRecord {
  id: string;
  attendanceDate: string;
  status: string;
  lifecycleState: string;
  workedMinutes?: number;
  lateMinutes?: number;
}

export interface MyRegularization {
  id: string;
  attendanceDate: string;
  requestType: string;
  status: string;
}

interface Props {
  callerCode: string;
  initialState: 'loaded' | 'empty' | 'access-denied' | 'service-unavailable';
  initialRecords: MyAttendanceRecord[];
  initialRegularizations: MyRegularization[];
  errorMessage?: string;
}

export function FacultyAttendanceHrClient({
  callerCode,
  initialState,
  initialRecords,
  initialRegularizations,
  errorMessage,
}: Props) {
  const [records, setRecords] = useState(initialRecords);
  const [regularizations, setRegularizations] = useState(initialRegularizations);
  const [banner, setBanner] = useState<{ kind: 'ok' | 'error'; msg: string } | null>(
    errorMessage ? { kind: 'error', msg: errorMessage } : null
  );
  const [regDate, setRegDate] = useState(() => new Date().toISOString().slice(0, 10));
  const [regReason, setRegReason] = useState('');

  if (initialState === 'access-denied') {
    return (
      <Card data-testid="hrm03-faculty-access-denied">
        <CardHeader><CardTitle>Access Denied</CardTitle></CardHeader>
        <CardContent><p className="text-sm text-red-600">{errorMessage}</p></CardContent>
      </Card>
    );
  }

  if (initialState === 'service-unavailable') {
    return (
      <Card data-testid="hrm03-faculty-unavailable">
        <CardHeader><CardTitle>Service Unavailable</CardTitle></CardHeader>
        <CardContent><p className="text-sm text-amber-700">{errorMessage}</p></CardContent>
      </Card>
    );
  }

  async function refresh() {
    const [r1, r2] = await Promise.all([
      fetch('/api/faculty/attendance-hr?endpoint=records'),
      fetch('/api/faculty/attendance-hr?endpoint=regularizations'),
    ]);
    if (r1.ok) {
      const j = await r1.json().catch(() => ({}));
      setRecords(Array.isArray(j?.items) ? j.items : []);
    }
    if (r2.ok) {
      const j = await r2.json().catch(() => ({}));
      setRegularizations(Array.isArray(j?.items) ? j.items : []);
    }
  }

  async function punch(kind: 'check-in' | 'check-out') {
    setBanner(null);
    const res = await fetch('/api/faculty/attendance-hr', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({
        targetPath: `/api/v1/hrm/03/punches/${kind}`,
        payload: { source: 'WEB' },
        idempotencyKey: `ui-${kind}-${Date.now()}`,
      }),
    });
    const data = await res.json().catch(() => ({}));
    if (!res.ok) {
      setBanner({ kind: 'error', msg: data?.detail || `Punch failed (${res.status})` });
      return;
    }
    setBanner({ kind: 'ok', msg: `${kind === 'check-in' ? 'Checked in' : 'Checked out'}: ${data.status} (${data.lifecycleState})` });
    await refresh();
  }

  async function submitRegularization() {
    setBanner(null);
    const res = await fetch('/api/faculty/attendance-hr', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({
        targetPath: '/api/v1/hrm/03/regularizations',
        payload: {
          attendanceDate: regDate,
          requestType: 'MISSED_CHECK_IN',
          reason: regReason || 'Missed check-in punch',
        },
      }),
    });
    const data = await res.json().catch(() => ({}));
    if (!res.ok) {
      setBanner({ kind: 'error', msg: data?.detail || `Regularization failed (${res.status})` });
      return;
    }
    setBanner({ kind: 'ok', msg: `Draft regularization created (${data.id})` });
    setRegReason('');
    await refresh();
  }

  return (
    <div className="space-y-4" data-testid="hrm03-faculty-desk">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <Badge variant="outline" data-testid="hrm03-faculty-role-badge">Self-Service ({callerCode})</Badge>
        <div className="flex gap-2">
          <Button onClick={() => punch('check-in')} data-testid="hrm03-checkin-btn">Check In</Button>
          <Button variant="outline" onClick={() => punch('check-out')} data-testid="hrm03-checkout-btn">Check Out</Button>
        </div>
      </div>

      {banner && (
        <div className={`rounded-md border p-3 text-sm ${banner.kind === 'ok' ? 'border-emerald-300 bg-emerald-50 text-emerald-900' : 'border-red-300 bg-red-50 text-red-900'}`}>
          {banner.msg}
        </div>
      )}

      <Card>
        <CardHeader><CardTitle className="text-base">Request Regularization</CardTitle></CardHeader>
        <CardContent className="flex flex-wrap gap-2">
          <Input type="date" value={regDate} onChange={(e) => setRegDate(e.target.value)} className="w-40" />
          <Input placeholder="Reason (e.g., Missed check-in)" value={regReason} onChange={(e) => setRegReason(e.target.value)} className="min-w-[220px] flex-1" />
          <Button variant="outline" onClick={submitRegularization} data-testid="hrm03-submit-reg-btn">Save Draft</Button>
        </CardContent>
      </Card>

      <Card>
        <CardHeader><CardTitle className="text-base">My Daily Attendance</CardTitle></CardHeader>
        <CardContent>
          {records.length === 0 ? (
            <p className="text-sm text-muted-foreground" data-testid="hrm03-faculty-empty">No attendance records yet.</p>
          ) : (
            <table className="w-full text-sm">
              <thead><tr className="border-b text-left"><th className="py-2">Date</th><th>Status</th><th>Lifecycle</th><th>Worked (m)</th></tr></thead>
              <tbody>
                {records.map((r) => (
                  <tr key={r.id} className="border-b">
                    <td className="py-2">{r.attendanceDate}</td>
                    <td><Badge variant="outline">{r.status}</Badge></td>
                    <td>{r.lifecycleState}</td>
                    <td>{r.workedMinutes ?? 0}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          )}
        </CardContent>
      </Card>

      <Card>
        <CardHeader><CardTitle className="text-base">My Regularizations</CardTitle></CardHeader>
        <CardContent>
          {regularizations.length === 0 ? (
            <p className="text-sm text-muted-foreground">No regularization requests.</p>
          ) : (
            <ul className="space-y-2 text-sm">
              {regularizations.map((reg) => (
                <li key={reg.id} className="flex justify-between rounded border p-2">
                  <span>{reg.attendanceDate} · {reg.requestType}</span>
                  <Badge variant="outline">{reg.status}</Badge>
                </li>
              ))}
            </ul>
          )}
        </CardContent>
      </Card>
    </div>
  );
}
