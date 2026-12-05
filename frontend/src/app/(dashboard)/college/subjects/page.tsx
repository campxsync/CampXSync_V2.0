import { redirect } from 'next/navigation';
import { createClient } from '@/lib/supabase/server';
import { resolveUserRole } from '@/lib/auth/resolve-role';
import { fetchFromGateway, GatewayAuthError } from '@/lib/api/gateway-client';
import { DeskPageHeader } from '@/components/ui/desk-page-header';
import { CollegeDeskShell, getCadmDeskMeta } from '../college-desk-chrome';
import { SubjectsManager, type SubjectRow } from './subjects-manager';

export const dynamic = 'force-dynamic';

export default async function CollegeSubjectsPage() {
  const supabase = await createClient();
  const resolution = await resolveUserRole(supabase);

  if (!resolution.success || resolution.session.role !== 'college_admin') {
    redirect('/access-denied?reason=forbidden');
  }

  if (!resolution.session.tenantId || !resolution.session.userId) {
    redirect('/access-denied?reason=forbidden');
  }

  let subjects: SubjectRow[] = [];
  let serviceUnavailable = false;
  let serviceErrorMessage = '';

  try {
    const headers = resolution.session.collegeId
      ? { 'X-College-Id': resolution.session.collegeId }
      : undefined;
    const res = await fetchFromGateway('/api/v1/academics/subjects?limit=100', { method: 'GET', headers });
    if (res.ok) {
      const data = await res.json();
      const raw = Array.isArray(data.data) ? data.data : Array.isArray(data) ? data : [];
      subjects = raw.map((s: Record<string, unknown>) => ({
        id: String(s.id || s.subjectId || ''),
        code: String(s.subjectCode || s.code || ''),
        name: String(s.name || ''),
        subjectType: String(s.subjectType || s.type || 'THEORY'),
        credits: (s.credits as number) ?? '—',
        department: String(s.departmentId || s.department_name || '—'),
        status: String(s.status || 'ACTIVE'),
      }));
    } else {
      serviceUnavailable = true;
      serviceErrorMessage = `Subject Management returned HTTP ${res.status}`;
    }
  } catch (err) {
    serviceUnavailable = true;
    serviceErrorMessage =
      err instanceof GatewayAuthError
        ? `Subject Management unauthorized: ${err.message}`
        : 'ACD-03 Subject Management service offline';
  }

  const desk = getCadmDeskMeta('subjects');

  return (
    <CollegeDeskShell data-testid="college-subjects-page">
      <DeskPageHeader
        title={desk.title}
        description={desk.description}
        data-testid="college-subjects-heading"
      />
      <SubjectsManager
        initialSubjects={subjects}
        serviceUnavailable={serviceUnavailable}
        serviceErrorMessage={serviceErrorMessage}
      />
    </CollegeDeskShell>
  );
}
