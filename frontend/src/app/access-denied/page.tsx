'use client';

import React, { Suspense } from 'react';
import Link from 'next/link';
import { useSearchParams } from 'next/navigation';
import {
  ShieldAlert,
  Building2,
  UserX,
  AlertTriangle,
  LogOut,
  ShieldCheck,
  HelpCircle,
  Lock,
  Home,
  LogIn,
} from 'lucide-react';
import { Button } from '@/components/ui/button';
import { createClient } from '@/lib/supabase/client';
import { secureLogoutInBrowser } from '@/lib/auth/secure-logout';

export const dynamic = 'force-dynamic';

function getErrorChip(reason: string): string {
  switch (reason) {
    case 'db_error':
      return 'ERR_DB_UNAVAILABLE (503)';
    case 'no_profile':
      return 'ERR_PROFILE_NOT_FOUND (404)';
    case 'inactive_membership':
      return 'ERR_MEMBERSHIP_INACTIVE (403)';
    case 'tenant_suspended':
      return 'ERR_TENANT_SUSPENDED (403)';
    case 'subscription_inactive':
      return 'ERR_SUBSCRIPTION_INACTIVE (402)';
    case 'no_role_assigned':
      return 'ERR_NO_ROLE_ASSIGNED (403)';
    case 'forbidden':
      return 'ERR_AUTH_SCOPE_INSUFFICIENT (403)';
    default:
      return 'ERR_ACCESS_DENIED (403)';
  }
}

function AccessDeniedContent() {
  const searchParams = useSearchParams();
  const reason = searchParams?.get('reason') || 'unauthorized';
  const supabase = createClient();

  const handleLogout = async () => {
    await secureLogoutInBrowser(supabase);
  };

  const getReasonDetails = () => {
    switch (reason) {
      case 'db_error':
        return {
          title: 'Institutional Database Service Unavailable',
          description:
            'A connectivity issue occurred while verifying your institutional profile against the database. The system administrator has been logged with diagnostic details. Please retry shortly.',
          icon: AlertTriangle,
        };
      case 'no_profile':
        return {
          title: 'Institutional Profile Not Found',
          description:
            'Your authentication was verified, but no active organizational profile is attached to your account in this college. Please contact your college administrator to grant user permissions.',
          icon: UserX,
        };
      case 'inactive_membership':
        return {
          title: 'Account Membership Inactive',
          description:
            'Your institutional membership has expired or has been temporarily deactivated by your institution administrator.',
          icon: AlertTriangle,
        };
      case 'tenant_suspended':
        return {
          title: 'Institution Workspace Suspended',
          description:
            'Access for this educational institution is currently suspended. Platform administrators may resolve status transitions.',
          icon: Building2,
        };
      case 'subscription_inactive':
        return {
          title: 'Subscription Access Unavailable',
          description:
            'Your institute is active, but commercial access requires a TRIAL or ACTIVE subscription. PENDING or missing subscriptions grant no entitlements until billing is confirmed. You may open the Institution Subscription Desk, your institute profile, or sign out.',
          icon: Building2,
        };
      case 'no_role_assigned':
        return {
          title: 'No Authoritative Role Assigned',
          description:
            'Your account is authenticated, but no active role assignments were found in your institution. Please contact your college administrator.',
          icon: UserX,
        };
      case 'forbidden':
      default:
        return {
          title: 'Access Restricted',
          description:
            'You do not have the required role permissions to access this workspace section. Contact your department administrator if you believe this is in error.',
          icon: ShieldAlert,
        };
    }
  };

  const { title, description } = getReasonDetails();
  const errorChip = getErrorChip(reason);

  return (
    <div className="relative w-full max-w-xl rounded-xl border border-slate-200/60 bg-white/85 p-8 text-center shadow-2xl backdrop-blur-2xl sm:p-10">
      <span className="mb-6 inline-flex items-center gap-2 rounded-full bg-amber-100 px-3 py-1 text-[10px] font-bold uppercase tracking-wider text-amber-800 shadow-sm">
        <span className="h-1.5 w-1.5 animate-pulse rounded-full bg-amber-500" />
        Demo Only
      </span>

      <div className="relative mx-auto mb-6 flex items-center justify-center">
        <div className="absolute inset-0 scale-110 rounded-full bg-gradient-to-tr from-blue-200/40 via-sky-200/30 to-teal-200/30 opacity-30 blur-md" />
        <div className="relative flex h-20 w-20 items-center justify-center rounded-full bg-gradient-to-tr from-blue-400 via-sky-400 to-teal-400 p-0.5 shadow-lg">
          <div className="flex h-full w-full items-center justify-center rounded-full bg-white text-[#1F6FEB]">
            <Lock className="h-9 w-9" strokeWidth={1.75} />
          </div>
        </div>
      </div>

      <div className="mb-3 inline-block rounded bg-slate-100 px-3 py-1 font-mono text-xs tracking-wide text-slate-600">
        {errorChip}
      </div>

      <h1 className="mb-3 font-display text-xl font-bold tracking-tight text-slate-900 sm:text-2xl">{title}</h1>
      <p className="mx-auto mb-8 max-w-md text-sm leading-relaxed text-slate-500">{description}</p>

      <div className="mx-auto flex w-full max-w-sm flex-col gap-3">
        {reason === 'subscription_inactive' ? (
          <>
            <Link href="/institution/billing" className="w-full" data-testid="iadm04-denied-open-subscription">
              <Button variant="outline" size="sm" className="w-full border-slate-200">
                Open Institution Subscription Desk
              </Button>
            </Link>
            <Link href="/institution/profile" className="w-full" data-testid="iadm04-denied-open-profile">
              <Button variant="outline" size="sm" className="w-full border-slate-200">
                Open institute profile
              </Button>
            </Link>
          </>
        ) : null}

        <Link
          href="/"
          className="inline-flex w-full items-center justify-center gap-2 rounded-lg bg-[#1F6FEB] px-6 py-3 text-sm font-semibold text-white shadow-md transition hover:bg-[#1a5bc5] active:scale-[0.98]"
        >
          <Home className="h-4 w-4" />
          Return home
        </Link>

        <Link
          href="/login"
          className="inline-flex w-full items-center justify-center gap-2 rounded-lg bg-slate-100 px-6 py-2.5 text-sm font-semibold text-slate-800 transition hover:bg-slate-200"
        >
          <LogIn className="h-4 w-4 text-slate-500" />
          Sign in with a different account
        </Link>

        <Button
          variant="ghost"
          size="sm"
          onClick={handleLogout}
          className="w-full text-[#D64545] hover:bg-[#FDECEC]"
          data-testid="iadm04-denied-sign-out"
        >
          <LogOut className="mr-1.5 h-3.5 w-3.5" />
          Sign Out
        </Button>
      </div>

      <div className="mt-8 border-t border-slate-100 pt-6 text-[11px] text-slate-400">
        Reference: Supabase Staging Policy Guard
      </div>
    </div>
  );
}

export default function AccessDeniedPage() {
  return (
    <div className="flex min-h-screen flex-col justify-between bg-[#F8FAFC] text-slate-800 antialiased">
      <header className="mx-auto flex w-full max-w-6xl items-center justify-between px-6 py-6">
        <div className="flex items-center gap-2.5">
          <div className="flex h-9 w-9 items-center justify-center rounded-xl bg-[#1F6FEB] text-white shadow-md shadow-blue-500/20">
            <ShieldCheck className="h-5 w-5" strokeWidth={2.2} />
          </div>
          <span className="font-display text-2xl font-bold tracking-tight text-slate-900">
            CampX<span className="text-[#1F6FEB]">Sync</span>
          </span>
        </div>
        <a
          href="mailto:support@campxsync.edu"
          className="inline-flex items-center gap-1.5 rounded-lg border border-slate-200 bg-white px-3 py-1.5 text-xs font-semibold text-slate-600 shadow-sm transition hover:border-slate-300 hover:text-slate-900"
        >
          <HelpCircle className="h-3.5 w-3.5 text-slate-400" />
          Need Help?
        </a>
      </header>

      <main className="relative flex flex-1 flex-col items-center justify-center px-4 py-8">
        <div className="pointer-events-none absolute -top-16 left-1/2 h-96 w-96 -translate-x-1/2 rounded-full bg-gradient-to-tr from-blue-200/20 via-sky-100/15 to-teal-100/20 blur-3xl" />
        <Suspense fallback={<div className="text-xs text-slate-500">Checking permissions...</div>}>
          <AccessDeniedContent />
        </Suspense>
      </main>

      <footer className="mx-auto flex w-full max-w-6xl flex-col items-center justify-between gap-3 border-t border-slate-200/60 px-6 py-6 text-xs text-slate-500 sm:flex-row">
        <div>&copy; 2026 CampXSync Inc. Autonomous Campus Operating System.</div>
        <div className="flex items-center gap-4">
          <span className="transition hover:text-slate-800">Privacy Policy</span>
          <span className="transition hover:text-slate-800">Terms of Service</span>
          <span className="transition hover:text-slate-800">System Status</span>
        </div>
      </footer>
    </div>
  );
}