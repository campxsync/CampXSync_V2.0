import { redirect } from 'next/navigation';
import { createClient } from '@/lib/supabase/server';
import { resolveUserRole } from '@/lib/auth/resolve-role';
import { fetchFromGateway } from '@/lib/api/gateway-client';
import { CollegeDeskShell } from '../college-desk-chrome';
import { DeskPageHeader } from '@/components/ui/desk-page-header';
import {
  AttendanceHrDeskClient,
  AttendanceRecordItem,
  AttendancePolicyItem,
  RegularizationItem,
  ShiftItem,
} from './attendance-hr-desk-client';

export const dynamic = 'force-dynamic';

export default async function CollegeAttendanceHrPage() {
  const supabase = await createClient();
  const resolution = await resolveUserRole(supabase);
  if (!resolution.success) {
    redirect('/access-denied?reason=forbidden');
  }

  const role = resolution.session.role as string;
  const iamCode = (resolution.session.iamRoleCode || '').toUpperCase();
  const allowlistRaw = (process.env.CAMPX_HRM03_ALLOWLIST || '').trim();
  const allowedCodes = new Set(allowlistRaw.split(',').map((s) => s.trim().toUpperCase()).filter(Boolean));
  const callerCode =
    iamCode === 'HR_MANAGER' || iamCode === 'R17' ? 'R17'
    : iamCode === 'HR_OFFICER' || iamCode === 'R18' ? 'R18'
    : role === 'principal' ? 'R05'
    : role === 'hod' ? 'R08'
    : role === 'college_admin' ? 'R04'
    : '';
  if (!callerCode || (!allowedCodes.has(callerCode) && !allowedCodes.has(iamCode))) {
    redirect('/access-denied?reason=forbidden');
  }

  const isHrManager = callerCode === 'R17';
  const isHrOperator = callerCode === 'R17' || callerCode === 'R18';
  const isApprover = callerCode === 'R05' || callerCode === 'R08';
  const isReadOnly = callerCode === 'R04';

  let initialState: 'loaded' | 'empty' | 'access-denied' | 'service-unavailable' = 'empty';
  let initialRecords: AttendanceRecordItem[] = [];
  let initialRegularizations: RegularizationItem[] = [];
  let initialShifts: ShiftItem[] = [];
  let initialPolicies: AttendancePolicyItem[] = [];
  let errorMessage: string | undefined;

  try {
    const [recRes, regRes, shiftRes, polRes] = await Promise.all([
      fetchFromGateway('/api/v1/hrm/03/records', { method: 'GET' }),
      fetchFromGateway('/api/v1/hrm/03/regularizations', { method: 'GET' }),
      fetchFromGateway('/api/v1/hrm/03/shifts', { method: 'GET' }),
      fetchFromGateway('/api/v1/hrm/03/policies', { method: 'GET' }),
    ]);

    if (recRes.status === 403 || regRes.status === 403) {
      initialState = 'access-denied';
      errorMessage = 'You do not have permission to view attendance records in this scope.';
    } else if (!recRes.ok && recRes.status >= 500) {
      initialState = 'service-unavailable';
      errorMessage = 'HRM-03 Attendance Management Service is currently unavailable.';
    } else {
      const recJson = await recRes.json().catch(() => ({}));
      const regJson = await regRes.json().catch(() => ({}));
      const shiftJson = await shiftRes.json().catch(() => ({}));
      const polJson = await polRes.json().catch(() => ({}));
      initialRecords = Array.isArray(recJson?.items) ? recJson.items : [];
      initialRegularizations = Array.isArray(regJson?.items) ? regJson.items : [];
      initialShifts = Array.isArray(shiftJson?.items) ? shiftJson.items : [];
      initialPolicies = Array.isArray(polJson?.items) ? polJson.items : [];
      initialState = (initialRecords.length > 0 || initialRegularizations.length > 0 || initialShifts.length > 0)
        ? 'loaded'
        : 'empty';
    }
  } catch {
    initialState = 'service-unavailable';
    errorMessage = 'Unable to reach HRM-03 Attendance Management Service through API Gateway.';
  }

  return (
    <CollegeDeskShell>
      <DeskPageHeader
        title="Employee Attendance Management (HRM-03)"
        description="Work schedules, shift definitions, policy versions, regularizations, absence reconciliation, and day finalization"
      />
      <AttendanceHrDeskClient
        callerCode={callerCode}
        isHrManager={isHrManager}
        isHrOperator={isHrOperator}
        isApprover={isApprover}
        isReadOnly={isReadOnly}
        initialState={initialState}
        initialRecords={initialRecords}
        initialRegularizations={initialRegularizations}
        initialShifts={initialShifts}
        initialPolicies={initialPolicies}
        errorMessage={errorMessage}
      />
    </CollegeDeskShell>
  );
}
