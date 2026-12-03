'use client';

import Link from 'next/link';
import {
  CollegeDeskShell,
  collegeDeskSectionClass,
  getCadmDeskMeta,
  type CadmDeskKey,
} from '../college-desk-chrome';
import { DeskPageHeader } from '@/components/ui/desk-page-header';

type NavLink = { href: string; label: string; slug: string };

const S1_LINKS: NavLink[] = [
  { href: '/college/access', label: 'Access overview', slug: 'overview' },
  { href: '/college/access/catalogue', label: 'Role catalogue', slug: 'catalogue' },
  { href: '/college/access/assignments', label: 'Assignments', slug: 'assignments' },
  { href: '/college/access/request', label: 'New request', slug: 'request' },
  { href: '/college/access/approvals', label: 'Approvals', slug: 'approvals' },
  { href: '/college/access/effective', label: 'Effective access', slug: 'effective' },
  { href: '/college/access/review', label: 'Access review', slug: 'review' },
  { href: '/college/access/audit', label: 'Audit trail', slug: 'audit' },
  { href: '/college/access/delegations', label: 'Delegations', slug: 'delegations' },
];

const LATER_LINKS: string[] = [];

export function AccessDeskChrome({
  deskKey,
  children,
  banner,
  collegeId,
  actorRole,
}: {
  deskKey: CadmDeskKey;
  children: React.ReactNode;
  banner?: React.ReactNode;
  collegeId?: string | null;
  actorRole?: string | null;
}) {
  const desk = getCadmDeskMeta(deskKey);

  return (
    <CollegeDeskShell data-testid="cadm03-access-desk" className="p-6">
      <DeskPageHeader title={desk.title} description={desk.description} />
      <div
        data-testid="cadm03-college-context"
        className={`${collegeDeskSectionClass} space-y-1 px-4 py-3 text-sm text-slate-600`}
      >
        <p>
          <span className="font-medium text-slate-800">College roles &amp; access</span>
          {actorRole ? (
            <span data-testid="cadm03-viewer-role" className="ml-2 text-xs uppercase tracking-wide text-slate-500">
              {actorRole}
            </span>
          ) : null}
        </p>
        <p className="text-xs text-slate-500">
          Context from verified identity{collegeId ? ` · ${collegeId}` : ''} — not from the browser alone.
        </p>
      </div>
      <nav data-testid="cadm03-access-nav" className="flex flex-wrap gap-2 text-sm">
        {S1_LINKS.map((l) => (
          <Link
            key={l.href}
            href={l.href}
            data-testid={`cadm03-nav-${l.slug}`}
            className="rounded border border-slate-200 bg-white px-3 py-1.5 hover:border-[#1F6FEB]/40"
          >
            {l.label}
          </Link>
        ))}
      </nav>
      {LATER_LINKS.length > 0 ? (
        <div
          data-testid="cadm03-later-screens"
          className={`${collegeDeskSectionClass} border-dashed border-slate-300 bg-slate-50/80 px-4 py-2 text-xs text-slate-600`}
        >
          Coming in a later release: {LATER_LINKS.join(', ')}.
        </div>
      ) : null}
      <footer
        data-testid="cadm03-takes-effect-note"
        className="rounded border border-slate-200 bg-white px-4 py-2 text-xs text-slate-600"
      >
        Role changes take effect at next sign-in/refresh for web pages (API gateway identity cache may lag up to about 15 seconds for grants and revocations).
      </footer>
      {banner}
      {children}
    </CollegeDeskShell>
  );
}