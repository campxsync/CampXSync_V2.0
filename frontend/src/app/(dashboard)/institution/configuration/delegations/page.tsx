'use client';

import { CollegeDelegationsDesk } from '@/components/iadm02/college-delegations-desk';

/**
 * IADM-02-US-039 — R03 Institution Admin placement (DEFAULT):
 * Institution Admin desk at /institution/configuration/delegations.
 * Own-institute scope enforced by Java + RLS.
 */
export default function InstitutionConfigurationDelegationsPage() {
  return (
    <CollegeDelegationsDesk
      apiBase="/api/institution/configuration/delegations"
      collegesApi="/api/institution/colleges"
      eyebrow="Institution · Configuration"
      title="College setting delegations"
      description="Delegate catalogue items to colleges in your institute. Validity is fixed at 90 days."
      canMutate
      testIdPrefix="iadm02-r03-delegation"
    />
  );
}
