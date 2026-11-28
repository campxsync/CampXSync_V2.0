'use client';

import React from 'react';
import Link from 'next/link';
import { usePathname } from 'next/navigation';
import { ChevronRight, Home } from 'lucide-react';

export function Breadcrumbs() {
  const pathname = usePathname();
  const segments = pathname.split('/').filter(Boolean);

  if (segments.length === 0) return null;

  return (
    <nav className="mb-4 flex items-center space-x-1.5 text-xs text-cx-muted" aria-label="Breadcrumb navigation">
      <Link href="/" className="flex items-center gap-1 hover:text-cx-primary" aria-label="Home Workspace">
        <Home className="h-3.5 w-3.5" />
      </Link>

      {segments.map((segment, index) => {
        const path = `/${segments.slice(0, index + 1).join('/')}`;
        const isLast = index === segments.length - 1;
        const formatted = segment
          .replace(/-/g, ' ')
          .replace(/_/g, ' ')
          .replace(/\b\w/g, (c) => c.toUpperCase());

        return (
          <React.Fragment key={path}>
            <ChevronRight className="h-3 w-3 shrink-0 text-cx-line" />
            {isLast ? (
              <span className="font-semibold text-cx-ink">{formatted}</span>
            ) : (
              <Link href={path} className="hover:text-cx-primary">
                {formatted}
              </Link>
            )}
          </React.Fragment>
        );
      })}
    </nav>
  );
}
