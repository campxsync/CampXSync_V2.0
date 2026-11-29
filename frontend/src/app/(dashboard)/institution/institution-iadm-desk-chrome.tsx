import React from 'react';
import { BarChart3, CreditCard, Gauge, Scale, Shield } from 'lucide-react';
import { cn } from '@/lib/utils';
import { deskGlassPanelClass } from '@/components/ui/desk-page-header';

export type InstitutionIadmDeskKey =
  | 'iadm04-institution'
  | 'iadm05-institution'
  | 'iadm06-institution'
  | 'iadm07-institution'
  | 'iadm08-institution';

export interface InstitutionIadmDeskMeta {
  module: string;
  eyebrow: string;
  title: string;
  description: string;
  badge?: string;
  routeLabel: string;
  icon: typeof CreditCard;
}

export const INSTITUTION_IADM_DESK_META: Record<InstitutionIadmDeskKey, InstitutionIadmDeskMeta> = {
  'iadm04-institution': {
    module: 'iadm04',
    eyebrow: 'INSTITUTE SUBSCRIPTION',
    title: 'Institute subscription',
    description: 'Your current plan, billing state, entitlements, and included limits for this institute only.',
    badge: 'R03',
    routeLabel: '/institution/billing',
    icon: CreditCard,
  },
  'iadm05-institution': {
    module: 'iadm05',
    eyebrow: 'INSTITUTE GOVERNANCE',
    title: 'Institute governance',
    description:
      'View-only adherence desk. Published policies applicable to your institute and your governance request status. No write controls (G-16).',
    badge: 'R03',
    routeLabel: '/institution/governance',
    icon: Scale,
  },
  'iadm06-institution': {
    module: 'iadm06',
    eyebrow: 'INSTITUTE ANALYTICS',
    title: 'Institute analytics',
    description: 'Own-institute aggregates only. No cross-institute comparison.',
    badge: 'R03',
    routeLabel: '/institution/analytics',
    icon: BarChart3,
  },
  'iadm07-institution': {
    module: 'iadm07',
    eyebrow: 'INSTITUTE SECURITY',
    title: 'Institute security',
    description: 'Own institute registers only. No standard edits or resolve.',
    badge: 'R03',
    routeLabel: '/institution/security',
    icon: Shield,
  },
  'iadm08-institution': {
    module: 'iadm08',
    eyebrow: 'INSTITUTE OPERATIONS',
    title: 'My institute activity',
    description: 'Own-institute audit activity only. Platform service health is not available here.',
    badge: 'R03',
    routeLabel: '/institution/operations',
    icon: Gauge,
  },
};

export function getInstitutionIadmDeskMeta(key: InstitutionIadmDeskKey): InstitutionIadmDeskMeta {
  return INSTITUTION_IADM_DESK_META[key];
}

export const institutionIadmSectionClass = cn(deskGlassPanelClass, 'p-4 md:p-5');

export function InstitutionIadmDeskShell({
  children,
  className,
  'data-testid': testId,
}: {
  children: React.ReactNode;
  className?: string;
  'data-testid'?: string;
}) {
  return (
    <main
      data-testid={testId}
      className={cn('relative mx-auto w-full max-w-3xl space-y-6', className)}
    >
      <div
        aria-hidden
        className="pointer-events-none absolute -right-16 -top-12 -z-10 h-72 w-72 rounded-full bg-cx-secondary/10 blur-[90px]"
      />
      <div className="relative space-y-6">{children}</div>
    </main>
  );
}

export function InstitutionIadmDemoContextStrip(_props: {
  meta: InstitutionIadmDeskMeta;
  className?: string;
}) {
  return null;
}