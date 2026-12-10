import { redirect } from 'next/navigation';
import { createClient } from '@/lib/supabase/server';
import { resolveUserRole } from '@/lib/auth/resolve-role';
import { fetchFromGateway } from '@/lib/api/gateway-client';
import {
  FacultyAttendanceHrClient,
  MyAttendanceRecord,
  MyRegularization,
} from './faculty-attendance-hr-client';

export const dynamic = 'force-dynamic';

export default async function FacultyAttendanceHrPage() {
  const supabase = await createClient();
  const resolution = await resolveUserRole(supabase);
  if (!resolution.success) {
    redirect('/access-denied?reason=forbidden');
  }

  const allowlistRaw = (process.env.CAMPX_HRM03_ALLOWLIST || '').trim();
  const allowedCodes = new Set(allowlistRaw.split(',').map((s) => s.trim().toUpperCase()).filter(Boolean));
  const iamCode = (resolution.session.iamRoleCode || '').toUpperCase();
  const role = (resolution.session.role || '').toUpperCase();
  const callerCode =
    role === 'FACULTY' || iamCode === 'FACULTY' || iamCode === 'R10' ? 'R10'
    : iamCode === 'HR_MANAGER' || iamCode === 'R17' ? 'R17'
    : iamCode === 'HR_OFFICER' || iamCode === 'R18' ? 'R18'
    : role === 'PRINCIPAL' || iamCode === 'PRINCIPAL' || iamCode === 'R05' ? 'R05'
    : role === 'HOD' || iamCode === 'HOD' || iamCode === 'R08' ? 'R08'
    : role === 'DEAN' || iamCode === 'DEAN' || iamCode === 'R07' ? 'R07'
    : role === 'COORDINATOR' || iamCode === 'COORDINATOR' || iamCode === 'R09' ? 'R09'
    : iamCode === 'REGISTRAR' || iamCode === 'R31' ? 'R31'
    : role === 'COLLEGE_ADMIN' || iamCode === 'COLLEGE_ADMIN' || iamCode === 'R04' ? 'R04'
    : role === 'AUDITOR' || iamCode === 'AUDITOR' || iamCode === 'R28' ? 'R28'
    : iamCode || role;
  if (!callerCode || (!allowedCodes.has(callerCode) && !allowedCodes.has(iamCode))) {
    redirect('/access-denied?reason=forbidden');
  }

  let initialState: 'loaded' | 'empty' | 'access-denied' | 'service-unavailable' = 'empty';
  let initialRecords: MyAttendanceRecord[] = [];
  let initialRegularizations: MyRegularization[] = [];
  let errorMessage: string | undefined;

  try {
    const [recRes, regRes] = await Promise.all([
      fetchFromGateway('/api/v1/hrm/03/records', { method: 'GET' }),
      fetchFromGateway('/api/v1/hrm/03/regularizations', { method: 'GET' }),
    ]);
    if (recRes.status === 403) {
      initialState = 'access-denied';
      errorMessage = 'You do not have permission to access self-service attendance.';
    } else if (!recRes.ok && recRes.status >= 500) {
      initialState = 'service-unavailable';
      errorMessage = 'HRM-03 Attendance Management Service is currently unavailable.';
    } else {
      const recJson = await recRes.json().catch(() => ({}));
      const regJson = await regRes.json().catch(() => ({}));
      initialRecords = Array.isArray(recJson?.items) ? recJson.items : [];
      initialRegularizations = Array.isArray(regJson?.items) ? regJson.items : [];
      initialState = (initialRecords.length > 0 || initialRegularizations.length > 0) ? 'loaded' : 'empty';
    }
  } catch {
    initialState = 'service-unavailable';
    errorMessage = 'Unable to reach HRM-03 Attendance Management Service.';
  }

  return (
    <div className="mx-auto max-w-5xl space-y-6 p-6">
      <div>
        <h1 className="text-2xl font-bold tracking-tight">My Attendance & Regularization (HRM-03)</h1>
        <p className="text-sm text-muted-foreground">Self-service check-in, check-out, punch history, and regularization requests (own employee record only)</p>
      </div>
      <FacultyAttendanceHrClient
        callerCode={callerCode}
        initialState={initialState}
        initialRecords={initialRecords}
        initialRegularizations={initialRegularizations}
        errorMessage={errorMessage}
      />
    </div>
  );
}
