import { redirect } from 'next/navigation';
import { createClient } from '@/lib/supabase/server';
import { resolveUserRole } from '@/lib/auth/resolve-role';
import { canAccessAcdAcademicDesk, canWriteBatchAssignments } from '@/lib/auth/role-policy';
import { fetchFromGateway } from '@/lib/api/gateway-client';
import { StudentRoster } from './student-roster';
import { DeskPageHeader } from '@/components/ui/desk-page-header';
import { CollegeDeskShell, getCadmDeskMeta } from '../college-desk-chrome';

export const dynamic = 'force-dynamic';

function toGatewayRole(role: string, iamRoleCode?: string | null): string {
  if (iamRoleCode) return iamRoleCode;
  if (role === 'principal') return 'PRINCIPAL';
  if (role === 'dean') return 'DEAN';
  if (role === 'hod') return 'HOD';
  if (role === 'coordinator') return 'PROGRAM_COORDINATOR';
  if (role === 'college_admin') return 'COLLEGE_ADMIN';
  return role.toUpperCase();
}

export default async function CollegeStudentsPage() {
  const supabase = await createClient();
  const resolution = await resolveUserRole(supabase);

  if (!resolution.success || !canAccessAcdAcademicDesk(resolution.session.role)) {
    redirect('/access-denied?reason=forbidden');
  }

  const tenantId = resolution.session.tenantId;
  if (!tenantId) {
    redirect('/access-denied?reason=forbidden');
  }
  let studentsList: any[] = [];
  let programs: any[] = [];
  let batches: any[] = [];

  try {
    const headers: Record<string, string> = {
      'X-User-Role': toGatewayRole(resolution.session.role, resolution.session.iamRoleCode),
    };
    if (resolution.session.collegeId) {
      headers['X-College-Id'] = resolution.session.collegeId;
    }

    const [stuRes, progRes, batchRes] = await Promise.all([
      fetchFromGateway('/api/v1/students', { method: 'GET', headers }),
      fetchFromGateway('/api/v1/college-admin/programs', { method: 'GET', headers }),
      fetchFromGateway('/api/v1/academics/batches?pageSize=100', { method: 'GET', headers }),
    ]);

    if (stuRes.ok) {
      const data = await stuRes.json();
      const items = Array.isArray(data.items) ? data.items : Array.isArray(data.data) ? data.data : [];
      studentsList = items.map((s: any) => ({
        id: s.id,
        enrollment_no: s.enrollmentNo || s.enrollment_no,
        status: s.status,
        program_id: s.programId || s.program_id,
        program_name: s.programName || s.program_name,
        batch_id: s.batchId || s.batch_id,
        batch_name: s.batchName || s.batch_name,
        batch_code: s.batchCode || s.batch_code,
        roll_no: s.rollNo || s.roll_no,
        display_name: s.displayName || s.display_name || 'Unnamed Student',
        primary_email: s.primaryEmail || s.primary_email || 'No Email',
        created_at: s.createdAt || s.created_at,
      }));
    }

    if (progRes.ok) {
      const pData = await progRes.json();
      programs = Array.isArray(pData.programs) ? pData.programs : Array.isArray(pData.data) ? pData.data : [];
    }

    if (batchRes.ok) {
      const bData = await batchRes.json();
      const raw = Array.isArray(bData.data) ? bData.data : [];
      batches = raw.map((b: any) => ({
        id: b.id || b.batchId,
        code: b.batchCode || b.code || '',
        name: b.name || '',
      }));
    }
  } catch (err) {
    console.error('Error fetching student roster via API gateway:', err);
  }

  const desk = getCadmDeskMeta('students');

  return (
    <CollegeDeskShell data-testid="college-students-page">
      <DeskPageHeader
        title={desk.title}
        description="Enrolled undergraduate, graduate, and research scholars across all degree tracks."
        data-testid="college-students-heading"
      />
      <StudentRoster
        initialStudents={studentsList}
        programs={programs}
        batches={batches}
        canAssignBatch={canWriteBatchAssignments(resolution.session.role)}
      />
    </CollegeDeskShell>
  );
}
