import { redirect } from 'next/navigation';
import { createClient } from '@/lib/supabase/server';
import { resolveUserRole } from '@/lib/auth/resolve-role';
import { fetchFromGateway } from '@/lib/api/gateway-client';
import { CollegeDeskShell } from '../college-desk-chrome';
import { DeskPageHeader } from '@/components/ui/desk-page-header';
import { LeaveDeskClient, LeaveApplicationItem, LeavePolicyItem, LeaveTypeItem } from './leave-desk-client';

export const dynamic = 'force-dynamic';

export default async function CollegeLeavePage() {
  const supabase = await createClient();
  const resolution = await resolveUserRole(supabase);
  if (!resolution.success) {
    redirect('/access-denied?reason=forbidden');
  }

  const role = resolution.session.role as string;
  const iamCode = (resolution.session.iamRoleCode || '').toUpperCase();
  const allowlistRaw = (process.env.CAMPX_HRM02_ALLOWLIST || '').trim();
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

  const isHrManager = callerCode === 'R17';
  const isHrOperator = callerCode === 'R17' || callerCode === 'R18';
  const isApprover = callerCode === 'R05' || callerCode === 'R08';
  const isReadOnly = callerCode === 'R04' || callerCode === 'R28';

  let initialState: 'loaded' | 'empty' | 'access-denied' | 'service-unavailable' = 'empty';
  let initialApplications: LeaveApplicationItem[] = [];
  let initialLeaveTypes: LeaveTypeItem[] = [];
  let initialPolicies: LeavePolicyItem[] = [];
  let errorMessage: string | undefined;

  try {
    const [appRes, ltRes, polRes] = await Promise.all([
      fetchFromGateway('/api/v1/hrm/02/applications?limit=50', { method: 'GET' }),
      fetchFromGateway('/api/v1/hrm/02/leave-types', { method: 'GET' }),
      fetchFromGateway('/api/v1/hrm/02/policies', { method: 'GET' }),
    ]);

    if (appRes.status === 401 || appRes.status === 403) {
      initialState = 'access-denied';
    } else if (!appRes.ok) {
      initialState = 'service-unavailable';
    } else {
      const appJson = (await appRes.json().catch(() => ({}))) as { items?: LeaveApplicationItem[] };
      const ltJson = (await ltRes.json().catch(() => ({}))) as { items?: LeaveTypeItem[] };
      const polJson = (await polRes.json().catch(() => ({}))) as { items?: LeavePolicyItem[] };
      initialApplications = appJson.items || [];
      initialLeaveTypes = ltJson.items || [];
      initialPolicies = polJson.items || [];
      initialState = initialApplications.length > 0 || initialPolicies.length > 0 ? 'loaded' : 'empty';
    }
  } catch (err: any) {
    initialState = err?.status === 401 || err?.status === 403 ? 'access-denied' : 'service-unavailable';
    errorMessage = err?.message;
  }

  return (
    <CollegeDeskShell>
      <DeskPageHeader
        title="HRM-02 Leave Management"
        description="Authoritative leave policies, entitlement allocations, immutable balance ledger, approvals, and team away-calendar."
      />
      <LeaveDeskClient
        initialState={initialState}
        initialApplications={initialApplications}
        initialLeaveTypes={initialLeaveTypes}
        initialPolicies={initialPolicies}
        callerRoleCode={callerCode}
        isHrOperator={isHrOperator}
        isHrManager={isHrManager}
        isApprover={isApprover}
        isReadOnly={isReadOnly}
        errorMessage={errorMessage}
      />
    </CollegeDeskShell>
  );
}
