'use client';

import React, { useState } from 'react';
import { useRouter } from 'next/navigation';
import {
  LogOut,
  Sliders,
  Building,
  ChevronDown,
  Menu,
  AlertTriangle,
} from 'lucide-react';
import { Badge } from '@/components/ui/badge';
import { Button } from '@/components/ui/button';
import { getInitials } from '@/lib/utils';
import { UserRole } from '@/lib/auth/resolve-role';
import { createClient } from '@/lib/supabase/client';
import { secureLogoutInBrowser } from '@/lib/auth/secure-logout';

export interface TopbarProps {
  displayName: string;
  email: string;
  role: UserRole;
  tenantName: string | null;
  onOpenPreferences?: () => void;
  onToggleMobileMenu?: () => void;
}

export function Topbar({
  displayName,
  email,
  role,
  tenantName,
  onOpenPreferences,
  onToggleMobileMenu,
}: TopbarProps) {
  const router = useRouter();
  const supabase = createClient();
  const [showUserMenu, setShowUserMenu] = useState(false);
  const [mounted, setMounted] = useState(false);

  React.useEffect(() => {
    setMounted(true);
  }, []);

  const handleSignOut = async () => {
    await secureLogoutInBrowser(supabase);
    router.refresh();
  };

  const getRoleBadge = () => {
    switch (role) {
      case 'platform_admin':
        return <Badge variant="role" roleType="platform">Platform Admin</Badge>;
      case 'system_admin':
        return <Badge variant="role" roleType="platform">System Admin</Badge>;
      case 'auditor':
        return <Badge variant="role" roleType="platform">Auditor</Badge>;
      case 'institution_admin':
        return <Badge variant="role" roleType="college">Institution Admin</Badge>;
      case 'college_admin':
        return <Badge variant="role" roleType="college">College Admin</Badge>;
      case 'registrar':
        return <Badge variant="role" roleType="registrar">Registrar (R31)</Badge>;
      case 'faculty':
        return <Badge variant="role" roleType="faculty">Faculty</Badge>;
      case 'student':
        return <Badge variant="role" roleType="student">Student</Badge>;
    }
  };

  return (
    <header className="glass-topbar sticky top-0 z-20 flex h-16 w-full shrink-0 items-center justify-between px-4 sm:px-6">
      <div className="flex min-w-0 items-center gap-2 sm:gap-4">
        {onToggleMobileMenu && (
          <button
            type="button"
            suppressHydrationWarning
            onClick={onToggleMobileMenu}
            className="flex h-10 w-10 items-center justify-center rounded-lg text-slate-600 hover:bg-slate-100 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-blue-500 md:hidden"
            aria-label="Toggle navigation menu"
          >
            <Menu className="h-5 w-5" />
          </button>
        )}

        <div className="flex min-w-0 items-center gap-2">
          <Building className="h-4 w-4 shrink-0 text-blue-600" />
          <span className="max-w-[130px] truncate text-sm font-semibold text-slate-900 sm:max-w-[220px] md:max-w-none">
            {tenantName || 'CampXSync Enterprise Platform'}
          </span>
          <span className="hidden rounded border border-slate-200/80 bg-slate-100 px-2 py-0.5 font-mono text-[10px] font-semibold text-slate-600 sm:inline">
            DESK CHROME
          </span>
        </div>
      </div>

      <div className="flex shrink-0 items-center gap-2 sm:gap-3" suppressHydrationWarning>
        <div className="hidden items-center gap-1.5 rounded-md border border-amber-200 bg-amber-50 px-2.5 py-1 font-mono text-xs font-medium text-amber-800 md:flex">
          <AlertTriangle className="h-3.5 w-3.5 text-amber-600" />
          <span>DEMO SANDBOX</span>
        </div>

        {getRoleBadge()}

        {mounted && onOpenPreferences && (
          <Button
            variant="ghost"
            size="sm"
            suppressHydrationWarning
            onClick={onOpenPreferences}
            className="text-slate-500 hover:text-slate-800"
            title="Workspace Preferences"
          >
            <Sliders className="h-4 w-4" />
          </Button>
        )}

        <div className="relative">
          <button
            type="button"
            suppressHydrationWarning
            onClick={() => setShowUserMenu(!showUserMenu)}
            className="flex items-center gap-2.5 rounded-lg p-1 pl-1.5 hover:bg-slate-100 focus:outline-none focus-visible:ring-2 focus-visible:ring-blue-500"
            aria-haspopup="menu"
            aria-expanded={showUserMenu}
          >
            <div className="flex h-9 w-9 items-center justify-center rounded-full bg-gradient-to-tr from-blue-600 to-indigo-700 text-xs font-bold text-white shadow-sm ring-2 ring-blue-100">
              {getInitials(displayName)}
            </div>
            <div className="hidden flex-col text-left sm:flex">
              <span className="text-xs font-semibold leading-tight text-slate-800">{displayName}</span>
              <span className="max-w-[120px] truncate font-mono text-[10px] leading-tight text-slate-400">
                {email}
              </span>
            </div>
            <ChevronDown className="hidden h-3 w-3 text-slate-400 sm:block" />
          </button>

          {showUserMenu && (
            <div className="absolute right-0 z-50 mt-2 w-56 rounded-lg border border-slate-200 bg-white py-1.5 shadow-lg">
              <div className="border-b border-slate-100 px-3 py-2">
                <p className="text-xs font-semibold text-slate-900">{displayName}</p>
                <p className="truncate text-[11px] text-slate-500">{email}</p>
              </div>

              {onOpenPreferences && (
                <button
                  type="button"
                  suppressHydrationWarning
                  onClick={() => {
                    setShowUserMenu(false);
                    onOpenPreferences();
                  }}
                  className="flex w-full items-center gap-2 px-3 py-2 text-xs text-slate-700 hover:bg-slate-50"
                >
                  <Sliders className="h-3.5 w-3.5 text-slate-400" />
                  Preferences & Display
                </button>
              )}

              <div className="my-1 border-t border-slate-100" />

              <button
                type="button"
                suppressHydrationWarning
                onClick={handleSignOut}
                data-testid="student-secure-logout"
                className="flex w-full items-center gap-2 px-3 py-2 text-xs text-rose-600 hover:bg-rose-50"
              >
                <LogOut className="h-3.5 w-3.5" />
                Sign Out
              </button>
            </div>
          )}
        </div>
      </div>
    </header>
  );
}
