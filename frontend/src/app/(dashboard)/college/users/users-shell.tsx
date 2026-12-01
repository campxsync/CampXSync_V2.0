'use client';

import Link from 'next/link';
import { CollegeDeskShell, collegeDeskSectionClass, getCadmDeskMeta, type CadmDeskKey } from '../college-desk-chrome';
import { DeskPageHeader } from '@/components/ui/desk-page-header';

const LINKS: { href: string; label: string }[] = [
  { href: '/college/users', label: 'Overview' },
  { href: '/college/users/list', label: 'User list' },
  { href: '/college/users/invite', label: 'Invite' },
  { href: '/college/users/roles', label: 'Role assignment' },
  { href: '/college/users/history', label: 'History' },
];

export function UsersDeskChrome({
  deskKey,
  children,
  banner,
}: {
  deskKey: CadmDeskKey;
  children: React.ReactNode;
  banner?: React.ReactNode;
}) {
  const desk = getCadmDeskMeta(deskKey);
  return (
    <CollegeDeskShell data-testid="cadm02-users-desk" className="p-6">
      <DeskPageHeader title={desk.title} description={desk.description} />
      <div
        data-testid="cadm02-college-context"
        className={`${collegeDeskSectionClass} px-4 py-2 text-sm text-slate-600`}
      >
        Active college context is taken from verified identity (never from the browser).
      </div>
      <nav data-testid="cadm02-users-nav" className="flex flex-wrap gap-2 text-sm">
        {LINKS.map((l) => (
          <Link
            key={l.href}
            href={l.href}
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
