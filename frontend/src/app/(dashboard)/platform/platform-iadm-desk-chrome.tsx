import React from 'react';
import {
  Activity,
  BarChart3,
  CreditCard,
  FileSearch,
  Gauge,
  Network,
  Scale,
  Shield,
  Wallet,
} from 'lucide-react';
import { cn } from '@/lib/utils';
import { deskGlassPanelClass } from '@/components/ui/desk-page-header';

export type PlatformIadmDeskKey =
  | 'iadm04-platform'
  | 'iadm04-platform-audit'
  | 'iadm05-platform'
  | 'iadm05-platform-audit'
  | 'iadm06-platform'
  | 'iadm06-platform-audit'
  | 'iadm07-platform'
  | 'iadm07-platform-audit'
  | 'iadm08-platform'
  | 'iadm08-platform-audit';

export interface PlatformIadmDeskMeta {
  module: string;
  eyebrow: string;
  title: string;
  description: string;
  badge?: string;
  routeLabel: string;
  icon: typeof Wallet;
}

export const PLATFORM_IADM_DESK_META: Record<PlatformIadmDeskKey, PlatformIadmDeskMeta> = {
  'iadm04-platform': {
    module: 'IADM-04',
    eyebrow: 'CONSORTIUM LICENSING (DEMO)',
    title: 'Billing & subscriptions',
    description:
      'Plan catalogue, institute subscriptions, invoices, payments, renewals, and DEMO trial policy. Monolith billing remains until cutover.',
    badge: 'R01 / R02',
    routeLabel: '/platform/billing',
    icon: Wallet,
  },
  'iadm04-platform-audit': {
    module: 'IADM-04',
    eyebrow: 'BILLING AUDIT EVIDENCE (DEMO)',
    title: 'Billing audit evidence',
    description: 'Read-only invoices, subscription history, and payment references. No mutations on this desk.',
    badge: 'AUDITOR',
    routeLabel: '/platform/billing/audit',
    icon: FileSearch,
  },
  'iadm05-platform': {
    module: 'IADM-05',
    eyebrow: 'DATA GOVERNANCE DESK (DEMO)',
    title: 'Data governance',
    description:
      'Classification and retention policy catalogue with governed proposals. DEMO ONLY labels; domain services execute export/erasure.',
    badge: 'R01 / R02',
    routeLabel: '/platform/governance',
    icon: Scale,
  },
  'iadm05-platform-audit': {
    module: 'IADM-05',
    eyebrow: 'GOVERNANCE AUDIT (DEMO)',
    title: 'Governance audit evidence',
    description: 'Read-only policy artefacts, request queues, and publication history for audit review.',
    badge: 'AUDITOR',
    routeLabel: '/platform/governance/audit',
    icon: FileSearch,
  },
  'iadm06-platform': {
    module: 'IADM-06',
    eyebrow: 'PLATFORM ANALYTICS (DEMO)',
    title: 'Platform analytics & usage insights',
    description: 'Platform-level aggregates and usage insights only — no raw or person-level rows.',
    badge: 'R01 / R02',
    routeLabel: '/platform/analytics',
    icon: BarChart3,
  },
  'iadm06-platform-audit': {
    module: 'IADM-06',
    eyebrow: 'ANALYTICS AUDIT (DEMO)',
    title: 'Analytics audit evidence',
    description: 'Export metadata, catalogue versions, and suppression settings (read-only evidence).',
    badge: 'AUDITOR',
    routeLabel: '/platform/analytics/audit',
    icon: FileSearch,
  },
  'iadm07-platform': {
    module: 'IADM-07',
    eyebrow: 'SECURITY DESK (DEMO)',
    title: 'Platform security',
    description: 'Security posture, standards register, exceptions, and DEMO fault injection for Super Admin review.',
    badge: 'R01 / R02',
    routeLabel: '/platform/security',
    icon: Shield,
  },
  'iadm07-platform-audit': {
    module: 'IADM-07',
    eyebrow: 'SECURITY AUDIT (DEMO)',
    title: 'Security audit evidence',
    description: 'Read-only security findings, alerts, and standards publication evidence.',
    badge: 'AUDITOR',
    routeLabel: '/platform/security/audit',
    icon: FileSearch,
  },
  'iadm08-platform': {
    module: 'IADM-08',
    eyebrow: 'OPERATIONS DESK (DEMO)',
    title: 'Platform operations',
    description: 'Audit investigation, on-request service health, alerts, and SLA views (IADM-08). Shared audit is authoritative.',
    badge: 'R01 / R02',
    routeLabel: '/platform/operations',
    icon: Activity,
  },
  'iadm08-platform-audit': {
    module: 'IADM-08',
    eyebrow: 'PLATFORM AUDIT LEDGER (DEMO)',
    title: 'Platform audit',
    description: 'Cross-service audit ledger search and read-only event detail for platform operators and auditors.',
    badge: 'AUDITOR',
    routeLabel: '/platform/audit',
    icon: Gauge,
  },
};

export function getPlatformIadmDeskMeta(key: PlatformIadmDeskKey): PlatformIadmDeskMeta {
  return PLATFORM_IADM_DESK_META[key];
}

/** Dense-calm admin section surface (IADM-06 design tokens via cx-*). */
export const platformIadmSectionClass = cn(deskGlassPanelClass, 'p-4 md:p-5');

export function PlatformIadmDeskShell({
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
      className={cn('relative mx-auto w-full max-w-[80rem] space-y-6', className)}
    >
      <div
        aria-hidden
        className="pointer-events-none absolute -left-24 -top-16 -z-10 h-96 w-96 rounded-full bg-cx-primary/10 blur-[100px]"
      />
      <div
        aria-hidden
        className="pointer-events-none absolute right-0 top-40 -z-10 h-[26rem] w-[26rem] rounded-full bg-cx-secondary/10 blur-[110px]"
      />
      <div className="relative space-y-6">{children}</div>
    </main>
  );
}

export function PlatformIadmDemoContextStrip({
  meta,
  className,
}: {
  meta: PlatformIadmDeskMeta;
  className?: string;
}) {
  const Icon = meta.icon;
  return (
    <div
      className={cn(
        'flex flex-col gap-3 rounded-2xl border border-cx-line/80 bg-cx-surface/90 px-4 py-3 shadow-sm backdrop-blur-sm md:flex-row md:items-center md:justify-between',
        className,
      )}
      data-testid={`${meta.module.toLowerCase()}-demo-context-strip`}
    >
      <div className="flex min-w-0 items-start gap-3">
        <div className="flex h-9 w-9 shrink-0 items-center justify-center rounded-xl bg-gradient-to-tr from-cx-primary to-cx-secondary text-white shadow-sm">
          <Icon className="h-[18px] w-[18px]" aria-hidden />
        </div>
        <div className="min-w-0 space-y-1">
          <div className="flex flex-wrap items-center gap-2">
            <span className="rounded-full border border-[var(--cx-demo-border)] bg-[var(--cx-demo-bg)] px-2 py-0.5 font-mono text-[10px] font-bold uppercase tracking-wider text-[var(--cx-demo-fg)]">
              DEMO ONLY
            </span>
            <span className="font-mono text-[10px] font-semibold uppercase tracking-wide text-cx-muted">
              {meta.module} • ROUTE: {meta.routeLabel}
            </span>
          </div>
          <p className="text-xs leading-relaxed text-cx-muted">
            Simulated consortium federation testbed. No live payment instruments or production ledger writes.
          </p>
        </div>
      </div>
      <div className="flex flex-wrap items-center gap-2 text-[10px] font-semibold uppercase tracking-wide text-cx-muted">
        <span className="inline-flex items-center gap-1 rounded-full border border-cx-line/80 bg-cx-canvas px-2 py-0.5">
          <Network className="h-3 w-3 text-cx-primary" aria-hidden />
          GLOBAL MESH (DEMO)
        </span>
        <span className="inline-flex items-center gap-1 rounded-full border border-cx-line/80 bg-cx-canvas px-2 py-0.5">
          <Shield className="h-3 w-3 text-cx-secondary" aria-hidden />
          {meta.badge || 'PLATFORM'}
        </span>
        <span className="inline-flex items-center gap-1 rounded-full border border-cx-line/80 bg-cx-canvas px-2 py-0.5">
          <CreditCard className="h-3 w-3 text-cx-tertiary" aria-hidden />
          SIMULATED MESH
        </span>
      </div>
    </div>
  );
}