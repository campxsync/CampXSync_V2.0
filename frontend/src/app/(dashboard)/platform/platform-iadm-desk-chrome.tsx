import React from 'react';
import {
  Activity,
  BarChart3,
  FileSearch,
  Gauge,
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
    module: 'iadm04',
    eyebrow: 'BILLING & SUBSCRIPTIONS',
    title: 'Billing & subscriptions',
    description:
      'Plan catalogue, institute subscriptions, invoices, payments, renewals, and DEMO trial policy. Monolith billing remains until cutover.',
    badge: 'R01 / R02',
    routeLabel: '/platform/billing',
    icon: Wallet,
  },
  'iadm04-platform-audit': {
    module: 'iadm04',
    eyebrow: 'BILLING AUDIT EVIDENCE',
    title: 'Billing audit evidence',
    description: 'Read-only invoices, subscription history, and payment references. No mutations on this desk.',
    badge: 'AUDITOR',
    routeLabel: '/platform/billing/audit',
    icon: FileSearch,
  },
  'iadm05-platform': {
    module: 'iadm05',
    eyebrow: 'DATA GOVERNANCE',
    title: 'Data governance',
    description:
      'Classification and retention policy catalogue with governed proposals. DEMO ONLY labels; domain services execute export/erasure.',
    badge: 'R01 / R02',
    routeLabel: '/platform/governance',
    icon: Scale,
  },
  'iadm05-platform-audit': {
    module: 'iadm05',
    eyebrow: 'GOVERNANCE AUDIT',
    title: 'Governance audit evidence',
    description: 'Read-only policy artefacts, request queues, and publication history for audit review.',
    badge: 'AUDITOR',
    routeLabel: '/platform/governance/audit',
    icon: FileSearch,
  },
  'iadm06-platform': {
    module: 'iadm06',
    eyebrow: 'PLATFORM ANALYTICS',
    title: 'Platform analytics & usage insights',
    description: 'Platform-level aggregates and usage insights only — no raw or person-level rows.',
    badge: 'R01 / R02',
    routeLabel: '/platform/analytics',
    icon: BarChart3,
  },
  'iadm06-platform-audit': {
    module: 'iadm06',
    eyebrow: 'ANALYTICS AUDIT',
    title: 'Analytics audit evidence',
    description: 'Export metadata, catalogue versions, and suppression settings (read-only evidence).',
    badge: 'AUDITOR',
    routeLabel: '/platform/analytics/audit',
    icon: FileSearch,
  },
  'iadm07-platform': {
    module: 'iadm07',
    eyebrow: 'SECURITY & COMPLIANCE',
    title: 'Security & compliance governance',
    description:
      'Security posture, standards register, exceptions, and DEMO fault injection for Super Admin review.',
    badge: 'R01 / R02',
    routeLabel: '/platform/security',
    icon: Shield,
  },
  'iadm07-platform-audit': {
    module: 'iadm07',
    eyebrow: 'SECURITY AUDIT',
    title: 'Security audit evidence',
    description: 'Read-only security findings, alerts, and standards publication evidence.',
    badge: 'AUDITOR',
    routeLabel: '/platform/security/audit',
    icon: FileSearch,
  },
  'iadm08-platform': {
    module: 'iadm08',
    eyebrow: 'OPERATIONS',
    title: 'Platform operations',
    description:
      'Audit investigation, on-request service health, alerts, and SLA views. Shared audit is authoritative.',
    badge: 'R01 / R02',
    routeLabel: '/platform/operations',
    icon: Activity,
  },
  'iadm08-platform-audit': {
    module: 'iadm08',
    eyebrow: 'PLATFORM AUDIT',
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

/** Dense-calm admin section surface (design tokens via cx-*). */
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

export function PlatformIadmDemoContextStrip(_props: {
  meta: PlatformIadmDeskMeta;
  className?: string;
}) {
  return null;
}