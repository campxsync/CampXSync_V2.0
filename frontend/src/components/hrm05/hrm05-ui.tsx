'use client';

import React from 'react';
import Link from 'next/link';
import { usePathname } from 'next/navigation';
import {
  AlertCircle,
  CheckCircle2,
  FileSpreadsheet,
  Inbox,
  Layers,
  Lock,
  RefreshCw,
  ShieldAlert,
  ShieldCheck,
  Wallet,
} from 'lucide-react';

/** Format numeric string or number in Indian Rupee grouping (e.g. ₹12,50,000.00). */
export function formatINR(value: string | number | null | undefined, masked = false): string {
  if (masked || value === 'MASKED') return '••••••';
  if (value === null || value === undefined || value === '') return '—';
  const num = typeof value === 'number' ? value : Number(String(value).replace(/,/g, ''));
  if (!Number.isFinite(num)) return String(value);
  return new Intl.NumberFormat('en-IN', {
    style: 'currency',
    currency: 'INR',
    minimumFractionDigits: 2,
    maximumFractionDigits: 2,
  }).format(num);
}

export function MaskedAmount({
  value,
  masked = false,
  className = '',
}: {
  value: string | number | null | undefined;
  masked?: boolean;
  className?: string;
}) {
  const isMasked = masked || value === 'MASKED';
  if (isMasked) {
    return (
      <span
        className={`inline-flex items-center gap-1 rounded bg-slate-100 px-2 py-0.5 font-mono text-xs font-medium text-slate-600 ${className}`}
        title="Salary amount masked by default for Auditor (R28)"
        data-testid="hrm05-masked-amount"
      >
        <Lock className="h-3 w-3 text-slate-400" aria-hidden="true" />
        <span>Masked</span>
      </span>
    );
  }
  return <span className={`font-mono tabular-nums ${className}`}>{formatINR(value)}</span>;
}

const STATUS_STYLES: Record<string, string> = {
  APPROVED: 'bg-emerald-50 text-emerald-700 border-emerald-200',
  SEALED: 'bg-emerald-50 text-emerald-700 border-emerald-200',
  ACCEPTED: 'bg-emerald-50 text-emerald-700 border-emerald-200',
  ACTIVE: 'bg-emerald-50 text-emerald-700 border-emerald-200',
  ROLLED_OVER: 'bg-indigo-50 text-indigo-700 border-indigo-200',
  PENDING_HR_REVIEW: 'bg-amber-50 text-amber-800 border-amber-200',
  PENDING_APPROVAL: 'bg-indigo-50 text-indigo-700 border-indigo-200',
  PENDING_EXCEPTION_APPROVAL: 'bg-rose-50 text-rose-700 border-rose-200',
  PENDING: 'bg-amber-50 text-amber-800 border-amber-200',
  OPEN: 'bg-sky-50 text-sky-700 border-sky-200',
  DRAFT: 'bg-slate-100 text-slate-700 border-slate-200',
  REJECTED: 'bg-rose-50 text-rose-700 border-rose-200',
  DISCREPANCY_REJECTED: 'bg-rose-50 text-rose-700 border-rose-200',
  VOIDED: 'bg-rose-50 text-rose-700 border-rose-200',
  REOPENED: 'bg-amber-50 text-amber-800 border-amber-200',
  WITHDRAWN: 'bg-slate-100 text-slate-600 border-slate-200',
  REVERSED: 'bg-slate-100 text-slate-600 border-slate-200',
  INACTIVE: 'bg-slate-100 text-slate-500 border-slate-200',
  REGULAR: 'bg-indigo-50 text-indigo-700 border-indigo-200',
  SUPPLEMENTARY: 'bg-violet-50 text-violet-700 border-violet-200',
  EXCEPTION: 'bg-rose-50 text-rose-700 border-rose-200',
  HOLD: 'bg-rose-50 text-rose-700 border-rose-200',
};

export function StatusChip({ status, label }: { status: string; label?: string }) {
  const key = (status || '').toUpperCase();
  const cls = STATUS_STYLES[key] || 'bg-slate-100 text-slate-700 border-slate-200';
  return (
    <span
      className={`inline-flex items-center rounded border px-2 py-0.5 text-[11px] font-medium tracking-wide uppercase ${cls}`}
    >
      {label || key.replace(/_/g, ' ')}
    </span>
  );
}

const HRM05_TABS = [
  { href: '/college/payroll-fixation/catalog', label: 'Pay Catalog', icon: Layers },
  { href: '/college/payroll-fixation/fixations', label: 'Fixations', icon: FileSpreadsheet },
  { href: '/college/payroll-fixation/approvals', label: 'Approval Queue', icon: ShieldCheck },
  { href: '/college/payroll-fixation/batches', label: 'Batch Console', icon: Wallet },
];

export function Hrm05DeskShell({
  title,
  description,
  badge = 'HRM-05',
  actions,
  testId,
  children,
}: {
  title: string;
  description: string;
  badge?: string;
  actions?: React.ReactNode;
  testId: string;
  children: React.ReactNode;
}) {
  const pathname = usePathname();
  return (
    <div className="min-h-screen bg-[#F8FAFC] px-4 py-6 sm:px-6 lg:px-8" data-testid={testId}>
      <div className="mx-auto max-w-7xl space-y-6">
        {/* Header */}
        <header className="flex flex-col gap-4 border-b border-slate-200 pb-5 sm:flex-row sm:items-start sm:justify-between">
          <div className="min-w-0 space-y-1">
            <div className="flex flex-wrap items-center gap-2">
              <span className="font-mono text-[11px] font-semibold uppercase tracking-wider text-indigo-600">
                Payroll Fixation Service
              </span>
              <span className="rounded border border-slate-200 bg-white px-2 py-0.5 font-mono text-[10px] font-semibold text-slate-600">
                {badge}
              </span>
            </div>
            <h1 className="text-2xl font-semibold tracking-tight text-slate-900 sm:text-[28px] sm:leading-9">
              {title}
            </h1>
            <p className="max-w-3xl text-sm leading-relaxed text-slate-500">{description}</p>
          </div>
          {actions ? <div className="flex shrink-0 flex-wrap items-center gap-2">{actions}</div> : null}
        </header>

        {/* Sub-Navigation Tabs */}
        <nav aria-label="Payroll Fixation sections" className="overflow-x-auto pb-1">
          <div className="inline-flex min-w-full gap-1 rounded-lg border border-slate-200 bg-white p-1 sm:min-w-0">
            {HRM05_TABS.map((tab) => {
              const active = pathname === tab.href || pathname?.startsWith(tab.href + '/');
              const Icon = tab.icon;
              return (
                <Link
                  key={tab.href}
                  href={tab.href}
                  className={`inline-flex items-center gap-2 whitespace-nowrap rounded-md px-3.5 py-2 text-xs font-medium transition-colors focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-indigo-600 ${
                    active
                      ? 'bg-[#4F46E5] text-white shadow-xs'
                      : 'text-slate-600 hover:bg-slate-50 hover:text-slate-900'
                  }`}
                >
                  <Icon className="h-3.5 w-3.5" aria-hidden="true" />
                  <span>{tab.label}</span>
                </Link>
              );
            })}
          </div>
        </nav>

        {children}
      </div>
    </div>
  );
}

export function KpiCard({
  label,
  value,
  sublabel,
  accent = 'default',
  mono = true,
}: {
  label: string;
  value: React.ReactNode;
  sublabel?: string;
  accent?: 'default' | 'indigo' | 'emerald' | 'amber' | 'rose';
  mono?: boolean;
}) {
  const accentBorder: Record<string, string> = {
    default: 'border-slate-200',
    indigo: 'border-indigo-200',
    emerald: 'border-emerald-200',
    amber: 'border-amber-200',
    rose: 'border-rose-200',
  };
  return (
    <div className={`rounded-lg border bg-white p-4 ${accentBorder[accent]}`}>
      <p className="text-xs font-medium text-slate-500">{label}</p>
      <div className={`mt-1.5 text-xl font-semibold text-slate-900 ${mono ? 'font-mono tabular-nums' : ''}`}>
        {value}
      </div>
      {sublabel ? <p className="mt-1 text-xs text-slate-500">{sublabel}</p> : null}
    </div>
  );
}

export function Hrm05Banner({
  kind,
  message,
  testId,
  onDismiss,
}: {
  kind: 'error' | 'success' | 'info' | 'warning';
  message: string;
  testId?: string;
  onDismiss?: () => void;
}) {
  const styles = {
    error: 'border-rose-200 bg-rose-50 text-rose-800',
    success: 'border-emerald-200 bg-emerald-50 text-emerald-800',
    info: 'border-indigo-200 bg-indigo-50 text-indigo-800',
    warning: 'border-amber-200 bg-amber-50 text-amber-900',
  }[kind];
  const Icon = kind === 'error' ? AlertCircle : kind === 'success' ? CheckCircle2 : ShieldAlert;
  return (
    <div
      role={kind === 'error' ? 'alert' : 'status'}
      aria-live="polite"
      className={`flex items-start justify-between gap-3 rounded-lg border px-4 py-3 text-sm ${styles}`}
      data-testid={testId}
    >
      <div className="flex items-start gap-2.5">
        <Icon className="mt-0.5 h-4 w-4 shrink-0" aria-hidden="true" />
        <span>{message}</span>
      </div>
      {onDismiss ? (
        <button
          type="button"
          onClick={onDismiss}
          className="text-xs font-medium underline hover:opacity-80 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-indigo-600"
        >
          Dismiss
        </button>
      ) : null}
    </div>
  );
}

export function Hrm05LoadingState({ label = 'Loading Payroll Fixation data...' }: { label?: string }) {
  return (
    <div className="space-y-4" data-testid="hrm05-loading-state" aria-busy="true" aria-label={label}>
      <div className="grid grid-cols-1 gap-4 sm:grid-cols-2 lg:grid-cols-4">
        {[0, 1, 2, 3].map((i) => (
          <div key={i} className="h-24 animate-pulse rounded-lg border border-slate-200 bg-white p-4">
            <div className="h-3 w-24 rounded bg-slate-200" />
            <div className="mt-3 h-6 w-32 rounded bg-slate-200" />
          </div>
        ))}
      </div>
      <div className="rounded-lg border border-slate-200 bg-white p-6">
        <div className="h-4 w-48 animate-pulse rounded bg-slate-200" />
        <div className="mt-4 space-y-3">
          {[0, 1, 2].map((i) => (
            <div key={i} className="h-10 animate-pulse rounded bg-slate-100" />
          ))}
        </div>
      </div>
    </div>
  );
}

export function Hrm05EmptyState({
  title,
  description,
  action,
}: {
  title: string;
  description: string;
  action?: React.ReactNode;
}) {
  return (
    <div
      className="flex flex-col items-center justify-center rounded-lg border border-dashed border-slate-300 bg-slate-50/60 px-6 py-10 text-center"
      data-testid="hrm05-empty-state"
    >
      <div className="flex h-10 w-10 items-center justify-center rounded-full bg-white border border-slate-200 text-slate-400">
        <Inbox className="h-5 w-5" aria-hidden="true" />
      </div>
      <h3 className="mt-3 text-sm font-semibold text-slate-900">{title}</h3>
      <p className="mt-1 max-w-md text-xs text-slate-500">{description}</p>
      {action ? <div className="mt-4">{action}</div> : null}
    </div>
  );
}

export function Hrm05PermissionDeniedState({
  detail,
  onRetry,
}: {
  detail?: string;
  onRetry?: () => void;
}) {
  return (
    <div
      className="mx-auto max-w-2xl rounded-lg border border-rose-200 bg-white p-8 text-center"
      data-testid="hrm05-permission-denied"
      role="alert"
    >
      <div className="mx-auto flex h-12 w-12 items-center justify-center rounded-full bg-rose-50 text-rose-600">
        <Lock className="h-6 w-6" aria-hidden="true" />
      </div>
      <h2 className="mt-4 text-lg font-semibold text-slate-900">Access Restricted (RBAC Enforced)</h2>
      <p className="mt-2 text-sm text-slate-600">
        {detail ||
          'Your current role does not hold administrative grants for HRM-05 Payroll Fixation. College Admin (R04) and HOD (R08) have own-record self-service access only.'}
      </p>
      <div className="mt-6 flex flex-wrap items-center justify-center gap-3">
        <Link
          href="/my/compensation"
          className="inline-flex items-center gap-2 rounded-lg bg-[#4F46E5] px-4 py-2 text-sm font-medium text-white hover:bg-indigo-700 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-indigo-600"
        >
          Go to My Compensation
        </Link>
        {onRetry ? (
          <button
            type="button"
            onClick={onRetry}
            className="inline-flex items-center gap-1.5 rounded-lg border border-slate-200 bg-white px-4 py-2 text-sm font-medium text-slate-700 hover:bg-slate-50"
          >
            <RefreshCw className="h-3.5 w-3.5" aria-hidden="true" />
            Retry
          </button>
        ) : null}
      </div>
    </div>
  );
}

export function Hrm05ErrorState({
  message,
  onRetry,
}: {
  message: string;
  onRetry: () => void;
}) {
  return (
    <div
      className="rounded-lg border border-rose-200 bg-rose-50/70 p-6 text-center"
      data-testid="hrm05-error-state"
      role="alert"
    >
      <AlertCircle className="mx-auto h-8 w-8 text-rose-600" aria-hidden="true" />
      <h2 className="mt-3 text-base font-semibold text-rose-900">Unable to load HRM-05 data</h2>
      <p className="mt-1 text-sm text-rose-700">{message}</p>
      <button
        type="button"
        onClick={onRetry}
        className="mt-4 inline-flex items-center gap-1.5 rounded-lg bg-slate-900 px-4 py-2 text-xs font-medium text-white hover:bg-slate-800"
      >
        <RefreshCw className="h-3.5 w-3.5" aria-hidden="true" />
        Retry Request
      </button>
    </div>
  );
}
