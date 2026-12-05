import { redirect } from 'next/navigation';
import { createClient } from '@/lib/supabase/server';
import { resolveUserRole } from '@/lib/auth/resolve-role';
import { canAccessAcdAcademicDesk, canWriteTimetableSlots } from '@/lib/auth/role-policy';
import { fetchFromGateway, GatewayAuthError } from '@/lib/api/gateway-client';
import { TimetableGrid } from './timetable-grid';
import { DeskPageHeader } from '@/components/ui/desk-page-header';
import { CollegeDeskShell, getCadmDeskMeta } from '../college-desk-chrome';

export const dynamic = 'force-dynamic';

export default async function CollegeTimetablePage() {
  const supabase = await createClient();
  const resolution = await resolveUserRole(supabase);

  if (!resolution.success || !canAccessAcdAcademicDesk(resolution.session.role)) {
    redirect('/access-denied?reason=forbidden');
  }

  if (!resolution.session.tenantId || !resolution.session.userId) {
    redirect('/access-denied?reason=forbidden');
  }

  let entries: any[] = [];
  let subjects: any[] = [];
  let faculty: any[] = [];
  let sections: any[] = [];
  let activeVersionId: string | undefined;
  let timetableId: string | undefined;
  let serviceUnavailable = false;
  let serviceErrorMessage = '';

  try {
    const headers = resolution.session.collegeId
      ? { 'X-College-Id': resolution.session.collegeId }
      : undefined;
    const res = await fetchFromGateway('/api/v1/academics/timetables/desk', {
      method: 'GET',
      headers,
    });
    if (res.ok) {
      const payload = await res.json();
      const desk = payload?.data || payload || {};
      timetableId = desk.timetableId || undefined;
      activeVersionId = desk.timetableVersionId || undefined;
      entries = Array.isArray(desk.entries) ? desk.entries : [];
      subjects = Array.isArray(desk.subjects) ? desk.subjects : [];
      faculty = Array.isArray(desk.faculty) ? desk.faculty : [];
      sections = Array.isArray(desk.sections) ? desk.sections : [];
    } else {
      serviceUnavailable = true;
      serviceErrorMessage = `Timetable desk returned HTTP ${res.status}`;
    }
  } catch (err) {
    serviceUnavailable = true;
    serviceErrorMessage =
      err instanceof GatewayAuthError
        ? `Timetable unauthorized: ${err.message}`
        : 'ACD-05 Timetable Management service offline';
  }

  const desk = getCadmDeskMeta('timetable');

  return (
    <CollegeDeskShell data-testid="college-timetable-page">
      <DeskPageHeader
        title={desk.title}
        description="Weekly course schedules, section allocations, and instructional faculty slot governance."
        data-testid="college-timetable-heading"
      />
      {serviceUnavailable && (
        <div
          className="mb-4 rounded-md border border-amber-300 bg-amber-50 p-3 text-xs text-amber-900"
          data-testid="college-timetable-unavailable"
        >
          {serviceErrorMessage}
        </div>
      )}
      <TimetableGrid
        timetableId={timetableId}
        timetableVersionId={activeVersionId}
        entries={entries}
        subjects={subjects}
        faculty={faculty}
        sections={sections}
        canWriteSlots={canWriteTimetableSlots(resolution.session.role)}
      />
    </CollegeDeskShell>
  );
}
