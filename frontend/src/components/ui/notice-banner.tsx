'use client';

import React from 'react';
import { AlertCircle, AlertTriangle, Info, Lock, ShieldOff } from 'lucide-react';
import { cn } from '@/lib/utils';

export type NoticeBannerKind =
  | 'info'
  | 'warning'
  | 'demo'
  | 'withheld'
  | 'access-denied'
  | 'error';

export interface NoticeBannerProps extends React.HTMLAttributes<HTMLDivElement> {
  kind: NoticeBannerKind;
  /** Exact product copy — do not paraphrase safety labels. */
  children: React.ReactNode;
}

const kindConfig: Record<
  NoticeBannerKind,
  { icon: typeof Info; className: string; role: 'status' | 'alert' }
> = {
  info: {
    icon: Info,
    className: 'border-[var(--cx-info)]/30 bg-[var(--info-bg)] text-[var(--cx-ink)]',
    role: 'status',
  },
  warning: {
    icon: AlertTriangle,
    className: 'border-[var(--cx-warn)]/40 bg-[var(--warn-bg)] text-[var(--cx-ink)]',
    role: 'status',
  },
  demo: {
    icon: AlertTriangle,
    className:
      'border-[var(--cx-demo-border)] bg-[var(--cx-demo-bg)] text-[var(--cx-demo-fg)] font-semibold',
    role: 'status',
  },
  withheld: {
    icon: Lock,
    className:
      'border-[var(--cx-withheld-border)] bg-[var(--cx-withheld-bg)] text-[var(--cx-withheld-fg)]',
    role: 'status',
  },
  'access-denied': {
    icon: ShieldOff,
    className: 'border-[var(--cx-danger)]/40 bg-[var(--danger-bg)] text-[var(--cx-danger)]',
    role: 'alert',
  },
  error: {
    icon: AlertCircle,
    className: 'border-[var(--cx-danger)]/40 bg-[var(--danger-bg)] text-[var(--cx-danger)]',
    role: 'alert',
  },
};

/**
 * Shared safety / status banner. Callers must pass verbatim product copy
 * (e.g. "DEMO ONLY", "DEMO values", suppression reasons).
 */
export function NoticeBanner({ kind, children, className, ...props }: NoticeBannerProps) {
  const cfg = kindConfig[kind];
  const Icon = cfg.icon;
  return (
    <div
      role={cfg.role}
      className={cn(
        'flex items-start gap-2 rounded-[8px] border px-3 py-2 text-sm font-label',
        cfg.className,
        className
      )}
      {...props}
    >
      <Icon className="mt-0.5 h-4 w-4 shrink-0" aria-hidden="true" />
      <div className="min-w-0 flex-1">{children}</div>
    </div>
  );
}
