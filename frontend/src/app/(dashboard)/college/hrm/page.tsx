import { redirect } from 'next/navigation';
import { createClient } from '@/lib/supabase/server';
import { resolveUserRole } from '@/lib/auth/resolve-role';
import { fetchFromGateway } from '@/lib/api/gateway-client';
import { CollegeDeskShell } from '../college-desk-chrome';
import { DeskPageHeader } from '@/components/ui/desk-page-header';
import { HrmDeskClient, HrmEmployeeItem } from './hrm-desk-client';

export const dynamic = 'force-dynamic';

export default async function CollegeHrmPage() {
  const supabase = await createClient();
  const resolution = await resolveUserRole(supabase);
  if (!resolution.success) {
    redirect('/access-denied?reason=forbidden');
  }

  const role = resolution.session.role as string;
  const iamCode = (resolution.session.iamRoleCode || '').toUpperCase();
  const allowlistRaw = (process.env.CAMPX_HRM01_ALLOWLIST || '').trim();
  const allowedCodes = new Set(allowlistRaw.split(',').map((s) => s.trim().toUpperCase()).filter(Boolean));
  const callerCode =
    iamCode === 'HR_MANAGER' || iamCode === 'R17' ? 'R17'
    : iamCode === 'HR_OFFICER' || iamCode === 'R18' ? 'R18'
    : role === 'principal' ? 'R05'
    : role === 'hod' ? 'R08'
    : role === 'college_admin' ? 'R04'
    : role === 'auditor' ? 'R28' : '';
  if (!callerCode || (!allowedCodes.has(callerCode) && !allowedCodes.has(iamCode))) {
    redirect('/access-denied?reason=forbidden');
  }
  const canWrite =
    role === 'hr_manager' ||
    role === 'hr_officer' ||
    iamCode === 'HR_MANAGER' ||
    iamCode === 'R17' ||
    iamCode === 'HR_OFFICER' ||
    iamCode === 'R18';
  const endpoint = canWrite ? '/api/v1/hrm/01/employees?limit=50' : '/api/v1/hrm/01/directory?limit=50';

  let initialState: 'loaded' | 'empty' | 'access-denied' | 'service-unavailable' = 'empty';
  let initialItems: HrmEmployeeItem[] = [];
  let errorMessage: string | undefined;

  try {
    const gwRes = await fetchFromGateway(endpoint, { method: 'GET' });
    if (gwRes.status === 401 || gwRes.status === 403) {
      initialState = 'access-denied';
    } else if (!gwRes.ok) {
      initialState = 'service-unavailable';
    } else {
      const res = (await gwRes.json().catch(() => ({}))) as { items?: any[] };
      initialItems = (res?.items || []).map((e: any) => ({
        id: e.id || e.employeeId,
        employeeNo: e.employeeNo,
        displayName: e.displayName,
        status: e.status,
        departmentName: e.departmentName,
        designationName: e.designationName,
        employmentType: e.employmentType,
        officialEmail: e.officialEmail,
      }));
      initialState = initialItems.length > 0 ? 'loaded' : 'empty';
    }
  } catch (err: any) {
    const code = err?.status;
    initialState = code === 403 || code === 401 ? 'access-denied' : 'service-unavailable';
    errorMessage = err?.message;
  }

  return (
    <CollegeDeskShell>
      <DeskPageHeader
        title="HRM-01 Employee Information"
        description="Authoritative employee master, contacts, qualifications, document references, and effective-dated assignments."
      />
      <HrmDeskClient
        initialState={initialState}
        initialItems={initialItems}
        canWrite={canWrite}
        roleLabel={role.toUpperCase()}
        errorMessage={errorMessage}
      />
    </CollegeDeskShell>
  );
}
