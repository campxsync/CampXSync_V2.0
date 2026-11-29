import React from 'react';
import { BarChart3, CreditCard, Gauge, Network, Scale, Shield } from 'lucide-react';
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
    module: 'IADM-04',
    eyebrow: 'INSTITUTE SUBSCRIPTION (DEMO)',
    title: 'Institute subscription',
    description: 'Your current plan, billing state, entitlements, and included limits for this institute only.',
    badge: 'R03',
    routeLabel: '/institution/billing',
    icon: CreditCard,
  },
  'iadm05-institution': {
    module: 'IADM-05',
    eyebrow: 'INSTITUTE GOVERNANCE (DEMO)',
    title: 'Institute governance',
    description: 'Applicable published policy and informational domain entry points. No trigger or override from this desk.',
    badge: 'R03',
    routeLabel: '/institution/governance',
    icon: Scale,
  },
  'iadm06-institution': {
    module: 'IADM-06',
    eyebrow: 'INSTITUTE ANALYTICS (DEMO)',
    title: 'Institute analytics',
    description: 'Own-institute aggregates and entitlement usage. Cross-institute rows are never shown.',
    badge: 'R03',
    routeLabel: '/institution/analytics',
    icon: BarChart3,
  },
  'iadm07-institution': {
    module: 'IADM-07',
    eyebrow: 'INSTITUTE SECURITY (DEMO)',
    title: 'Institute security',
    description: 'Read-only security posture and published standards scoped to your institute.',
    badge: 'R03',
    routeLabel: '/institution/security',
    icon: Shield,
  },
  'iadm08-institution': {
    module: 'IADM-08',
    eyebrow: 'INSTITUTE OPERATIONS (DEMO)',
    title: 'Institute operations',
    description: 'Institute-scoped audit search, alerts, and health indicators (read-only).',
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

export function InstitutionIadmDemoContextStrip({
  meta,
  className,
}: {
  meta: InstitutionIadmDeskMeta;
  className?: string;
}) {
  const Icon = meta.icon;
  return (
    <div
      className={cn(
        'flex flex-col gap-2 rounded-2xl border border-cx-line/80 bg-cx-surface/90 px-4 py-3 shadow-sm backdrop-blur-sm md:flex-row md:items-center md:justify-between',
        className,
      )}
    >
      <div className="flex items-start gap-3">
        <div className="flex h-8 w-8 shrink-0 items-center justify-center rounded-lg bg-cx-primary/15 text-cx-primary">
          <Icon className="h-4 w-4" aria-hidden />
        </div>
        <div className="space-y-0.5">
          <div className="flex flex-wrap items-center gap-2">
            <span className="rounded-full border border-[var(--cx-demo-border)] bg-[var(--cx-demo-bg)] px-2 py-0.5 font-mono text-[10px] font-bold uppercase text-[var(--cx-demo-fg)]">
              DEMO ONLY
            </span>
            <span className="font-mono text-[10px] uppercase tracking-wide text-cx-muted">
              {meta.module} • {meta.routeLabel}
            </span>
          </div>
          <p className="text-xs text-cx-muted">Own-institute scope only — cross-tenant rows withheld by policy.</p>
        </div>
      </div>
      <span className="inline-flex items-center gap-1 rounded-full border border-cx-line/80 bg-cx-canvas px-2 py-0.5 text-[10px] font-semibold uppercase text-cx-muted">
        <Network className="h-3 w-3 text-cx-secondary" aria-hidden />
        {meta.badge} INSTITUTE ADMIN
      </span>
    </div>
  );
}