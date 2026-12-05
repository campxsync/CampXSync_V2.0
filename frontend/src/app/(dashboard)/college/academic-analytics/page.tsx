import { redirect } from 'next/navigation';
import { createClient } from '@/lib/supabase/server';
import { resolveUserRole } from '@/lib/auth/resolve-role';
import { fetchFromGateway, GatewayAuthError } from '@/lib/api/gateway-client';
import { DeskPageHeader } from '@/components/ui/desk-page-header';
import { CollegeDeskShell, getCadmDeskMeta } from '../college-desk-chrome';
import { AnalyticsDashboard, type AnalyticsDashboardPayload } from './analytics-dashboard';

export const dynamic = 'force-dynamic';

export default async function CollegeAcademicAnalyticsPage() {
  const supabase = await createClient();
  const resolution = await resolveUserRole(supabase);

  if (!resolution.success || resolution.session.role !== 'college_admin') {
    redirect('/access-denied?reason=forbidden');
  }

  if (!resolution.session.tenantId || !resolution.session.userId) {
    redirect('/access-denied?reason=forbidden');
  }

  let dashboard: AnalyticsDashboardPayload | null = null;
  let serviceUnavailable = false;
  let serviceErrorMessage = '';

  try {
    const headers = resolution.session.collegeId
      ? { 'X-College-Id': resolution.session.collegeId }
      : undefined;
    const res = await fetchFromGateway(
      '/api/v1/academics/analytics/dashboard?role=college_admin&period=2026-27',
      { method: 'GET', headers }
    );
    if (res.ok) {
      const data = await res.json();
      dashboard =
        data.data && typeof data.data === 'object'
          ? (data.data as AnalyticsDashboardPayload)
          : (data as AnalyticsDashboardPayload);
    } else {
      serviceUnavailable = true;
      serviceErrorMessage = `Academic Analytics returned HTTP ${res.status}`;
    }
  } catch (err) {
    serviceUnavailable = true;
    serviceErrorMessage =
      err instanceof GatewayAuthError
        ? `Academic Analytics unauthorized: ${err.message}`
        : 'ACD-10 Academic Analytics service offline';
  }

  const desk = getCadmDeskMeta('academic-analytics');

  return (
    <CollegeDeskShell data-testid="college-academic-analytics-page">
      <DeskPageHeader
        title={desk.title}
        description={desk.description}
        data-testid="college-academic-analytics-heading"
      />
      <AnalyticsDashboard
        initialDashboard={dashboard}
        serviceUnavailable={serviceUnavailable}
        serviceErrorMessage={serviceErrorMessage}
        initialPeriod="2026-27"
      />
    </CollegeDeskShell>
  );
}
