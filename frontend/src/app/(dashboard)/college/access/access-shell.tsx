'use client';

import Link from 'next/link';
import { usePathname } from 'next/navigation';
import {
  CollegeDeskShell,
  getCadmDeskMeta,
  type CadmDeskKey,
} from '../college-desk-chrome';

type NavLink = { href: string; label: string; slug: string };

const S1_LINKS: NavLink[] = [
  { href: '/college/access', label: 'Access overview', slug: 'overview' },
  { href: '/college/access/catalogue', label: 'Role catalogue', slug: 'catalogue' },
  { href: '/college/access/assignments', label: 'Assignments', slug: 'assignments' },
  { href: '/college/access/request', label: 'New request', slug: 'request' },
  { href: '/college/access/approvals', label: 'Approvals', slug: 'approvals' },
  { href: '/college/access/delegations', label: 'Delegations', slug: 'delegations' },
  { href: '/college/access/effective', label: 'Effective access', slug: 'effective' },
  { href: '/college/access/review', label: 'Access review', slug: 'review' },
  { href: '/college/access/audit', label: 'Audit trail', slug: 'audit' },
];

export function AccessDeskChrome({
  deskKey,
  children,
  banner,
  collegeId,
  actorRole,
  eyebrow,
  titleOverride,
  subtitleOverride,
  actions,
}: {
  deskKey: CadmDeskKey;
  children: React.ReactNode;
  banner?: React.ReactNode;
  collegeId?: string | null;
  actorRole?: string | null;
  eyebrow?: string;
  titleOverride?: string;
  subtitleOverride?: string;
  actions?: React.ReactNode;
}) {
  const desk = getCadmDeskMeta(deskKey);
  const pathname = usePathname();
  const displayTitle = titleOverride || desk.title;
  const displayDesc = subtitleOverride || desk.description;

  return (
    <CollegeDeskShell
      data-testid="cadm03-access-desk"
      className="min-h-screen bg-[#F4F7FB] text-[#1A202C] mx-auto max-w-[1440px] space-y-6 px-8 pt-8 pb-16"
    >
      <div className="flex flex-col md:flex-row md:items-end justify-between gap-4">
        <div className="space-y-1">
          <div
            data-testid="cadm03-college-context"
            className="flex flex-wrap items-center gap-2 text-xs font-semibold uppercase tracking-wider text-[#4A5568]"
          >
            <span>{eyebrow || 'OWN COLLEGE ONLY'}</span>
            {actorRole ? (
              <span
                data-testid="cadm03-viewer-role"
                className="rounded-full bg-[#E8F0FE] px-2.5 py-0.5 text-[10px] font-semibold text-[#0D3A82]"
              >
                {actorRole}
              </span>
            ) : null}
            {collegeId ? (
              <span className="font-mono text-[10px] font-normal text-slate-400">· {collegeId}</span>
            ) : null}
          </div>
          <h1 className="text-3xl md:text-4xl font-bold tracking-tight text-[#1A202C]">{displayTitle}</h1>
          <p className="text-sm text-[#4A5568]">{displayDesc}</p>
        </div>
        {actions ? <div className="flex flex-wrap items-center gap-3">{actions}</div> : null}
      </div>

      <nav data-testid="cadm03-access-nav" className="flex flex-wrap items-center gap-1.5 border-b border-[#E2E8F0]/80 pb-3">
        {S1_LINKS.map((l) => {
          const isActive =
            l.href === '/college/access'
              ? pathname === '/college/access'
              : pathname?.startsWith(l.href);
          return (
            <Link
              key={l.href}
              href={l.href}
              data-testid={`cadm03-nav-${l.slug}`}
              className={
                isActive
                  ? 'rounded-xl bg-[#E8F0FE] px-3.5 py-1.5 text-xs font-semibold text-[#0D3A82]'
                  : 'rounded-xl px-3.5 py-1.5 text-xs font-medium text-[#4A5568] hover:bg-[#E2E8F0]/60 hover:text-[#1A202C]'
              }
            >
              {l.label}
            </Link>
          );
        })}
      </nav>

      {banner}
      {children}

      <footer
        data-testid="cadm03-takes-effect-note"
        className="flex items-center gap-2 border-t border-[#E2E8F0] pt-4 text-xs text-[#4A5568]"
      >
        <span className="inline-flex h-4 w-4 items-center justify-center rounded-full border border-slate-300 text-[10px] font-semibold text-[#4A5568]">
          i
        </span>
        <span>
          Assigned — takes effect at next sign-in/refresh for web pages (API gateway identity cache may lag up to about 15 seconds for grants and revocations).
        </span>
      </footer>
    </CollegeDeskShell>
  );
}
