'use client';

import Link from 'next/link';
import { CollegeDeskShell, collegeDeskSectionClass, getCadmDeskMeta, type CadmDeskKey } from '../college-desk-chrome';
import { DeskPageHeader } from '@/components/ui/desk-page-header';

type NavLink = { href: string; label: string; adminOnly?: boolean; always?: boolean };

const LINKS: NavLink[] = [
  { href: '/college/users', label: 'Overview', always: true },
  { href: '/college/users/list', label: 'User list', always: true },
  { href: '/college/users/invite', label: 'Invite', adminOnly: true },
  { href: '/college/users/roles', label: 'Role assignment', always: true },
  // US-030 — history R04 only until owner opens to other actors
  { href: '/college/users/history', label: 'History', adminOnly: true },
];

export function UsersDeskChrome({
  deskKey,
  children,
  banner,
  collegeName,
  collegeId,
  viewerPosture,
  administrationAvailable,
  showAdminLinks = true,
  readOnly = false,
}: {
  deskKey: CadmDeskKey;
  children: React.ReactNode;
  banner?: React.ReactNode;
  collegeName?: string | null;
  collegeId?: string;
  viewerPosture?: string;
  administrationAvailable?: boolean;
  showAdminLinks?: boolean;
  readOnly?: boolean;
}) {
  const desk = getCadmDeskMeta(deskKey);
  const allowAdmin = showAdminLinks && !readOnly && administrationAvailable !== false;
  const visibleLinks = LINKS.filter((l) => {
    if (l.always) return true;
    if (l.adminOnly) return allowAdmin;
    return true;
  });

  return (
    <CollegeDeskShell data-testid="cadm02-users-desk" className="p-6">
      <DeskPageHeader title={desk.title} description={desk.description} />
      <div
        data-testid="cadm02-college-context"
        className={`${collegeDeskSectionClass} space-y-1 px-4 py-3 text-sm text-slate-600`}
      >
        <p>
          <span className="font-medium text-slate-800">
            {collegeName || 'Active college context'}
          </span>
          {viewerPosture ? (
            <span data-testid="cadm02-viewer-posture" className="ml-2 text-xs uppercase tracking-wide text-slate-500">
              {viewerPosture}
            </span>
          ) : null}
        </p>
        <p className="text-xs text-slate-500">
          Context comes from verified identity
          {collegeId ? ` · ${collegeId}` : ''} — never from the browser alone.
        </p>
      </div>
      {readOnly ? (
        <div
          data-testid="cadm02-readonly-banner"
          className={`${collegeDeskSectionClass} border-slate-200 bg-slate-50 px-4 py-3 text-sm text-slate-800`}
        >
          View only — create, edit, deactivate and role assignment controls are not available for your role.
        </div>
      ) : null}
      <nav data-testid="cadm02-users-nav" className="flex flex-wrap gap-2 text-sm">
        {visibleLinks.map((l) => (
          <Link
            key={l.href}
            href={l.href}
            data-testid={`cadm02-nav-${l.label.toLowerCase().replace(/\s+/g, '-')}`}
            className="rounded border border-slate-200 bg-white px-3 py-1.5 hover:border-[#1F6FEB]/40"
          >
            {l.label}
          </Link>
        ))}
      </nav>
      {banner}
      {children}
    </CollegeDeskShell>
  );
}
