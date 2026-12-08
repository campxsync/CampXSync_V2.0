import { redirect } from 'next/navigation';
import { createClient } from '@/lib/supabase/server';
import { resolveUserRole } from '@/lib/auth/resolve-role';
import { fetchFromGateway } from '@/lib/api/gateway-client';
import { FacultyRoster } from './faculty-roster';
import { DeskPageHeader } from '@/components/ui/desk-page-header';
import { CollegeDeskShell, getCadmDeskMeta } from '../college-desk-chrome';

export const dynamic = 'force-dynamic';

export default async function CollegeFacultyPage() {
  const supabase = await createClient();
  const resolution = await resolveUserRole(supabase);
  const roleStr = resolution.success ? (resolution.session.role as string) : '';

  if (!resolution.success || !['college_admin', 'hr_manager', 'hr_officer', 'principal', 'hod'].includes(roleStr)) {
    redirect('/access-denied?reason=forbidden');
  }

  let facultyList: any[] = [];
  let departments: any[] = [];

  try {
    const [dirGw, deptGw] = await Promise.all([
      fetchFromGateway('/api/v1/hrm/01/directory?limit=100', { method: 'GET' }).catch(() => null),
      fetchFromGateway('/api/v1/cadm/04/departments', { method: 'GET' }).catch(() => null),
    ]);

    const dirRes = dirGw && dirGw.ok ? ((await dirGw.json().catch(() => ({}))) as { items?: any[] }) : { items: [] };
    const deptRes = deptGw && deptGw.ok ? ((await deptGw.json().catch(() => ({}))) as { items?: any[]; departments?: any[] }) : { items: [], departments: [] };

    facultyList = (dirRes?.items || []).map((e: any) => ({
      id: e.employeeId,
      employee_no: e.employeeNo,
      employment_type: e.employmentType || 'PERMANENT',
      status: e.status,
      department_id: e.departmentId,
      department_name: e.departmentName,
      display_name: e.displayName || 'Unnamed Faculty',
      primary_email: e.officialEmail || 'No Email',
      created_at: e.createdAt || '',
    }));

    const rawDepts = deptRes?.items || deptRes?.departments || [];
    departments = rawDepts.map((d: any) => ({ id: d.id, name: d.name, code: d.code }));
  } catch {
    // Truthful empty/unavailable fallback handled by FacultyRoster
  }

  const desk = getCadmDeskMeta('faculty');

  return (
    <CollegeDeskShell>
      <DeskPageHeader
        title={desk.title}
        description="Appointed teaching professors, lecturers, and departmental instructors (Gateway -> HRM-01)."
      />
      <FacultyRoster initialFaculty={facultyList} departments={departments} />
    </CollegeDeskShell>
  );
}
