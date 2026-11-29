import { Suspense } from 'react';
import { redirect } from 'next/navigation';
import { createClient } from '@/lib/supabase/server';
import { resolveUserRole } from '@/lib/auth/resolve-role';
import { OnboardingWizard } from './onboarding-wizard';
import { DeskPageHeader } from '@/components/ui/desk-page-header';

export const dynamic = 'force-dynamic';

export default async function NewInstituteOnboardingPage() {
  const supabase = await createClient();
  const resolution = await resolveUserRole(supabase);

  if (!resolution.success || resolution.session.role !== 'platform_admin') {
    redirect('/access-denied?reason=forbidden');
  }

  return (
    <div className="mx-auto max-w-3xl space-y-6 p-6" data-testid="iadm01-onboard-page">
      <DeskPageHeader
        eyebrow="IADM-01 • Tenant Onboarding"
        title="Institutional Tenant Onboarding"
        badge="DEMO ONLY"
        description="Provision a new college, university, or multi-campus institution into the multi-tenant architecture."
      />

      <Suspense fallback={<p className="text-sm text-cx-muted">Loading wizard…</p>}>
        <OnboardingWizard />
      </Suspense>
    </div>
  );
}