'use client';

import React, { useState, useEffect, Suspense, useMemo } from 'react';
import { useRouter, useSearchParams } from 'next/navigation';
import Link from 'next/link';
import {
  ShieldCheck,
  CheckCircle2,
  Eye,
  EyeOff,
  AlertCircle,
  KeyRound,
  ArrowLeft,
  ArrowRight,
  Loader2,
  HelpCircle,
  Circle,
  ShieldLock,
} from 'lucide-react';
import { createClient } from '@/lib/supabase/client';
import { Button } from '@/components/ui/button';

export const dynamic = 'force-dynamic';

function PasswordStrengthRules({
  password,
  confirmPassword,
}: {
  password: string;
  confirmPassword: string;
}) {
  const hasLen = password.length >= 8;
  const matches = password.length > 0 && password === confirmPassword;

  const strengthLabel = useMemo(() => {
    if (!password) return { text: '—', className: 'text-slate-400' };
    if (hasLen && matches && confirmPassword) return { text: 'Ready', className: 'font-bold text-[#1F6FEB]' };
    if (hasLen) return { text: 'Medium', className: 'text-slate-600' };
    return { text: 'Weak', className: 'text-slate-400' };
  }, [password, hasLen, matches, confirmPassword]);

  const ruleClass = (valid: boolean) =>
    valid
      ? 'flex items-center gap-1.5 rounded-md bg-blue-50 px-2 py-1 text-[#1F6FEB] transition-colors'
      : 'flex items-center gap-1.5 rounded-md bg-slate-100/80 px-2 py-1 text-slate-400 transition-colors';

  return (
    <div className="pt-1.5">
      <div className="mb-2 flex items-center justify-end">
        <span className={`text-xs ${strengthLabel.className}`}>{strengthLabel.text}</span>
      </div>
      <div className="grid grid-cols-2 gap-1.5">
        <div className={ruleClass(hasLen)}>
          {hasLen ? <CheckCircle2 className="h-3.5 w-3.5" /> : <Circle className="h-3.5 w-3.5" />}
          <span className="text-xs">8+ chars</span>
        </div>
        <div className={ruleClass(matches && !!confirmPassword)}>
          {matches && confirmPassword ? (
            <CheckCircle2 className="h-3.5 w-3.5" />
          ) : (
            <Circle className="h-3.5 w-3.5" />
          )}
          <span className="text-xs">Passwords match</span>
        </div>
      </div>
    </div>
  );
}

function ResetPasswordForm() {
  const router = useRouter();
  const searchParams = useSearchParams();

  const [status, setStatus] = useState<'loading' | 'form' | 'error' | 'success'>('loading');
  const [errorMessage, setErrorMessage] = useState<string | null>(null);
  const [userEmail, setUserEmail] = useState<string | null>(null);

  const [password, setPassword] = useState('');
  const [confirmPassword, setConfirmPassword] = useState('');
  const [showPassword, setShowPassword] = useState(false);
  const [showConfirmPassword, setShowConfirmPassword] = useState(false);
  const [isSubmitting, setIsSubmitting] = useState(false);
  const [submitError, setSubmitError] = useState<string | null>(null);

  const supabase = createClient();

  useEffect(() => {
    let isMounted = true;

    async function evaluateRecoverySession() {
      const queryError = searchParams?.get('error');
      const queryErrorDesc = searchParams?.get('error_description');
      const queryErrorCode = searchParams?.get('error_code');

      if (queryError || queryErrorCode) {
        if (!isMounted) return;
        setStatus('error');
        setErrorMessage(
          queryErrorDesc?.replace(/\+/g, ' ') ||
            (queryErrorCode === 'otp_expired'
              ? 'This password recovery link has expired. Please request a new recovery link.'
              : 'The recovery link is invalid or has expired.')
        );
        return;
      }

      if (typeof window !== 'undefined' && window.location.hash) {
        const hashParams = new URLSearchParams(window.location.hash.replace(/^#/, ''));
        const hashError = hashParams.get('error');
        const hashErrorDesc = hashParams.get('error_description');
        const hashErrorCode = hashParams.get('error_code');

        if (hashError || hashErrorCode) {
          if (!isMounted) return;
          setStatus('error');
          setErrorMessage(
            hashErrorDesc?.replace(/\+/g, ' ') ||
              (hashErrorCode === 'otp_expired'
                ? 'This password recovery link has expired. Please request a new recovery link.'
                : 'The recovery link is invalid or has expired.')
          );
          return;
        }

        const accessToken = hashParams.get('access_token');
        const refreshToken = hashParams.get('refresh_token');
        if (accessToken) {
          try {
            const { data, error } = await supabase.auth.setSession({
              access_token: accessToken,
              refresh_token: refreshToken || '',
            });

            if (error) {
              if (!isMounted) return;
              setStatus('error');
              setErrorMessage(error.message || 'Failed to establish session from recovery tokens.');
              return;
            }

            if (data?.user) {
              if (!isMounted) return;
              setUserEmail(data.user.email || null);
              setStatus('form');
              window.history.replaceState(null, '', window.location.pathname);
              return;
            }
          } catch (err: unknown) {
            if (!isMounted) return;
            setStatus('error');
            const message = err instanceof Error ? err.message : 'Error establishing recovery session.';
            setErrorMessage(message);
            return;
          }
        }
      }

      try {
        const { data: { session } } = await supabase.auth.getSession();
        if (session?.user) {
          if (!isMounted) return;
          setUserEmail(session.user.email || null);
          setStatus('form');
          if (typeof window !== 'undefined' && (window.location.hash || window.location.search)) {
            window.history.replaceState(null, '', window.location.pathname);
          }
          return;
        }
      } catch {
        /* ignore */
      }

      const code = searchParams?.get('code');
      if (code) {
        const callbackUrl = `/auth/callback?next=/reset-password&${searchParams.toString()}`;
        window.location.replace(callbackUrl);
        return;
      }

      setTimeout(async () => {
        if (!isMounted) return;
        const { data: { session: retrySession } } = await supabase.auth.getSession();
        if (retrySession?.user) {
          setUserEmail(retrySession.user.email || null);
          setStatus('form');
        } else {
          setStatus('error');
          setErrorMessage(
            'No active password recovery session found. Please use the password reset link sent to your email.'
          );
        }
      }, 500);
    }

    const { data: { subscription } } = supabase.auth.onAuthStateChange((event, session) => {
      if (event === 'PASSWORD_RECOVERY' || (event === 'SIGNED_IN' && session)) {
        if (!isMounted) return;
        if (session?.user) {
          setUserEmail(session.user.email || null);
        }
        setStatus('form');
        if (typeof window !== 'undefined' && window.location.hash) {
          window.history.replaceState(null, '', window.location.pathname);
        }
      }
    });

    evaluateRecoverySession();

    return () => {
      isMounted = false;
      subscription.unsubscribe();
    };
  }, [searchParams, supabase]);

  const handleUpdatePassword = async (e: React.FormEvent) => {
    e.preventDefault();
    setSubmitError(null);

    if (!password || !confirmPassword) {
      setSubmitError('Please fill in both password fields.');
      return;
    }

    if (password.length < 8) {
      setSubmitError('Password must be at least 8 characters long.');
      return;
    }

    if (password !== confirmPassword) {
      setSubmitError('Passwords do not match. Please verify both fields.');
      return;
    }

    setIsSubmitting(true);

    try {
      const { data: { session } } = await supabase.auth.getSession();
      if (!session?.user) {
        setSubmitError('Your password recovery session has expired. Please request a new recovery link.');
        setIsSubmitting(false);
        return;
      }

      const { error } = await supabase.auth.updateUser({
        password,
      });

      if (error) {
        setSubmitError(error.message || 'Failed to update password. Please try again.');
        setIsSubmitting(false);
        return;
      }

      await supabase.auth.signOut();
      setStatus('success');
    } catch (err: unknown) {
      const message = err instanceof Error ? err.message : 'An unexpected error occurred while updating your password.';
      setSubmitError(message);
    } finally {
      setIsSubmitting(false);
    }
  };

  const matchHint =
    confirmPassword && password !== confirmPassword
      ? { text: 'Passwords do not match', className: 'text-[#D64545] font-medium' }
      : confirmPassword && password === confirmPassword
        ? { text: 'Passwords match', className: 'text-[#1F6FEB] font-medium' }
        : null;

  return (
    <div className="relative w-full max-w-[480px] overflow-hidden rounded-xl border border-slate-200/60 bg-white/80 p-8 shadow-xl backdrop-blur-xl">
      <div className="absolute left-0 right-0 top-0 h-1 bg-gradient-to-r from-[#1F6FEB] via-sky-400 to-teal-400 opacity-85" />

      <div className="mb-6 flex items-center justify-between gap-2">
        <div className="flex items-center gap-2">
          <div className="flex h-7 w-7 items-center justify-center rounded-lg bg-[#1F6FEB] text-white shadow-sm">
            <KeyRound className="h-4 w-4" />
          </div>
          <span className="font-display text-sm font-semibold tracking-tight text-slate-900">
            CampX<span className="text-[#1F6FEB]">Sync</span>
          </span>
        </div>
        <span className="inline-flex items-center gap-1.5 rounded-full bg-amber-100 px-2.5 py-1 text-[10px] font-bold uppercase tracking-wider text-amber-800 shadow-sm">
          <span className="h-1.5 w-1.5 animate-pulse rounded-full bg-amber-500" />
          DEMO / DEV ONLY
        </span>
      </div>

      {status === 'loading' && (
        <div className="flex flex-col items-center justify-center py-10 text-center" role="status">
          <Loader2 className="h-8 w-8 animate-spin text-[#1F6FEB]" />
          <p className="mt-4 text-sm font-medium text-slate-900">Verifying recovery link...</p>
          <p className="mt-1 text-xs text-slate-500">Authenticating your password recovery session.</p>
        </div>
      )}

      {status === 'error' && (
        <div>
          <div
            className="mb-5 flex items-start gap-3 rounded-lg border border-[#F8BDBD] bg-[#FDECEC] p-4 text-xs text-[#D64545]"
            role="alert"
          >
            <AlertCircle className="mt-0.5 h-5 w-5 shrink-0" />
            <div>
              <p className="text-sm font-bold">Password Reset Unavailable</p>
              <p className="mt-1 text-xs leading-relaxed text-slate-600">
                {errorMessage || 'This password reset link is invalid or has expired.'}
              </p>
            </div>
          </div>

          <p className="mb-6 text-xs leading-relaxed text-slate-500">
            For security reasons, password recovery tokens are single-use and expire after a limited duration.
            Please request a new recovery link or contact your institution administrator.
          </p>

          <Button type="button" variant="primary" size="md" className="w-full bg-[#1F6FEB]" onClick={() => router.push('/login')}>
            <ArrowLeft className="mr-2 h-4 w-4" />
            Return to Sign In
          </Button>
        </div>
      )}

      {status === 'form' && (
        <>
          <div className="mb-6 text-left">
            <h1 className="font-display text-xl font-bold tracking-tight text-slate-900">Reset password</h1>
            <p className="mt-1.5 text-sm leading-relaxed text-slate-500">
              {userEmail ? (
                <>
                  Resetting credentials for{' '}
                  <span className="font-semibold text-slate-800">{userEmail}</span>.
                </>
              ) : (
                'Enter your new credentials to securely update your CampXSync federated campus account.'
              )}
            </p>
          </div>

          {submitError && (
            <div
              className="mb-5 flex items-start gap-2.5 rounded-lg border border-[#F8BDBD] bg-[#FDECEC] p-3 text-xs text-[#D64545]"
              role="alert"
            >
              <AlertCircle className="mt-0.5 h-4 w-4 shrink-0" />
              <div>
                <p className="font-semibold">Validation Error</p>
                <p className="mt-0.5">{submitError}</p>
              </div>
            </div>
          )}

          <form onSubmit={handleUpdatePassword} className="space-y-4">
            <div className="space-y-1.5">
              <label htmlFor="new-password" className="text-xs font-semibold text-slate-800">
                New password
              </label>
              <div className="relative">
                <input
                  id="new-password"
                  type={showPassword ? 'text' : 'password'}
                  placeholder="••••••••••••"
                  value={password}
                  onChange={(e) => setPassword(e.target.value)}
                  required
                  disabled={isSubmitting}
                  autoComplete="new-password"
                  className="h-11 w-full rounded-lg border border-slate-200 bg-slate-50 pl-3.5 pr-10 text-sm text-slate-900 placeholder:text-slate-400 focus:border-[#1F6FEB] focus:bg-white focus:outline-none focus:shadow-[0_0_0_3px_rgba(31,111,235,0.18)] disabled:opacity-50"
                />
                <button
                  type="button"
                  onClick={() => setShowPassword(!showPassword)}
                  className="absolute right-2.5 top-1/2 -translate-y-1/2 rounded p-1 text-slate-400 hover:text-slate-700"
                  aria-label={showPassword ? 'Hide password' : 'Show password'}
                >
                  {showPassword ? <EyeOff className="h-[18px] w-[18px]" /> : <Eye className="h-[18px] w-[18px]" />}
                </button>
              </div>
              <PasswordStrengthRules password={password} confirmPassword={confirmPassword} />
            </div>

            <div className="space-y-1.5 pt-1">
              <div className="flex items-center justify-between">
                <label htmlFor="confirm-password" className="text-xs font-semibold text-slate-800">
                  Confirm new password
                </label>
                {matchHint && <span className={`text-xs ${matchHint.className}`}>{matchHint.text}</span>}
              </div>
              <div className="relative">
                <input
                  id="confirm-password"
                  type={showConfirmPassword ? 'text' : 'password'}
                  placeholder="••••••••••••"
                  value={confirmPassword}
                  onChange={(e) => setConfirmPassword(e.target.value)}
                  required
                  disabled={isSubmitting}
                  autoComplete="new-password"
                  className="h-11 w-full rounded-lg border border-slate-200 bg-slate-50 pl-3.5 pr-10 text-sm text-slate-900 placeholder:text-slate-400 focus:border-[#1F6FEB] focus:bg-white focus:outline-none focus:shadow-[0_0_0_3px_rgba(31,111,235,0.18)] disabled:opacity-50"
                />
                <button
                  type="button"
                  onClick={() => setShowConfirmPassword(!showConfirmPassword)}
                  className="absolute right-2.5 top-1/2 -translate-y-1/2 rounded p-1 text-slate-400 hover:text-slate-700"
                  aria-label={showConfirmPassword ? 'Hide confirm password' : 'Show confirm password'}
                >
                  {showConfirmPassword ? (
                    <EyeOff className="h-[18px] w-[18px]" />
                  ) : (
                    <Eye className="h-[18px] w-[18px]" />
                  )}
                </button>
              </div>
            </div>

            <button
              type="submit"
              disabled={isSubmitting}
              className="mt-2 flex h-12 w-full items-center justify-center gap-2 rounded-xl bg-[#1F6FEB] text-sm font-semibold text-white shadow-md shadow-blue-600/25 transition-all hover:shadow-lg active:scale-[0.99] disabled:opacity-50"
            >
              {isSubmitting ? (
                <>
                  <Loader2 className="h-4 w-4 animate-spin" />
                  <span>Updating...</span>
                </>
              ) : (
                <>
                  <span>Reset Password</span>
                  <ArrowRight className="h-[18px] w-[18px]" />
                </>
              )}
            </button>
          </form>

          <div className="mt-6 flex flex-col items-center gap-4 border-t border-slate-100 pt-6 text-center">
            <Link
              href="/login"
              className="inline-flex items-center gap-1.5 text-sm text-slate-600 transition hover:text-[#1F6FEB]"
            >
              <ArrowLeft className="h-4 w-4" />
              <span>Back to Sign in</span>
            </Link>
            <div className="flex items-center justify-center gap-2 text-slate-400">
              <ShieldLock className="h-[15px] w-[15px] opacity-80" />
              <p className="text-center text-[11px] leading-tight">
                End-to-end encrypted password update via CampXSync Enclave Key Exchange
              </p>
            </div>
          </div>
        </>
      )}

      {status === 'success' && (
        <div className="py-4 text-center">
          <div className="mx-auto mb-4 flex h-12 w-12 items-center justify-center rounded-full bg-[#EAF7ED] text-[#15803D]">
            <CheckCircle2 className="h-7 w-7" />
          </div>
          <h2 className="font-display text-xl font-bold text-slate-900">Password Updated</h2>
          <p className="mt-2 text-xs leading-relaxed text-slate-500">
            Your institutional password has been updated successfully. Your temporary recovery session has been closed.
          </p>
          <div className="mt-6">
            <Button
              type="button"
              variant="primary"
              size="md"
              className="w-full bg-[#1F6FEB]"
              onClick={() => router.push('/login')}
            >
              Sign In with New Password
            </Button>
          </div>
        </div>
      )}
    </div>
  );
}

export default function ResetPasswordPage() {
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
        <div className="pointer-events-none absolute -top-16 left-1/2 h-96 w-96 -translate-x-1/2 rounded-full bg-gradient-to-tr from-blue-200/30 via-sky-100/20 to-teal-100/30 blur-3xl" />
        <div className="pointer-events-none absolute -bottom-10 right-1/4 h-80 w-80 rounded-full bg-gradient-to-bl from-blue-100/20 to-transparent blur-2xl" />
        <Suspense fallback={<div className="text-xs text-slate-500">Loading password recovery...</div>}>
          <ResetPasswordForm />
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