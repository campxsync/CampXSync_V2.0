import { redirect } from 'next/navigation';
import { createClient } from '@/lib/supabase/server';
import { resolveUserRole } from '@/lib/auth/resolve-role';
import { fetchFromGateway, GatewayAuthError } from '@/lib/api/gateway-client';
import { DeskPageHeader } from '@/components/ui/desk-page-header';
import { CollegeDeskShell, getCadmDeskMeta } from '../college-desk-chrome';
import { CalendarManager, type CalendarRow } from './calendar-manager';

export const dynamic = 'force-dynamic';

export default async function CollegeAcademicCalendarPage() {
  const supabase = await createClient();
  const resolution = await resolveUserRole(supabase);

  if (!resolution.success || resolution.session.role !== 'college_admin') {
    redirect('/access-denied?reason=forbidden');
  }

  if (!resolution.session.tenantId || !resolution.session.userId) {
    redirect('/access-denied?reason=forbidden');
  }

  let calendars: CalendarRow[] = [];
  let serviceUnavailable = false;
  let serviceErrorMessage = '';

  try {
    const headers = resolution.session.collegeId
      ? { 'X-College-Id': resolution.session.collegeId }
      : undefined;
    const res = await fetchFromGateway('/api/v1/academics/calendars', { method: 'GET', headers });
    if (res.ok) {
      const data = await res.json();
      const raw = Array.isArray(data.data) ? data.data : Array.isArray(data) ? data : [];
      calendars = raw.map((c: Record<string, unknown>) => ({
        id: String(c.id || ''),
        code: String(c.calendarCode || c.code || ''),
        name: String(c.name || ''),
        calendarType: String(c.calendarType || 'ACADEMIC'),
        academicYear: String(c.academicYearId || c.academicYear || '—'),
        status: String(c.status || 'DRAFT'),
        updatedAt: c.updatedAt ? String(c.updatedAt) : undefined,
      }));
    } else {
      serviceUnavailable = true;
      serviceErrorMessage = `Academic Calendar returned HTTP ${res.status}`;
    }
  } catch (err) {
    serviceUnavailable = true;
    serviceErrorMessage =
      err instanceof GatewayAuthError
        ? `Academic Calendar unauthorized: ${err.message}`
        : 'ACD-07 Academic Calendar service offline';
  }

  const desk = getCadmDeskMeta('academic-calendar');

  return (
    <CollegeDeskShell data-testid="college-academic-calendar-page">
      <DeskPageHeader
        title={desk.title}
        description={desk.description}
        data-testid="college-academic-calendar-heading"
      />
      <CalendarManager
        initialCalendars={calendars}
        serviceUnavailable={serviceUnavailable}
        serviceErrorMessage={serviceErrorMessage}
        defaultAcademicYearId="a0000000-0000-0000-0000-000000000030"
      />
    </CollegeDeskShell>
  );
}
