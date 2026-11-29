import { redirect } from 'next/navigation';
import { createClient } from '@/lib/supabase/server';
import { resolveUserRole } from '@/lib/auth/resolve-role';
import { FacultyRoster } from './faculty-roster';
import { DeskPageHeader } from '@/components/ui/desk-page-header';
import { CollegeDemoContextStrip, CollegeDeskShell, getCadmDeskMeta } from '../college-desk-chrome';
import { query } from '@/lib/db';

export const dynamic = 'force-dynamic';

export default async function CollegeFacultyPage() {
  const supabase = await createClient();
  const resolution = await resolveUserRole(supabase);

  // 1. Enforce College Admin role
  if (!resolution.success || resolution.session.role !== 'college_admin') {
    redirect('/access-denied?reason=forbidden');
  }

  const tenantId = resolution.session.tenantId;
  if (!tenantId) {
    redirect('/access-denied?reason=forbidden');
  }
  let facultyList: any[] = [];
  let departments: any[] = [];

  try {
    const deptRes = await query(`
      SELECT id, name, code
      FROM core.departments
      WHERE tenant_id = $1 AND deleted_at IS NULL
      ORDER BY name
    `, [tenantId]);
    departments = deptRes.rows;

    const empRes = await query(`
      SELECT 
        e.id,
        e.employee_no,
        e.employment_type,
        e.status,
        e.department_id,
        e.created_at,
        p.display_name,
        p.primary_email,
        d.name as department_name
      FROM hrm.employees e
      LEFT JOIN core.persons p ON p.id = e.person_id
      LEFT JOIN core.departments d ON d.id = e.department_id
      WHERE e.tenant_id = $1 AND e.deleted_at IS NULL
      ORDER BY e.created_at DESC
    `, [tenantId]);

    facultyList = empRes.rows.map((e: any) => ({
      id: e.id,
      employee_no: e.employee_no,
      employment_type: e.employment_type,
      status: e.status,
      department_id: e.department_id,
      department_name: e.department_name,
      display_name: e.display_name || 'Unnamed Faculty',
      primary_email: e.primary_email || 'No Email',
      created_at: e.created_at,
    }));
  } catch (err) {
    console.error('Error fetching faculty roster:', err);
  }

  const desk = getCadmDeskMeta('faculty');

  return (
    <CollegeDeskShell>
      <CollegeDemoContextStrip screenLabel="Faculty Directory" />
      <DeskPageHeader
        eyebrow={desk.eyebrow}
        title={desk.title}
        description="Appointed teaching professors, lecturers, and departmental instructors."
      />
      <FacultyRoster initialFaculty={facultyList} departments={departments} />
    </CollegeDeskShell>
  );
}
