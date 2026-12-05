import { redirect } from 'next/navigation';
import { createClient } from '@/lib/supabase/server';
import { resolveUserRole } from '@/lib/auth/resolve-role';
import { fetchFromGateway, GatewayAuthError } from '@/lib/api/gateway-client';
import { DeskPageHeader } from '@/components/ui/desk-page-header';
import { CollegeDeskShell, getCadmDeskMeta } from '../college-desk-chrome';
import { AssessmentsManager, type AssessmentRow } from './assessments-manager';

export const dynamic = 'force-dynamic';

export default async function CollegeAssessmentsPage() {
  const supabase = await createClient();
  const resolution = await resolveUserRole(supabase);

  if (!resolution.success || resolution.session.role !== 'college_admin') {
    redirect('/access-denied?reason=forbidden');
  }

  if (!resolution.session.tenantId || !resolution.session.userId) {
    redirect('/access-denied?reason=forbidden');
  }

  let assessments: AssessmentRow[] = [];
  let serviceUnavailable = false;
  let serviceErrorMessage = '';

  try {
    const headers = resolution.session.collegeId
      ? { 'X-College-Id': resolution.session.collegeId }
      : undefined;
    const res = await fetchFromGateway('/api/v1/academics/assessments', { method: 'GET', headers });
    if (res.ok) {
      const data = await res.json();
      const raw = Array.isArray(data.data) ? data.data : Array.isArray(data) ? data : [];
      assessments = raw.map((a: Record<string, unknown>) => ({
        id: String(a.id || ''),
        code: String(a.assessmentCode || a.code || ''),
        name: String(a.assessmentName || a.name || ''),
        subjectId: String(a.subjectId || '—'),
        totalMarks: (a.totalMarks as number) ?? '—',
        status: String(a.status || 'DRAFT'),
        updatedAt: a.updatedAt ? String(a.updatedAt) : undefined,
      }));
    } else {
      serviceUnavailable = true;
      serviceErrorMessage = `Assessment Mapping returned HTTP ${res.status}`;
    }
  } catch (err) {
    serviceUnavailable = true;
    serviceErrorMessage =
      err instanceof GatewayAuthError
        ? `Assessment Mapping unauthorized: ${err.message}`
        : 'ACD-09 Assessment Mapping service offline';
  }

  const desk = getCadmDeskMeta('assessments');

  return (
    <CollegeDeskShell data-testid="college-assessments-page">
      <DeskPageHeader
        title={desk.title}
        description={desk.description}
        data-testid="college-assessments-heading"
      />
      <AssessmentsManager
        initialAssessments={assessments}
        serviceUnavailable={serviceUnavailable}
        serviceErrorMessage={serviceErrorMessage}
      />
    </CollegeDeskShell>
  );
}
