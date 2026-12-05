import { redirect } from 'next/navigation';
import { createClient } from '@/lib/supabase/server';
import { resolveUserRole } from '@/lib/auth/resolve-role';
import { fetchFromGateway, GatewayAuthError } from '@/lib/api/gateway-client';
import { DeskPageHeader } from '@/components/ui/desk-page-header';
import { CollegeDeskShell, getCadmDeskMeta } from '../college-desk-chrome';
import { CurriculaManager, type CurriculumRow } from './curricula-manager';

export const dynamic = 'force-dynamic';

export default async function CollegeCurriculaPage() {
  const supabase = await createClient();
  const resolution = await resolveUserRole(supabase);

  if (!resolution.success || resolution.session.role !== 'college_admin') {
    redirect('/access-denied?reason=forbidden');
  }

  if (!resolution.session.tenantId || !resolution.session.userId) {
    redirect('/access-denied?reason=forbidden');
  }

  let curricula: CurriculumRow[] = [];
  let serviceUnavailable = false;
  let serviceErrorMessage = '';

  try {
    const headers = resolution.session.collegeId
      ? { 'X-College-Id': resolution.session.collegeId }
      : undefined;
    const res = await fetchFromGateway('/api/v1/academics/curricula', { method: 'GET', headers });
    if (res.ok) {
      const data = await res.json();
      const raw = Array.isArray(data.data?.curricula)
        ? data.data.curricula
        : Array.isArray(data.curricula)
          ? data.curricula
          : Array.isArray(data.data)
            ? data.data
            : Array.isArray(data)
              ? data
              : [];
      curricula = raw.map((c: Record<string, unknown>) => ({
        id: String(c.id || c.curriculumId || ''),
        code: String(c.code || c.academicPattern || ''),
        name: String(c.name || ''),
        programId: String(c.programId || c.courseId || '—'),
        status: String(c.status || 'DRAFT'),
        version: (c.currentVersion as number) ?? (c.version as number),
        updatedAt: c.updatedAt ? String(c.updatedAt) : undefined,
      }));
    } else {
      serviceUnavailable = true;
      serviceErrorMessage = `Curriculum Management returned HTTP ${res.status}`;
    }
  } catch (err) {
    serviceUnavailable = true;
    serviceErrorMessage =
      err instanceof GatewayAuthError
        ? `Curriculum Management unauthorized: ${err.message}`
        : 'ACD-02 Curriculum Management service offline';
  }

  const defaultProgramId = 'a0000000-0000-0000-0000-000000000040';
  const desk = getCadmDeskMeta('curricula');

  return (
    <CollegeDeskShell data-testid="college-curricula-page">
      <DeskPageHeader
        title={desk.title}
        description={desk.description}
        data-testid="college-curricula-heading"
      />
      <CurriculaManager
        initialCurricula={curricula}
        defaultProgramId={defaultProgramId}
        serviceUnavailable={serviceUnavailable}
        serviceErrorMessage={serviceErrorMessage}
      />
    </CollegeDeskShell>
  );
}
