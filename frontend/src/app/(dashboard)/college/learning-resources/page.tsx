import { redirect } from 'next/navigation';
import { createClient } from '@/lib/supabase/server';
import { resolveUserRole } from '@/lib/auth/resolve-role';
import { fetchFromGateway, GatewayAuthError } from '@/lib/api/gateway-client';
import { DeskPageHeader } from '@/components/ui/desk-page-header';
import { CollegeDeskShell, getCadmDeskMeta } from '../college-desk-chrome';
import { ResourcesManager, type ResourceRow } from './resources-manager';

export const dynamic = 'force-dynamic';

export default async function CollegeLearningResourcesPage() {
  const supabase = await createClient();
  const resolution = await resolveUserRole(supabase);

  if (!resolution.success || resolution.session.role !== 'college_admin') {
    redirect('/access-denied?reason=forbidden');
  }

  if (!resolution.session.tenantId || !resolution.session.userId) {
    redirect('/access-denied?reason=forbidden');
  }

  let resources: ResourceRow[] = [];
  let serviceUnavailable = false;
  let serviceErrorMessage = '';

  try {
    const headers = resolution.session.collegeId
      ? { 'X-College-Id': resolution.session.collegeId }
      : undefined;
    const res = await fetchFromGateway('/api/v1/academics/resources', { method: 'GET', headers });
    if (res.ok) {
      const data = await res.json();
      const raw = Array.isArray(data.data) ? data.data : Array.isArray(data) ? data : [];
      resources = raw.map((r: Record<string, unknown>) => ({
        id: String(r.id || ''),
        title: String(r.title || r.name || ''),
        resourceType: String(r.resourceType || r.type || 'REFERENCE_LINK'),
        status: String(r.status || 'DRAFT'),
        externalUrl: String(r.externalUrl || r.url || '—'),
        updatedAt: r.updatedAt ? String(r.updatedAt) : undefined,
      }));
    } else {
      serviceUnavailable = true;
      serviceErrorMessage = `Learning Resources returned HTTP ${res.status}`;
    }
  } catch (err) {
    serviceUnavailable = true;
    serviceErrorMessage =
      err instanceof GatewayAuthError
        ? `Learning Resources unauthorized: ${err.message}`
        : 'ACD-08 Learning Resources service offline';
  }

  const desk = getCadmDeskMeta('learning-resources');

  return (
    <CollegeDeskShell data-testid="college-learning-resources-page">
      <DeskPageHeader
        title={desk.title}
        description={desk.description}
        data-testid="college-learning-resources-heading"
      />
      <ResourcesManager
        initialResources={resources}
        serviceUnavailable={serviceUnavailable}
        serviceErrorMessage={serviceErrorMessage}
      />
    </CollegeDeskShell>
  );
}
