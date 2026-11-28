'use client';

import React, { Suspense } from 'react';
import Link from 'next/link';
import { useSearchParams } from 'next/navigation';
import { ShieldAlert, ArrowLeft, Building2, UserX, AlertTriangle, LogOut } from 'lucide-react';
import { Button } from '@/components/ui/button';
import { createClient } from '@/lib/supabase/client';
import { secureLogoutInBrowser } from '@/lib/auth/secure-logout';

export const dynamic = 'force-dynamic';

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

  const { title, description, icon: Icon } = getReasonDetails();

  return (
    <div className="w-full max-w-md rounded-card border border-cx-line bg-cx-surface p-8 text-center shadow-cx-md">
      <div className="mx-auto flex h-14 w-14 items-center justify-center rounded-full bg-[var(--warn-bg)] text-cx-warn">
        <Icon className="h-7 w-7" />
      </div>

      <h1 className="mt-5 font-display text-xl font-bold text-cx-ink">{title}</h1>
      <p className="mt-2 text-xs leading-relaxed text-cx-muted">{description}</p>

      <div className="mt-8 flex flex-col items-center justify-center gap-3">
        {reason === 'subscription_inactive' ? (
          <>
            <Link href="/institution/billing" className="w-full sm:w-auto" data-testid="iadm04-denied-open-subscription">
              <Button variant="outline" size="sm" className="w-full">
                Open Institution Subscription Desk
              </Button>
            </Link>
            <Link href="/institution/profile" className="w-full sm:w-auto" data-testid="iadm04-denied-open-profile">
              <Button variant="outline" size="sm" className="w-full">
                Open institute profile
              </Button>
            </Link>
          </>
        ) : (
          <Link href="/login" className="w-full sm:w-auto">
            <Button variant="outline" size="sm" className="w-full">
              <ArrowLeft className="mr-1.5 h-3.5 w-3.5" />
              Return to Login
            </Button>
          </Link>
        )}

        <Button
          variant="ghost"
          size="sm"
          onClick={handleLogout}
          className="w-full sm:w-auto text-[#D64545] hover:bg-[#FDECEC]"
          data-testid="iadm04-denied-sign-out"
        >
          <LogOut className="mr-1.5 h-3.5 w-3.5" />
          Sign Out
        </Button>
      </div>

      <div className="mt-8 border-t border-cx-line pt-4 text-[11px] text-cx-muted">
        Reference: Supabase Staging Policy Guard
      </div>
    </div>
  );
}

export default function AccessDeniedPage() {
  return (
    <div className="flex min-h-screen items-center justify-center bg-cx-canvas p-6">
      <Suspense fallback={<div className="text-xs text-cx-muted">Checking permissions...</div>}>
        <AccessDeniedContent />
      </Suspense>
    </div>
  );
}
