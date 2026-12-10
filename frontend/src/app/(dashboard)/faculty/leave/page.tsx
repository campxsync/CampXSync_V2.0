import { redirect } from 'next/navigation';
import { createClient } from '@/lib/supabase/server';
import { resolveUserRole } from '@/lib/auth/resolve-role';
import { fetchFromGateway } from '@/lib/api/gateway-client';
import { FacultyLeaveClient, FacultyApplicationItem, FacultyBalanceItem } from './faculty-leave-client';

export const dynamic = 'force-dynamic';

export default async function FacultyLeavePage() {
  const supabase = await createClient();
  const resolution = await resolveUserRole(supabase);
  if (!resolution.success) {
    redirect('/access-denied?reason=forbidden');
  }

  const allowlistRaw = (process.env.CAMPX_HRM02_ALLOWLIST || '').trim();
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
  let initialBalances: FacultyBalanceItem[] = [];
  let initialApplications: FacultyApplicationItem[] = [];
  let errorMessage: string | undefined;

  try {
    const [balRes, appRes] = await Promise.all([
      fetchFromGateway('/api/v1/hrm/02/balances', { method: 'GET' }),
      fetchFromGateway('/api/v1/hrm/02/applications?limit=20', { method: 'GET' }),
    ]);
    if (balRes.status === 401 || balRes.status === 403) {
      initialState = 'access-denied';
    } else if (!balRes.ok || !appRes.ok) {
      initialState = 'service-unavailable';
    } else {
      const balJson = (await balRes.json().catch(() => ({}))) as { items?: FacultyBalanceItem[] };
      const appJson = (await appRes.json().catch(() => ({}))) as { items?: FacultyApplicationItem[] };
      initialBalances = balJson.items || [];
      initialApplications = appJson.items || [];
      initialState = initialBalances.length > 0 || initialApplications.length > 0 ? 'loaded' : 'empty';
    }
  } catch (err: any) {
    initialState = err?.status === 401 || err?.status === 403 ? 'access-denied' : 'service-unavailable';
    errorMessage = err?.message;
  }

  return (
    <div className="mx-auto max-w-6xl space-y-6 p-6">
      <div>
        <h1 className="text-2xl font-bold text-slate-900">My Leave (HRM-02)</h1>
        <p className="text-sm text-slate-500">Self-service leave balances, applications, and year-end statement.</p>
      </div>
      <FacultyLeaveClient
        initialState={initialState}
        initialBalances={initialBalances}
        initialApplications={initialApplications}
        errorMessage={errorMessage}
      />
    </div>
  );
}
