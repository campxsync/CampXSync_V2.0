import { redirect } from 'next/navigation';
import { createClient } from '@/lib/supabase/server';
import { resolveUserRole } from '@/lib/auth/resolve-role';
import { fetchFromGateway } from '@/lib/api/gateway-client';

export const dynamic = 'force-dynamic';

export default async function FacultySelfProfilePage() {
  const supabase = await createClient();
  const resolution = await resolveUserRole(supabase);
  if (!resolution.success) {
    redirect('/access-denied?reason=forbidden');
  }

  let profile: any = null;
  let state: 'loaded' | 'empty' | 'access-denied' | 'service-unavailable' = 'empty';

  try {
    const listGw = await fetchFromGateway('/api/v1/hrm/01/employees?limit=1', { method: 'GET' });
    if (listGw.status === 401 || listGw.status === 403) {
      state = 'access-denied';
    } else if (!listGw.ok) {
      state = 'service-unavailable';
    } else {
      const list = (await listGw.json().catch(() => ({}))) as { items?: any[] };
      const first = list?.items?.[0];
      if (first?.id) {
        const profGw = await fetchFromGateway(`/api/v1/hrm/01/employees/${first.id}`, { method: 'GET' });
        if (profGw.ok) {
          profile = await profGw.json().catch(() => null);
          state = profile ? 'loaded' : 'empty';
        } else {
          state = profGw.status === 403 || profGw.status === 401 ? 'access-denied' : 'service-unavailable';
        }
      } else {
        state = 'empty';
      }
    }
  } catch (err: any) {
    state = err?.status === 403 || err?.status === 401 ? 'access-denied' : 'service-unavailable';
  }

  return (
    <div className="p-6 max-w-4xl mx-auto space-y-5" data-testid="hrm01-self-profile">
      <div className="bg-white border border-[#CBD5E1] rounded p-5">
        <h1 className="text-xl font-semibold text-[#0F172A]">My Employee Profile (HRM-01 Self-Service)</h1>
        <p className="text-sm text-[#475569]">Read-only institutional and personal profile scoped to your authenticated account.</p>
      </div>

      {state === 'access-denied' && (
        <div className="bg-[#FEF2F2] border border-[#EF4444] text-[#991B1B] rounded p-4 text-sm">
          Access denied to HRM-01 self-service profile.
        </div>
      )}

      {state === 'service-unavailable' && (
        <div className="bg-[#FEF3C7] border border-[#F59E0B] text-[#92400E] rounded p-4 text-sm">
          HRM-01 Employee Information Service is unavailable.
        </div>
      )}

      {state === 'empty' && (
        <div className="bg-white border border-[#CBD5E1] rounded p-6 text-sm text-[#64748B]">
          No employee master record is linked to your account yet.
        </div>
      )}

      {state === 'loaded' && profile && (
        <div className="bg-white border border-[#CBD5E1] rounded p-6 grid grid-cols-1 md:grid-cols-2 gap-4 text-sm">
          <div><span className="text-[#64748B]">Employee No:</span> <strong className="font-mono">{profile.employeeNo}</strong></div>
          <div><span className="text-[#64748B]">Status:</span> <strong>{profile.status}</strong></div>
          <div><span className="text-[#64748B]">Display Name:</span> <strong>{profile.displayName}</strong></div>
          <div><span className="text-[#64748B]">Department:</span> <strong>{profile.departmentName || '—'}</strong></div>
          <div><span className="text-[#64748B]">Official Email (T2):</span> <strong>{profile.officialEmail || '—'}</strong></div>
          <div><span className="text-[#64748B]">Employment Type:</span> <strong>{profile.employmentType}</strong></div>
        </div>
      )}
    </div>
  );
}
