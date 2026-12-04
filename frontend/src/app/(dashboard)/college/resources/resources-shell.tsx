'use client';

import Link from 'next/link';
import { usePathname } from 'next/navigation';
import { Building2, LayoutDashboard, Lock, Ban } from 'lucide-react';
import { cn } from '@/lib/utils';

const NAV_ITEMS = [
  { href: '/college/resources', label: 'Overview & Campuses', icon: LayoutDashboard },
  { href: '/college/resources?tab=rooms', label: 'Rooms (Unavailable)', icon: Building2 },
  { href: '/college/resources?tab=decommissioned', label: 'Decommissioned (HELD)', icon: Ban },
];

export function ResourcesShell({
  title,
  subtitle,
  children,
}: {
  title: string;
  subtitle?: string;
  children: React.ReactNode;
}) {
  const pathname = usePathname();

  return (
    <div className="min-h-screen bg-[#F4F7FB] text-[#0F172A] flex">
      <aside className="w-64 shrink-0 bg-white border-r border-[#CBD5E1] flex flex-col justify-between">
        <div>
          <div className="px-5 py-4 border-b border-[#E2E8F0]">
            <p className="text-[11px] font-semibold uppercase tracking-wider text-[#1F6FEB]">
              CADM-05 Resources
            </p>
            <h2 className="text-sm font-semibold text-[#0F172A] mt-0.5">
              Campus Resources &amp; Operations
            </h2>
          </div>
          <nav className="p-3 space-y-1" aria-label="CADM-05 Campus Resources Navigation">
            {NAV_ITEMS.map((item) => {
              const Icon = item.icon;
              const active = item.href === '/college/resources' && pathname === '/college/resources';
              return (
                <Link
                  key={item.href}
                  href={item.href}
                  className={cn(
                    'flex items-center gap-2.5 px-3 py-2 rounded text-[13px] font-medium transition-colors',
                    active
                      ? 'bg-[#EFF6FF] text-[#1F6FEB]'
                      : 'text-[#475569] hover:bg-[#F8FAFC] hover:text-[#0F172A]'
                  )}
                >
                  <Icon className="w-4 h-4 shrink-0" />
                  <span>{item.label}</span>
                </Link>
              );
            })}
          </nav>
        </div>
        <div className="p-4 border-t border-[#E2E8F0] text-[12px] text-[#475569] space-y-1.5">
          <div className="flex items-center gap-1.5 font-medium text-[#0F172A]">
            <Lock className="w-3.5 h-3.5 text-[#1F6FEB]" />
            <span>Read-Only V1 (No Export)</span>
          </div>
          <p className="text-[11px] leading-relaxed">
            Zero writes, zero checklists, zero bulk actions. Reads go strictly through owning service contracts.
          </p>
        </div>
      </aside>

      <main className="flex-1 min-w-0 p-8">
        <header className="mb-6 flex flex-wrap items-start justify-between gap-4">
          <div>
            <h1 className="text-2xl font-semibold text-[#0F172A] tracking-tight">{title}</h1>
            {subtitle && <p className="text-sm text-[#475569] mt-1">{subtitle}</p>}
          </div>
          <div className="flex items-center gap-2">
            <span
              data-testid="cadm05-readonly-badge"
              className="inline-flex items-center gap-1.5 px-2.5 py-1 rounded text-xs font-medium bg-[#EFF6FF] text-[#1F6FEB] border border-[#BFDBFE]"
            >
              <Lock className="w-3 h-3" />
              Read-Only V1
            </span>
          </div>
        </header>
        {children}
      </main>
    </div>
  );
}
