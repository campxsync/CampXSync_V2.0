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
  actions,
}: {
  deskKey: CadmDeskKey;
  children: React.ReactNode;
  banner?: React.ReactNode;
  collegeId?: string | null;
  actorRole?: string | null;
  eyebrow?: string;
  actions?: React.ReactNode;
}) {
  const desk = getCadmDeskMeta(deskKey);
  const pathname = usePathname();

  return (
    <CollegeDeskShell data-testid="cadm03-access-desk" className="mx-auto max-w-[1280px] space-y-6 p-6 md:p-8">
      <div className="flex flex-wrap items-start justify-between gap-4 border-b border-slate-200/80 pb-5">
        <div className="space-y-1.5">
          <div
            data-testid="cadm03-college-context"
            className="flex flex-wrap items-center gap-2 text-[11px] font-semibold uppercase tracking-wider text-slate-500"
          >
            <span>{eyebrow || 'OWN COLLEGE ONLY'}</span>
            {actorRole ? (
              <span
                data-testid="cadm03-viewer-role"
                className="rounded-full bg-slate-100 px-2 py-0.5 text-[10px] font-semibold text-slate-700"
              >
                {actorRole}
              </span>
            ) : null}
            {collegeId ? (
              <span className="font-mono text-[10px] font-normal text-slate-400">· {collegeId}</span>
            ) : null}
          </div>
          <h1 className="text-2xl font-bold tracking-tight text-slate-900 sm:text-3xl">{desk.title}</h1>
          <p className="text-sm text-slate-600">{desk.description}</p>
        </div>
        {actions ? <div className="flex flex-wrap items-center gap-2.5">{actions}</div> : null}
      </div>

      <nav data-testid="cadm03-access-nav" className="flex flex-wrap items-center gap-1.5">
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
                  ? 'rounded-xl bg-slate-900 px-3.5 py-1.5 text-xs font-semibold text-white shadow-sm'
                  : 'rounded-xl border border-slate-200/80 bg-white px-3.5 py-1.5 text-xs font-medium text-slate-700 hover:border-slate-300 hover:bg-slate-50'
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
        className="flex items-center gap-2 border-t border-slate-200/80 pt-4 text-xs text-slate-500"
      >
        <span className="inline-flex h-4 w-4 items-center justify-center rounded-full border border-slate-300 text-[10px] font-semibold text-slate-500">
          i
        </span>
        <span>
          Assigned — takes effect at next sign-in/refresh for web pages (API gateway identity cache may lag up to about 15 seconds for grants and revocations).
        </span>
      </footer>
    </CollegeDeskShell>
  );
}
