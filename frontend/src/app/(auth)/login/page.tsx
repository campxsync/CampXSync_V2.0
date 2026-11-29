'use client';

import React, { useState, useEffect, Suspense } from 'react';
import { useSearchParams } from 'next/navigation';
import {
  ShieldCheck,
  CheckCircle2,
  Eye,
  EyeOff,
  AlertCircle,
  Mail,
  Lock,
  ArrowRight,
  HelpCircle,
  Shield,
  Loader2,
} from 'lucide-react';
import { createClient } from '@/lib/supabase/client';
import { Button } from '@/components/ui/button';

export const dynamic = 'force-dynamic';

function DevQuickSignInStrip() {
  return (
    <div className="mb-4 rounded-xl border border-amber-200/80 bg-amber-50 p-3 shadow-sm">
      <div className="mb-2 flex items-center justify-between">
        <div className="flex items-center gap-1.5">
          <span className="inline-flex items-center rounded px-1.5 py-0.5 text-[10px] font-bold uppercase tracking-wider text-white bg-amber-500">
            DEMO / DEV ONLY
          </span>
          <span className="text-xs font-medium text-amber-900">Quick test session links (not production sign-in)</span>
        </div>
      </div>
      <div className="flex flex-wrap justify-center gap-2">
        <a
          id="btn-quick-login-documents"
          href="/api/auth/test-session?role=college_admin&returnTo=/college/documents"
          className="rounded-md border border-blue-200 bg-white px-3 py-1.5 text-xs font-semibold text-blue-700 transition hover:bg-blue-50"
        >
          College Admin — Documents Desk
        </a>
        <a
          id="btn-quick-login-student-documents"
          data-testid="login-quick-student-documents"
          href="/api/auth/test-session?role=student&returnTo=/student/documents"
          className="rounded-md border border-indigo-200 bg-white px-3 py-1.5 text-xs font-semibold text-indigo-700 transition hover:bg-indigo-50"
        >
          Student — Documents Desk
        </a>
        <a
          id="btn-quick-login-guardians"
          href="/api/auth/test-session?role=college_admin&returnTo=/college/guardians"
          className="rounded-md border border-emerald-200 bg-white px-3 py-1.5 text-xs font-semibold text-emerald-700 transition hover:bg-emerald-50"
        >
          College Admin — Guardians Desk
        </a>
        <a
          id="btn-quick-login-lifecycle"
          data-testid="login-quick-college-lifecycle"
          href="/api/auth/test-session?role=college_admin&returnTo=/college/lifecycle"
          className="rounded-md border border-cyan-200 bg-white px-3 py-1.5 text-xs font-semibold text-cyan-700 transition hover:bg-cyan-50"
        >
          College Admin — Lifecycle Desk
        </a>
        <a
          id="btn-quick-login-faculty-advisees"
          data-testid="login-quick-faculty-advisees"
          href="/api/auth/test-session?role=faculty&returnTo=/faculty/advisees"
          className="rounded-md border border-amber-200 bg-white px-3 py-1.5 text-xs font-semibold text-amber-800 transition hover:bg-amber-100/70"
        >
          Faculty Advisor — Advisees Desk
        </a>
      </div>
    </div>
  );
}

function LoginForm() {
  const searchParams = useSearchParams();
  const returnTo = searchParams ? searchParams.get('returnTo') : null;

  const [isMounted, setIsMounted] = useState(false);
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [showPassword, setShowPassword] = useState(false);
  const [rememberDevice, setRememberDevice] = useState(true);
  const [isLoading, setIsLoading] = useState(false);
  const [errorMessage, setErrorMessage] = useState<string | null>(null);

  const [showForgotModal, setShowForgotModal] = useState(false);
  const [resetEmail, setResetEmail] = useState('');
  const [isResetting, setIsResetting] = useState(false);
  const [resetMessage, setResetMessage] = useState<string | null>(null);
  const [resetError, setResetError] = useState<string | null>(null);

  const supabase = createClient();

  useEffect(() => {
    setIsMounted(true);
  }, []);

  useEffect(() => {
    function checkAndRedirectRecovery() {
      if (typeof window === 'undefined') return false;
      const hash = window.location.hash;
      const search = window.location.search;
      const params = new URLSearchParams(search);
      const hasCode = params.has('code');
      const hasHashTokens = hash.includes('access_token');
      const isRecovery =
        hasCode ||
        hasHashTokens ||
        hash.includes('type=recovery') ||
        params.get('type') === 'recovery' ||
        params.get('next')?.includes('reset-password') ||
        hash.includes('error=') ||
        params.has('error') ||
        params.has('error_code');

      if (hasCode) {
        window.location.replace(`/auth/callback?next=/reset-password&${params.toString()}${hash}`);
        return true;
      }

      if (isRecovery) {
        window.location.replace(`/reset-password${search}${hash}`);
        return true;
      }
      return false;
    }

    if (checkAndRedirectRecovery()) return;

    window.addEventListener('hashchange', checkAndRedirectRecovery);

    const { data: { subscription } } = supabase.auth.onAuthStateChange((event) => {
      if (event === 'PASSWORD_RECOVERY') {
        window.location.replace('/reset-password');
      }
    });

    return () => {
      window.removeEventListener('hashchange', checkAndRedirectRecovery);
      subscription.unsubscribe();
    };
  }, [supabase]);

  const handleLogin = async (e: React.FormEvent) => {
    e.preventDefault();
    setErrorMessage(null);

    const trimmedEmail = email.trim();
    if (!trimmedEmail || !password) {
      setErrorMessage('Please enter both your institutional email address and password.');
      return;
    }

    setIsLoading(true);

    try {
      const { data, error } = await supabase.auth.signInWithPassword({
        email: trimmedEmail,
        password,
      });

      if (error) {
        setErrorMessage(error.message || 'Invalid institutional credentials.');
        setIsLoading(false);
        return;
      }

      if (data.user) {
        try {
          const res = await fetch(
            `/api/auth/resolve?returnTo=${encodeURIComponent(returnTo || '')}`,
            {
              method: 'GET',
              cache: 'no-store',
            }
          );

          if (res.ok) {
            const result = await res.json();
            if (result.success && result.destination) {
              window.location.href = result.destination;
              return;
            }
            if (!result.success && result.reason) {
              window.location.href = `/access-denied?reason=${encodeURIComponent(result.reason)}`;
              return;
            }
          }
        } catch {
          // fall through to home
        }

        window.location.href = '/';
      }
    } catch (err: unknown) {
      const message = err instanceof Error ? err.message : 'An unexpected error occurred during sign in.';
      setErrorMessage(message);
      setIsLoading(false);
    }
  };

  if (!isMounted) {
    return (
      <div className="rounded-2xl border border-slate-200/90 bg-white p-8 shadow-[0_10px_30px_-5px_rgba(15,23,42,0.06)] sm:p-9">
        <div className="mb-7 text-center">
          <div className="mb-4 inline-flex h-12 w-12 items-center justify-center rounded-2xl border border-blue-100 bg-blue-50 text-[#1F6FEB] shadow-sm">
            <ShieldCheck className="h-6 w-6" />
          </div>
          <h2 className="font-display text-2xl font-bold tracking-tight text-slate-900">Sign In to Workspace</h2>
          <div className="flex items-center justify-center gap-2 py-8 text-sm text-slate-500">
            <Loader2 className="h-5 w-5 animate-spin text-[#1F6FEB]" />
            <span>Initializing secure session...</span>
          </div>
        </div>
      </div>
    );
  }

  return (
    <>
      <div className="rounded-2xl border border-slate-200/90 bg-white p-8 shadow-[0_10px_30px_-5px_rgba(15,23,42,0.06),0_4px_6px_-2px_rgba(15,23,42,0.02)] sm:p-9">
        <div className="mb-7 text-center">
          <div className="mb-4 inline-flex h-12 w-12 items-center justify-center rounded-2xl border border-blue-100 bg-blue-50 text-[#1F6FEB] shadow-sm">
            <ShieldCheck className="h-6 w-6" />
          </div>
          <h1 className="font-display text-2xl font-bold tracking-tight text-slate-900 sm:text-[26px]">
            Sign In to Workspace
          </h1>
          <p className="mt-1.5 text-sm text-slate-500">
            Access your federated college node and academic intelligence
          </p>
        </div>

        {errorMessage && (
          <div className="mb-5 flex items-start gap-2.5 rounded-lg border border-[#F8BDBD] bg-[#FDECEC] p-3 text-xs text-[#D64545]">
            <AlertCircle className="mt-0.5 h-4 w-4 shrink-0" />
            <div>
              <p className="font-semibold">Authentication Error</p>
              <p className="mt-0.5">{errorMessage}</p>
            </div>
          </div>
        )}

        <form onSubmit={handleLogin} className="space-y-4" suppressHydrationWarning>
          <div>
            <label
              htmlFor="institutional-email"
              className="mb-1.5 block text-xs font-semibold text-slate-700"
            >
              Institutional Email
            </label>
            <div className="relative">
              <div className="pointer-events-none absolute inset-y-0 left-0 flex items-center pl-3.5 text-slate-400">
                <Mail className="h-4 w-4" />
              </div>
              <input
                id="institutional-email"
                type="email"
                placeholder="name@university.edu"
                value={email}
                onChange={(e) => setEmail(e.target.value)}
                autoComplete="email"
                required
                disabled={isLoading}
                suppressHydrationWarning
                className="w-full rounded-xl border border-slate-200 bg-white py-2.5 pl-10 pr-3.5 text-sm text-slate-900 shadow-sm placeholder:text-slate-400 focus:border-[#1F6FEB] focus:outline-none focus:ring-2 focus:ring-[#1F6FEB]/20 disabled:opacity-50"
              />
            </div>
          </div>

          <div>
            <label htmlFor="password" className="mb-1.5 block text-xs font-semibold text-slate-700">
              Password
            </label>
            <div className="relative">
              <div className="pointer-events-none absolute inset-y-0 left-0 flex items-center pl-3.5 text-slate-400">
                <Lock className="h-4 w-4" />
              </div>
              <input
                id="password"
                type={showPassword ? 'text' : 'password'}
                placeholder="••••••••••••"
                value={password}
                onChange={(e) => setPassword(e.target.value)}
                autoComplete="current-password"
                required
                disabled={isLoading}
                suppressHydrationWarning
                className="w-full rounded-xl border border-slate-200 bg-white py-2.5 pl-10 pr-10 text-sm text-slate-900 shadow-sm placeholder:text-slate-400 focus:border-[#1F6FEB] focus:outline-none focus:ring-2 focus:ring-[#1F6FEB]/20 disabled:opacity-50"
              />
              <button
                type="button"
                onClick={() => setShowPassword(!showPassword)}
                className="absolute inset-y-0 right-0 flex items-center pr-3 text-slate-400 hover:text-slate-600 focus:outline-none"
                aria-label={showPassword ? 'Hide password' : 'Show password'}
              >
                {showPassword ? <EyeOff className="h-4 w-4" /> : <Eye className="h-4 w-4" />}
              </button>
            </div>
          </div>

          <div className="flex items-center justify-between pt-1">
            <label className="flex cursor-pointer select-none items-center gap-2">
              <input
                type="checkbox"
                checked={rememberDevice}
                onChange={(e) => setRememberDevice(e.target.checked)}
                suppressHydrationWarning
                className="h-4 w-4 rounded border-slate-300 text-[#1F6FEB] focus:ring-[#1F6FEB]/20 focus:ring-offset-0"
              />
              <span className="text-xs text-slate-600">Remember this device for 30 days</span>
            </label>

            <button
              type="button"
              onClick={() => setShowForgotModal(true)}
              className="text-xs font-semibold text-[#1F6FEB] transition hover:text-[#1a5bc5]"
            >
              Forgot password?
            </button>
          </div>

          <div className="pt-2">
            <button
              type="submit"
              disabled={isLoading}
              suppressHydrationWarning
              className="flex w-full items-center justify-center gap-2 rounded-xl bg-[#1F6FEB] px-4 py-3 text-sm font-semibold text-white shadow-md shadow-blue-600/25 transition-all duration-150 hover:bg-[#1a5bc5] hover:shadow-lg hover:shadow-blue-600/30 active:scale-[0.99] disabled:pointer-events-none disabled:opacity-50"
            >
              {isLoading ? (
                <>
                  <Loader2 className="h-4 w-4 animate-spin" />
                  <span>Authenticating...</span>
                </>
              ) : (
                <>
                  <span>Sign In to Workspace</span>
                  <ArrowRight className="h-4 w-4" />
                </>
              )}
            </button>
          </div>
        </form>

        <div className="mt-6 flex items-center justify-between border-t border-slate-100 pt-5 text-[11px] text-slate-500">
          <span className="flex items-center gap-1.5">
            <span className="relative flex h-2 w-2">
              <span className="absolute inline-flex h-full w-full animate-ping rounded-full bg-emerald-500 opacity-75" />
              <span className="relative inline-flex h-2 w-2 rounded-full bg-emerald-500" />
            </span>
            Sync Core Engine Online
          </span>
          <span className="font-mono text-slate-400">Node ID: US-WEST-2</span>
        </div>
      </div>

      <p className="mt-6 text-center text-xs text-slate-500">
        Having trouble accessing your institution&apos;s node?{' '}
        <a href="mailto:support@campxsync.edu" className="font-medium text-[#1F6FEB] hover:underline">
          Contact Campus Registrar / IT
        </a>
      </p>

      {showForgotModal && (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/40 p-4 backdrop-blur-xs">
          <div className="w-full max-w-sm rounded-xl border border-slate-200 bg-white p-6 shadow-xl">
            <h3 className="text-base font-semibold text-slate-900">Password Reset</h3>
            <p className="mt-1 text-xs leading-relaxed text-slate-500">
              Enter your registered institutional email to receive a secure recovery link.
            </p>

            {resetMessage && (
              <div className="mt-3 flex items-start gap-2 rounded-md border border-[#B8E2C8] bg-[#F0FAF4] p-2.5 text-xs text-[#15803D]">
                <CheckCircle2 className="mt-0.5 h-4 w-4 shrink-0" />
                <p>{resetMessage}</p>
              </div>
            )}

            {resetError && (
              <div className="mt-3 flex items-start gap-2 rounded-md border border-[#F8BDBD] bg-[#FDECEC] p-2.5 text-xs text-[#D64545]">
                <AlertCircle className="mt-0.5 h-4 w-4 shrink-0" />
                <p>{resetError}</p>
              </div>
            )}

            <form
              onSubmit={async (e) => {
                e.preventDefault();
                setResetError(null);
                setResetMessage(null);
                if (!resetEmail.trim()) {
                  setResetError('Please enter your institutional email address.');
                  return;
                }
                setIsResetting(true);
                try {
                  const redirectTo = `${window.location.origin}/auth/callback?next=/reset-password`;
                  const { error } = await supabase.auth.resetPasswordForEmail(resetEmail.trim(), {
                    redirectTo,
                  });
                  if (error) {
                    setResetError(error.message || 'Failed to send reset email.');
                  } else {
                    setResetMessage('Recovery link sent! Please check your email inbox.');
                  }
                } catch (err: unknown) {
                  const message = err instanceof Error ? err.message : 'An unexpected error occurred.';
                  setResetError(message);
                } finally {
                  setIsResetting(false);
                }
              }}
              suppressHydrationWarning
              className="mt-4 space-y-3 text-left"
            >
              <div className="space-y-1">
                <label className="text-xs font-semibold text-slate-700">Registered Email</label>
                <input
                  type="email"
                  placeholder="name@university.edu"
                  value={resetEmail}
                  onChange={(e) => setResetEmail(e.target.value)}
                  required
                  disabled={isResetting}
                  suppressHydrationWarning
                  className="block w-full rounded-lg border border-slate-200 px-3 py-2 text-sm text-slate-900 placeholder:text-slate-400 focus:border-[#1F6FEB] focus:outline-none focus:ring-2 focus:ring-[#1F6FEB]/15"
                />
              </div>

              <p className="text-[11px] leading-tight text-slate-500">
                Institutional accounts may also be reset directly by your college administrator or platform IT coordinator.
              </p>

              <div className="mt-4 flex items-center justify-end gap-2 pt-2">
                <Button
                  type="button"
                  variant="secondary"
                  size="sm"
                  onClick={() => {
                    setShowForgotModal(false);
                    setResetMessage(null);
                    setResetError(null);
                  }}
                  disabled={isResetting}
                >
                  Close
                </Button>
                <Button type="submit" variant="primary" size="sm" isLoading={isResetting}>
                  Send Recovery Link
                </Button>
              </div>
            </form>
          </div>
        </div>
      )}
    </>
  );
}

export default function LoginPage() {
  return (
    <div className="flex min-h-screen flex-col justify-between bg-[#F8FAFC] text-slate-800 antialiased">
      <script
        dangerouslySetInnerHTML={{
          __html: `(function(){try{var h=window.location.hash||'';var s=window.location.search||'';var p=new URLSearchParams(s);if(p.has('code')){window.location.replace('/auth/callback?next=/reset-password&'+p.toString()+h);return;}var isRecovery=p.get('type')==='recovery'||p.has('error')||p.has('error_code')||h.indexOf('access_token')!==-1||h.indexOf('type=recovery')!==-1||h.indexOf('error=')!==-1;if(isRecovery){window.location.replace('/reset-password'+s+h);}}catch(e){}})();`,
        }}
      />

      <header className="mx-auto flex w-full max-w-6xl items-center justify-between px-6 py-6">
        <div className="flex items-center gap-2.5">
          <div className="flex h-9 w-9 items-center justify-center rounded-xl bg-[#1F6FEB] text-white shadow-md shadow-blue-500/20">
            <ShieldCheck className="h-5 w-5" strokeWidth={2.2} />
          </div>
          <span className="font-display text-2xl font-bold tracking-tight text-slate-900">
            CampX<span className="text-[#1F6FEB]">Sync</span>
          </span>
        </div>
        <div className="flex items-center gap-3">
          <span className="hidden text-xs font-medium text-slate-500 sm:inline-block">
            Institutional Identity Portal
          </span>
          <a
            href="mailto:support@campxsync.edu"
            className="inline-flex items-center gap-1.5 rounded-lg border border-slate-200 bg-white px-3 py-1.5 text-xs font-semibold text-slate-600 shadow-sm transition hover:border-slate-300 hover:text-slate-900"
          >
            <HelpCircle className="h-3.5 w-3.5 text-slate-400" />
            Need Help?
          </a>
        </div>
      </header>

      <main className="flex flex-1 flex-col items-center justify-center px-4 py-8">
        <div className="w-full max-w-[440px]">
          <DevQuickSignInStrip />
          <Suspense
            fallback={
              <div className="rounded-2xl border border-slate-200 bg-white p-8 text-center text-xs text-slate-500">
                Loading sign in...
              </div>
            }
          >
            <LoginForm />
          </Suspense>
        </div>
      </main>

      <footer className="mx-auto flex w-full max-w-6xl flex-col items-center justify-between gap-3 border-t border-slate-200/60 px-6 py-6 text-xs text-slate-500 sm:flex-row">
        <div>&copy; 2026 CampXSync Inc. Autonomous Campus Operating System.</div>
        <div className="flex items-center gap-4">
          <span className="cursor-default transition hover:text-slate-800">Privacy Policy</span>
          <span className="cursor-default transition hover:text-slate-800">Terms of Service</span>
          <span className="cursor-default transition hover:text-slate-800">System Status</span>
        </div>
      </footer>
    </div>
  );
}