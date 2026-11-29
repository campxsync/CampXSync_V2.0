import React from 'react';
import Link from 'next/link';
import { Fingerprint, Lock, Network, Shield } from 'lucide-react';
import { cn } from '@/lib/utils';
import { DeskPageHeader, deskGlassPanelClass } from '@/components/ui/desk-page-header';

export const IADM_PLATFORM_SCOPE = 'R01-OPERATOR';
export const IADM_INSTITUTION_SCOPE = 'R03 ENCLAVE CONTROLLER';
export const IADM_DEMO_MESH = 'Global Consortium Mesh (DEMO)';

export type IadmDeskScope = 'platform' | 'institution';

export type IadmDeskKey =
  | 'overview'
  | 'governance'
  | 'profiles'
  | 'profile-detail'
  | 'register'
  | 'registrations'
  | 'matrix'
  | 'grant-queue'
  | 'handover'
  | 'requests'
  | 'reviews'
  | 'delegations'
  | 'catalog-changes'
  | 'evidence'
  | 'technical'
  | 'institution-overview'
  | 'institution-profile-detail'
  | 'institution-requests'
  | 'institution-reviews'
  | 'institution-delegations';

export interface IadmDeskMeta {
  eyebrow: string;
  title: string;
  description: string;
  badge?: string;
  route?: string;
}

export const IADM_DESK_META: Record<IadmDeskKey, IadmDeskMeta> = {
  overview: {
    eyebrow: 'IADM-03 ACCESS DESK',
    title: 'Identity and Access',
    description:
      'Federated role-based access control and cryptographic privilege directory across collegiate mesh nodes. Platform Operator (R01) scope.',
    badge: 'R01',
    route: '/platform/identity',
  },
  governance: {
    eyebrow: 'IADM-03 • GOVERNANCE READ',
    title: 'Identity Governance',
    description:
      'Ceiling and claims contract for gateway consumers. Collegiate identity governance policy enforcement, zero-trust role lifecycle, and SoD matrices (DEMO labels where synthetic).',
    badge: 'US-031',
    route: '/platform/identity/governance',
  },
  profiles: {
    eyebrow: 'PRINCIPAL REGISTER',
    title: 'Administrator profiles',
    description:
      'Population limited to System Admin (R02) and Institution Admin (R03). Invitation email is sent by Supabase Auth.',
    route: '/platform/identity/profiles',
  },
  'profile-detail': {
    eyebrow: 'SUBJECT ACCESS DETAIL',
    title: 'Profile access detail',
    description: 'Grant assignments, status transitions, ceiling probes, and request decisions for a single subject.',
    route: '/platform/identity/profiles',
  },
  register: {
    eyebrow: 'PERMISSION REGISTER',
    title: 'Permission register',
    description: 'Canonical permission keys, service ownership, role holders, and entitlement posture (IADM-03 US-008).',
    route: '/platform/identity/register',
  },
  registrations: {
    eyebrow: 'SERVICE REGISTRATIONS',
    title: 'Service registrations',
    description: 'Downstream microservice HMAC registrations and gateway routing contracts for IADM-03 consumers.',
    route: '/platform/identity/registrations',
  },
  matrix: {
    eyebrow: 'ROLE MATRIX',
    title: 'Permission matrix',
    description: 'R01–R39 provisional RBAC matrix versus live catalogue; differences surfaced for operator review.',
    route: '/platform/identity/matrix',
  },
  'grant-queue': {
    eyebrow: 'GRANT QUEUE',
    title: 'Grant queue (record-only)',
    description: 'Recorded grant intents and queue posture without silent auto-execution.',
    route: '/platform/identity/grant-queue',
  },
  handover: {
    eyebrow: 'HANDOVER STATUS',
    title: 'Handover status',
    description: 'Administrator credential handover and first-login readiness across institute boundaries.',
    route: '/platform/identity/handover',
  },
  requests: {
    eyebrow: 'ACCESS REQUESTS',
    title: 'Access requests',
    description: 'Pending privilege elevation and access change requests awaiting platform decisions.',
    route: '/platform/identity/requests',
  },
  reviews: {
    eyebrow: 'ACCESS REVIEWS',
    title: 'Access reviews',
    description: 'Periodic certification campaigns and open review items for platform-scoped administrators.',
    route: '/platform/identity/reviews',
  },
  delegations: {
    eyebrow: 'DELEGATIONS',
    title: 'Delegations',
    description: 'Time-bound delegated actions with explicit allowed operations and revocation controls.',
    route: '/platform/identity/delegations',
  },
  'catalog-changes': {
    eyebrow: 'CATALOGUE CHANGES',
    title: 'Catalogue changes',
    description: 'Role and permission catalogue mutations awaiting publication or rollback.',
    route: '/platform/identity/catalog-changes',
  },
  evidence: {
    eyebrow: 'AUDITOR LEDGER (DEMO)',
    title: 'Access evidence',
    description:
      'Auditor (R28) read-only view of role catalogue counts, administrator profiles, and IADM-03 audit evidence. No mutation controls on this desk.',
    badge: 'R28',
    route: '/platform/identity/evidence',
  },
  technical: {
    eyebrow: 'TECHNICAL IDENTITIES',
    title: 'Technical identities',
    description: 'R02 technical identity provisioning and negative authorization probes.',
    badge: 'R02',
    route: '/platform/identity/technical',
  },
  'institution-overview': {
    eyebrow: 'INSTITUTION ACCESS GOVERNANCE (DEMO)',
    title: 'Access',
    description:
      'Institution-wide access governance for your institute only. Cross-institute rows are never shown (R03 scope).',
    badge: 'R03',
    route: '/institution/access',
  },
  'institution-profile-detail': {
    eyebrow: 'INSTITUTION PROFILE',
    title: 'Profile detail',
    description: 'Institute-scoped subject access detail, grants, and status within your tenant boundary.',
    route: '/institution/access',
  },
  'institution-requests': {
    eyebrow: 'INSTITUTION REQUESTS',
    title: 'Access requests',
    description: 'Institute-scoped access requests awaiting institution administrator decisions.',
    route: '/institution/access/requests',
  },
  'institution-reviews': {
    eyebrow: 'INSTITUTION REVIEWS',
    title: 'Access reviews',
    description: 'Open periodic reviews and certification items for your institute.',
    route: '/institution/access/reviews',
  },
  'institution-delegations': {
    eyebrow: 'INSTITUTION DELEGATIONS',
    title: 'Delegations',
    description: 'Institute-scoped delegation records and revocation.',
    route: '/institution/access/delegations',
  },
};

export function getIadmDeskMeta(key: IadmDeskKey): IadmDeskMeta {
  return IADM_DESK_META[key];
}

export const iadmDeskSectionClass = deskGlassPanelClass;

export const iadmDeskLinkClass =
  'inline-flex items-center gap-1.5 rounded-xl border border-cx-line/80 bg-cx-surface/95 px-4 py-2 text-sm font-medium text-cx-ink shadow-sm transition-colors hover:bg-cx-canvas';

export const iadmDeskPrimaryLinkClass =
  'inline-flex items-center gap-1.5 rounded-xl bg-gradient-to-r from-blue-700 via-indigo-600 to-violet-600 px-4 py-2 text-sm font-semibold text-white shadow-sm transition-opacity hover:opacity-95';

export const iadmDeskMutedLinkClass =
  'inline-flex items-center gap-1.5 rounded-xl border border-cx-line/80 bg-cx-canvas/80 px-4 py-2 text-sm text-cx-ink transition-colors hover:bg-cx-surface';

export function IadmDeskShell({
  children,
  className,
  'data-testid': testId,
}: {
  children: React.ReactNode;
  className?: string;
  'data-testid'?: string;
}) {
  return (
    <div data-testid={testId} className={cn('relative mx-auto w-full max-w-[80rem] space-y-6', className)}>
      <div
        aria-hidden
        className="pointer-events-none absolute -left-20 -top-12 -z-10 h-96 w-96 rounded-full bg-blue-500/10 blur-[100px]"
      />
      <div
        aria-hidden
        className="pointer-events-none absolute right-0 top-48 -z-10 h-[28rem] w-[28rem] rounded-full bg-violet-500/10 blur-[120px]"
      />
      <div
        aria-hidden
        className="pointer-events-none absolute left-1/3 top-96 -z-10 h-80 w-80 rounded-full bg-fuchsia-500/10 blur-[90px]"
      />
      <div className="relative space-y-6">{children}</div>
    </div>
  );
}

export function IadmDemoContextStrip({
  scope,
  screenLabel,
  routeLabel,
  className,
}: {
  scope: IadmDeskScope;
  screenLabel: string;
  routeLabel?: string;
  className?: string;
}) {
  const scopeLabel = scope === 'platform' ? IADM_PLATFORM_SCOPE : IADM_INSTITUTION_SCOPE;
  return (
    <div
      className={cn(
        'flex flex-col gap-3 rounded-xl border border-indigo-100/80 bg-indigo-50/40 px-4 py-2.5 shadow-sm backdrop-blur-md md:flex-row md:items-center md:justify-between',
        className,
      )}
    >
      <div className="flex flex-wrap items-center gap-2.5">
        <span className="inline-flex items-center gap-1.5 rounded-full bg-rose-100 px-2.5 py-0.5 font-mono text-[10px] font-bold uppercase tracking-wider text-rose-800">
          <span className="h-1.5 w-1.5 animate-pulse rounded-full bg-rose-600" />
          DEMO VIEW • READ-ONLY
        </span>
        <span className="text-xs font-medium text-slate-600">IADM-03 — {screenLabel}</span>
        {routeLabel ? (
          <span className="hidden font-mono text-[10px] text-cx-muted sm:inline">{routeLabel}</span>
        ) : null}
      </div>
      <div className="flex flex-wrap items-center gap-2 text-[10px] font-semibold uppercase tracking-wide text-slate-600">
        <span className="inline-flex items-center gap-1 rounded-full bg-white/90 px-2 py-0.5 shadow-sm">
          <Network className="h-3 w-3 text-blue-600" />
          {scope === 'platform' ? IADM_DEMO_MESH : 'PHU-FED-01 (DEMO)'}
        </span>
        <span className="inline-flex items-center gap-1 rounded-full bg-white/90 px-2 py-0.5 shadow-sm">
          <Shield className="h-3 w-3 text-violet-600" />
          {scopeLabel}
        </span>
        <span className="inline-flex items-center gap-1 rounded-full bg-white/90 px-2 py-0.5 shadow-sm">
          <Fingerprint className="h-3 w-3 text-fuchsia-700" />
          SYNTHETIC SANDBOX
        </span>
        <span className="hidden items-center gap-1 rounded-full bg-white/90 px-2 py-0.5 shadow-sm lg:inline-flex">
          <Lock className="h-3 w-3 text-amber-700" />
          EPOCH #418 (DEMO)
        </span>
      </div>
    </div>
  );
}

export function IadmStatCard({
  label,
  value,
  note,
  testId,
  className,
}: {
  label: string;
  value: React.ReactNode;
  note?: React.ReactNode;
  testId?: string;
  className?: string;
}) {
  return (
    <div className={cn(iadmDeskSectionClass, 'p-4', className)}>
      <p className="font-mono text-[10px] font-bold uppercase tracking-wider text-cx-muted">{label}</p>
      <p className="mt-1 font-display text-lg font-semibold text-cx-ink" data-testid={testId}>
        {value ?? '—'}
      </p>
      {note ? <p className="mt-1 text-xs text-cx-muted">{note}</p> : null}
    </div>
  );
}

const PLATFORM_NAV: Array<{ href: string; label: string; testId: string; primary?: boolean }> = [
  { href: '/platform/identity/register', label: 'Permission Register', testId: 'iadm03-open-register', primary: true },
  { href: '/platform/identity/matrix', label: 'Role Matrix', testId: 'iadm03-open-matrix', primary: true },
  { href: '/platform/identity/grant-queue', label: 'Grant Queue', testId: 'iadm03-open-grant-queue', primary: true },
  { href: '/platform/identity/reviews', label: 'Access Reviews', testId: 'iadm03-open-reviews', primary: true },
  { href: '/platform/identity/delegations', label: 'Delegations', testId: 'iadm03-open-delegations', primary: true },
  { href: '/platform/identity/registrations', label: 'Service Registrations', testId: 'iadm03-open-registrations', primary: true },
  { href: '/platform/identity/handover', label: 'Handover Status', testId: 'iadm03-open-handover', primary: true },
  { href: '/platform/identity/profiles', label: 'Administrator profiles', testId: 'iadm03-open-profiles', primary: true },
  { href: '/platform/identity/requests', label: 'Access requests', testId: 'iadm03-open-requests' },
  { href: '/platform/identity/catalog-changes', label: 'Catalogue changes', testId: 'iadm03-open-catalog-changes' },
  { href: '/platform/identity/governance', label: 'Governance read', testId: 'iadm03-open-governance' },
  { href: '/platform/identity/evidence', label: 'Access evidence (Auditor)', testId: 'iadm03-open-evidence' },
  { href: '/platform/identity/technical', label: 'Technical identities (R02)', testId: 'iadm03-open-technical' },
];

export function IadmPlatformQuickNav() {
  return (
    <nav
      className={cn(iadmDeskSectionClass, 'flex flex-wrap gap-2 p-3')}
      aria-label="IADM-03 platform routes"
      data-testid="iadm03-quick-nav"
    >
      {PLATFORM_NAV.map((item) => (
        <Link
          key={item.testId}
          href={item.href}
          className={item.primary ? iadmDeskPrimaryLinkClass : iadmDeskMutedLinkClass}
          data-testid={item.testId}
        >
          {item.label}
        </Link>
      ))}
    </nav>
  );
}

export function IadmInstitutionQuickNav() {
  return (
    <nav className={cn(iadmDeskSectionClass, 'flex flex-wrap gap-2 p-3')} aria-label="IADM-03 institution routes">
      <Link href="/institution/access/delegations" className={iadmDeskPrimaryLinkClass} data-testid="iadm03-open-delegations">
        Delegations
      </Link>
      <Link href="/institution/access/requests" className={iadmDeskMutedLinkClass} data-testid="iadm03-open-requests">
        Access requests
      </Link>
      <Link href="/institution/access/reviews" className={iadmDeskMutedLinkClass} data-testid="iadm03-open-reviews">
        Access reviews
      </Link>
    </nav>
  );
}

export function IadmGuardrailBanner({
  onDismiss,
  className,
}: {
  onDismiss?: () => void;
  className?: string;
}) {
  return (
    <div
      className={cn(
        'flex flex-col gap-2 rounded-xl border border-red-200/80 bg-red-50/90 p-4 text-sm text-red-900 shadow-sm md:flex-row md:items-center md:justify-between',
        className,
      )}
      data-testid="iadm03-guardrail-banner"
    >
      <p className="max-w-3xl leading-relaxed">
        <span className="font-mono text-[10px] font-bold uppercase tracking-wider text-red-700">
          Restricted enclave access (DEMO):
        </span>{' '}
        Elevated probe into sovereign medical node blocked by k-anonymity policy §4.2. Action logged with integrity seal.
      </p>
      {onDismiss ? (
        <button
          type="button"
          className="shrink-0 rounded-lg border border-red-200 bg-white px-3 py-1.5 text-xs font-medium text-red-800"
          onClick={onDismiss}
        >
          Dismiss
        </button>
      ) : null}
    </div>
  );
}

export function IadmPageLayout({
  deskKey,
  scope = 'platform',
  testId,
  routeLabel,
  backHref,
  backLabel,
  backTestId,
  headerActions,
  children,
}: {
  deskKey: IadmDeskKey;
  scope?: IadmDeskScope;
  testId: string;
  routeLabel?: string;
  backHref?: string;
  backLabel?: React.ReactNode;
  backTestId?: string;
  headerActions?: React.ReactNode;
  children: React.ReactNode;
}) {
  const desk = getIadmDeskMeta(deskKey);
  return (
    <IadmDeskShell className="p-6" data-testid={testId}>
      <IadmDemoContextStrip
        scope={scope}
        screenLabel={desk.title}
        routeLabel={routeLabel || (desk.route ? `Route: ${desk.route}` : undefined)}
      />
      {backHref ? (
        <IadmBackLink href={backHref} testId={backTestId}>
          {backLabel ?? `← ${scope === 'platform' ? 'Identity & access' : 'Institute access'}`}
        </IadmBackLink>
      ) : null}
      <DeskPageHeader
        eyebrow={desk.eyebrow}
        title={desk.title}
        description={desk.description}
        badge={desk.badge}
        actions={headerActions}
      />
      {children}
    </IadmDeskShell>
  );
}

export function IadmBackLink({
  href,
  children,
  testId,
}: {
  href: string;
  children: React.ReactNode;
  testId?: string;
}) {
  return (
    <Link href={href} className="text-sm font-medium text-cx-muted hover:text-cx-ink hover:underline" data-testid={testId}>
      {children}
    </Link>
  );
}