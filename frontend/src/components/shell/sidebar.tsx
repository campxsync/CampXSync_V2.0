'use client';

import React from 'react';
import Link from 'next/link';
import { usePathname } from 'next/navigation';
import {
  ChevronLeft,
  ChevronRight,
  ShieldCheck,
  X,
} from 'lucide-react';
import { navConfigs, NavItem } from '@/lib/nav-config';
import { UserRole } from '@/lib/auth/resolve-role';
import { cn } from '@/lib/utils';

export interface SidebarProps {
  role: UserRole;
  tenantName: string | null;
  collapsed: boolean;
  onToggleCollapsed: () => void;
  mobileOpen?: boolean;
  onCloseMobile?: () => void;
  /** IADM-04 S5: R03 PENDING subscription — only subscription + profile links. */
  subscriptionLimited?: boolean;
}

function roleLabel(role: UserRole): string {
  switch (role) {
    case 'platform_admin':
      return 'Platform Operator';
    case 'system_admin':
      return 'System Admin';
    case 'auditor':
      return 'Auditor';
    case 'institution_admin':
      return 'Institution Admin';
    case 'college_admin':
      return 'College Admin';
    case 'registrar':
      return 'Registrar';
    case 'faculty':
      return 'Faculty Advisor';
    case 'student':
      return 'Student';
    default: {
      const _exhaustive: never = role;
      return String(_exhaustive);
    }
  }
}

export function Sidebar({
  role,
  tenantName,
  collapsed,
  onToggleCollapsed,
  mobileOpen = false,
  onCloseMobile,
  subscriptionLimited = false,
}: SidebarProps) {
  const pathname = usePathname();
  const allItems: NavItem[] = navConfigs[role] || [];
  const items: NavItem[] = subscriptionLimited
    ? allItems.filter(
        (i) =>
          i.href === '/institution/billing' ||
          i.href.startsWith('/institution/billing/') ||
          i.href === '/institution/profile' ||
          i.href.startsWith('/institution/profile/')
      )
    : allItems;

  return (
    <>
      {mobileOpen && (
        <div
          className="fixed inset-0 z-40 bg-slate-900/40 backdrop-blur-sm md:hidden"
          onClick={onCloseMobile}
          aria-hidden="true"
        />
      )}

      <aside
        className={cn(
          'glass-sidebar fixed inset-y-0 left-0 z-50 flex shrink-0 select-none flex-col text-slate-800 shadow-[2px_0_12px_rgba(0,0,0,0.02)] transition-all duration-200',
          'md:relative md:translate-x-0',
          mobileOpen ? 'w-64 translate-x-0' : '-translate-x-full md:translate-x-0',
          collapsed ? 'md:w-16' : 'md:w-64'
        )}
      >
        <div className="flex h-16 items-center justify-between border-b border-slate-100 px-4">
          <div className="flex items-center gap-2.5 overflow-hidden">
            <div className="flex h-9 w-9 shrink-0 items-center justify-center rounded-xl bg-gradient-to-tr from-blue-600 via-indigo-600 to-sky-500 text-white shadow-md shadow-blue-500/25">
              <ShieldCheck className="h-5 w-5" strokeWidth={2.2} />
            </div>
            {(!collapsed || mobileOpen) && (
              <div className="flex flex-col">
                <span className="text-lg font-extrabold leading-none tracking-tight text-slate-900">
                  CampX<span className="text-blue-600">Sync</span>
                </span>
                <span className="mt-0.5 max-w-[140px] truncate text-[10px] font-semibold uppercase tracking-wider text-slate-400">
                  {tenantName || 'Desktop Shell'}
                </span>
              </div>
            )}
          </div>

          <button
            suppressHydrationWarning
            onClick={onToggleCollapsed}
            className={cn(
              'hidden h-7 w-7 items-center justify-center rounded-lg text-slate-400 hover:bg-slate-100 hover:text-slate-700 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-blue-500 md:flex',
              collapsed && 'hidden'
            )}
            title={collapsed ? 'Expand sidebar' : 'Collapse sidebar'}
            aria-label={collapsed ? 'Expand sidebar' : 'Collapse sidebar'}
          >
            <ChevronLeft className="h-4 w-4" />
          </button>

          {mobileOpen && (
            <button
              suppressHydrationWarning
              onClick={onCloseMobile}
              className="flex h-8 w-8 items-center justify-center rounded-lg text-slate-500 hover:bg-slate-100 hover:text-slate-800 md:hidden"
              aria-label="Close navigation menu"
            >
              <X className="h-5 w-5" />
            </button>
          )}
        </div>

        {(!collapsed || mobileOpen) && (
          <div className="border-b border-slate-100/80 bg-slate-50/50 px-4 py-3">
            <div className="flex items-center justify-between rounded-lg border border-slate-200/80 bg-white px-2.5 py-1.5 shadow-sm">
              <div className="flex min-w-0 items-center gap-2">
                <span className="h-2 w-2 shrink-0 animate-pulse rounded-full bg-emerald-500" />
                <span className="truncate text-xs font-semibold text-slate-700">{roleLabel(role)}</span>
              </div>
              <span className="shrink-0 rounded border border-amber-300 bg-amber-100 px-1.5 py-0.5 font-mono text-[9px] font-extrabold text-amber-800">
                DEMO ROLE
              </span>
            </div>
          </div>
        )}

        <nav
          className="flex-1 space-y-1 overflow-y-auto px-3 py-4"
          aria-label="Main Navigation"
          data-testid={`${role}-main-nav`}
        >
          {(!collapsed || mobileOpen) && (
            <div className="px-3 pb-2 font-mono text-[10px] font-bold uppercase tracking-wider text-slate-400">
              System Desks
            </div>
          )}
          {items.map((item) => {
            const Icon = item.icon;
            const isActive =
              pathname === item.href || (item.href !== `/${role}` && pathname.startsWith(item.href));

            return (
              <Link
                key={item.href}
                href={item.href}
                prefetch={false}
                onClick={() => {
                  if (onCloseMobile) onCloseMobile();
                }}
                className={cn(
                  'group flex min-h-[44px] items-center gap-3 rounded-lg px-3 py-2 text-sm transition md:min-h-0',
                  isActive
                    ? 'border border-blue-200/60 bg-blue-50/80 font-semibold text-blue-700 shadow-sm'
                    : 'font-medium text-slate-600 hover:bg-slate-100/70 hover:text-slate-900',
                  collapsed && !mobileOpen && 'justify-center px-0'
                )}
                title={collapsed && !mobileOpen ? item.title : undefined}
                aria-current={isActive ? 'page' : undefined}
                data-testid={`${role}-nav-${item.href.replace(/\//g, '-').replace(/^-/, '') || 'home'}`}
              >
                <Icon
                  className={cn('h-4 w-4 shrink-0', isActive ? 'text-blue-600' : 'text-slate-400')}
                />
                {(!collapsed || mobileOpen) && <span className="flex-1 truncate">{item.title}</span>}
                {(!collapsed || mobileOpen) && isActive && (
                  <span className="h-1.5 w-1.5 rounded-full bg-blue-600" />
                )}
                {(!collapsed || mobileOpen) && item.badge && (
                  <span className="ml-auto rounded-full bg-slate-100 px-1.5 py-0.5 text-[10px] text-blue-600">
                    {item.badge}
                  </span>
                )}
              </Link>
            );
          })}
        </nav>

        {collapsed && (
          <div className="hidden border-t border-slate-200/80 p-2 md:block">
            <button
              suppressHydrationWarning
              onClick={onToggleCollapsed}
              className="flex h-8 w-full items-center justify-center rounded-lg text-slate-400 hover:bg-slate-100 hover:text-slate-700 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-blue-500"
              title="Expand sidebar"
              aria-label="Expand sidebar"
            >
              <ChevronRight className="h-4 w-4" />
            </button>
          </div>
        )}

        {(!collapsed || mobileOpen) && (
          <div className="flex flex-col gap-2 border-t border-slate-200/80 bg-slate-50/60 p-4">
            <div className="flex items-center justify-between font-mono text-[11px] text-slate-500">
              <span className="flex items-center gap-1.5">
                <span className="h-2 w-2 rounded-full bg-blue-500" />
                Fabric Mesh
              </span>
              <span className="text-slate-400">DEMO</span>
            </div>
            <div className="text-[10px] leading-tight text-slate-400">
              Shared Layout · {roleLabel(role)}
            </div>
          </div>
        )}
      </aside>
    </>
  );
}
