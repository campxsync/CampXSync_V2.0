import { redirect } from 'next/navigation';
import { createClient } from '@/lib/supabase/server';
import { resolveUserRole } from '@/lib/auth/resolve-role';
import { fetchFromGateway, GatewayAuthError } from '@/lib/api/gateway-client';
import { DeskPageHeader } from '@/components/ui/desk-page-header';
import { CollegeDeskShell, getCadmDeskMeta } from '../college-desk-chrome';
import { CoursesManager, type CourseRow } from './courses-manager';

export const dynamic = 'force-dynamic';

export default async function CollegeCoursesPage() {
  const supabase = await createClient();
  const resolution = await resolveUserRole(supabase);

  if (!resolution.success || resolution.session.role !== 'college_admin') {
    redirect('/access-denied?reason=forbidden');
  }

  if (!resolution.session.tenantId || !resolution.session.userId) {
    redirect('/access-denied?reason=forbidden');
  }

  let courses: CourseRow[] = [];
  let serviceUnavailable = false;
  let serviceErrorMessage = '';

  try {
    const headers = resolution.session.collegeId
      ? { 'X-College-Id': resolution.session.collegeId }
      : undefined;
    const res = await fetchFromGateway('/api/v1/academics/courses', { method: 'GET', headers });
    if (res.ok) {
      const data = await res.json();
      const raw = Array.isArray(data.data) ? data.data : Array.isArray(data) ? data : [];
      courses = raw.map((c: Record<string, unknown>) => ({
        id: String(c.id || ''),
        code: String(c.courseCode || c.code || ''),
        name: String(c.courseName || c.name || ''),
        department: String(c.departmentId || c.department_name || '—'),
        credits: (c.totalCredits as number) ?? (c.credits as number) ?? '—',
        status: String(c.status || 'DRAFT'),
        updatedAt: c.updatedAt ? String(c.updatedAt) : undefined,
      }));
    } else {
      serviceUnavailable = true;
      serviceErrorMessage = `Course Management returned HTTP ${res.status}`;
    }
  } catch (err) {
    serviceUnavailable = true;
    serviceErrorMessage =
      err instanceof GatewayAuthError
        ? `Course Management unauthorized: ${err.message}`
        : 'ACD-01 Course Management service offline';
  }

  const desk = getCadmDeskMeta('courses');

  return (
    <CollegeDeskShell data-testid="college-courses-page">
      <DeskPageHeader
        title={desk.title}
        description={desk.description}
        data-testid="college-courses-heading"
      />
      <CoursesManager
        initialCourses={courses}
        serviceUnavailable={serviceUnavailable}
        serviceErrorMessage={serviceErrorMessage}
      />
    </CollegeDeskShell>
  );
}
