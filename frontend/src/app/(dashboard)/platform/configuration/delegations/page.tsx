'use client';

import { CollegeDelegationsDesk } from '@/components/iadm02/college-delegations-desk';

/**
 * IADM-02-US-039…042 — R01 Platform Configuration desk: college-setting delegations.
 */
export default function PlatformConfigurationDelegationsPage() {
  return (
    <CollegeDelegationsDesk
      apiBase="/api/platform/configuration/delegations"
      eyebrow="IADM-02 · Screen 9–12"
      title="College setting delegations"
      description="Grant, revoke, and renew one catalogue item to one college for a fixed 90 days. Enter the college UUID (platform-wide)."
      canMutate
      testIdPrefix="iadm02-delegation"
    />
  );
}
