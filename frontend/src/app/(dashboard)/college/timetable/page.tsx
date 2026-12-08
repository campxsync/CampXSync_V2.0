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

  if (!resolution.success) {
    redirect('/access-denied?reason=forbidden');
  }

  const desk = getCadmDeskMeta('timetable');

  // US-012: Faculty (R10) sees only a neutral notice and zero timetable data.
  if (resolution.session.role === 'faculty') {
    return (
      <CollegeDeskShell data-testid="college-timetable-page">
        <DeskPageHeader
          title={desk.title}
          description="Timetable management and schedule governance."
          data-testid="college-timetable-heading"
        />
        <div
          className="rounded-md border border-slate-200 bg-slate-50 p-4 text-sm text-slate-700"
          data-testid="faculty-timetable-neutral-notice"
        >
          Faculty timetable view is not available in this release
        </div>
      </CollegeDeskShell>
    );
  }

  if (!canAccessAcdAcademicDesk(resolution.session.role)) {
    redirect('/access-denied?reason=forbidden');
  }

  if (!resolution.session.tenantId || !resolution.session.userId) {
    redirect('/access-denied?reason=forbidden');
  }

  let entries: any[] = [];
  let subjects: any[] = [];
  let faculty: any[] = [];
  let sections: any[] = [];
  let timetables: any[] = [];
  let terms: any[] = [];
  let batches: any[] = [];
  let periodTemplates: any[] = [];
  let activeVersionId: string | undefined;
  let timetableId: string | undefined;
  let serviceUnavailable = false;
  let accessDenied = false;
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
      const data = payload?.data || payload || {};
      timetableId = data.timetableId || undefined;
      activeVersionId = data.timetableVersionId || undefined;
      entries = Array.isArray(data.entries) ? data.entries : [];
      subjects = Array.isArray(data.subjects) ? data.subjects : [];
      faculty = Array.isArray(data.faculty) ? data.faculty : [];
      sections = Array.isArray(data.sections) ? data.sections : [];
      timetables = Array.isArray(data.timetables) ? data.timetables : [];
      terms = Array.isArray(data.terms) ? data.terms : [];
      batches = Array.isArray(data.batches) ? data.batches : [];
      periodTemplates = Array.isArray(data.periodTemplates) ? data.periodTemplates : [];
    } else if (res.status === 403) {
      accessDenied = true;
      serviceErrorMessage = 'You do not have access to this timetable.';
    } else {
      serviceUnavailable = true;
      serviceErrorMessage = 'Timetable service is temporarily unavailable. Please try again later.';
    }
  } catch (err) {
    serviceUnavailable = true;
    serviceErrorMessage =
      err instanceof GatewayAuthError
        ? 'You do not have access to this timetable.'
        : 'Timetable service is temporarily unavailable. Please try again later.';
  }

  return (
    <CollegeDeskShell data-testid="college-timetable-page">
      <DeskPageHeader
        title={desk.title}
        description="College-scoped timetable drafts, period templates, validation, and publication."
        data-testid="college-timetable-heading"
      />
      {accessDenied && (
        <div
          className="mb-4 rounded-md border border-red-300 bg-red-50 p-3 text-sm text-red-900"
          data-testid="college-timetable-access-denied"
        >
          {serviceErrorMessage}
        </div>
      )}
      {serviceUnavailable && (
        <div
          className="mb-4 rounded-md border border-amber-300 bg-amber-50 p-3 text-sm text-amber-900"
          data-testid="college-timetable-unavailable"
        >
          {serviceErrorMessage}
        </div>
      )}
      {!accessDenied && (
        <TimetableGrid
          timetableId={timetableId}
          timetableVersionId={activeVersionId}
          entries={entries}
          subjects={subjects}
          faculty={faculty}
          sections={sections}
          timetables={timetables}
          terms={terms}
          batches={batches}
          periodTemplates={periodTemplates}
          serviceUnavailable={serviceUnavailable}
          canWriteSlots={canWriteTimetableSlots(resolution.session.role)}
        />
      )}
    </CollegeDeskShell>
  );
}
