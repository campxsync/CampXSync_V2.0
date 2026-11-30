import React from 'react';
import { cn } from '@/lib/utils';

export type LifecycleState =
  | 'DRAFT'
  | 'OPEN'
  | 'SUBMITTED'
  | 'CLOSED'
  | 'CORRECTED'
  | 'LOCKED'
  | 'CANCELLED'
  | 'ONBOARDING'
  | 'ACTIVE'
  | 'SUSPENDED'
  | 'OFFBOARDED'
  | 'INACTIVE'
  | 'ARCHIVED'
  | 'PENDING'
  | 'APPROVED'
  | 'REJECTED';

export interface BadgeProps extends React.HTMLAttributes<HTMLSpanElement> {
  status?: LifecycleState | string;
  label?: string;
  variant?: 'default' | 'role' | 'outline';
  roleType?: 'platform' | 'college' | 'registrar' | 'faculty' | 'student';
}

export function Badge({
  className,
  status,
  label,
  variant = 'default',
  roleType,
  children,
  ...props
}: BadgeProps) {
  const normStatus = (status || '').toUpperCase() as LifecycleState;

  // Lifecycle state colors matching Section 5 with WCAG AA compliant contrast (>= 4.5:1)
  const statusStyles: Record<string, string> = {
    DRAFT: 'border-cx-line bg-[var(--cx-withheld-bg)] text-[var(--cx-withheld-fg)]',
    OPEN: 'border-[color:var(--cx-info)]/25 bg-[var(--info-bg)] text-[var(--cx-info)]',
    SUBMITTED: 'border-[color:var(--cx-success)]/25 bg-[var(--success-bg)] text-[var(--cx-success)]',
    CLOSED: 'border-[color:var(--cx-success)]/25 bg-[var(--success-bg)] text-[var(--cx-success)]',
    CORRECTED: 'border-[color:var(--cx-warn)]/25 bg-[var(--warn-bg)] text-[var(--cx-warn)]',
    LOCKED: 'border-[color:var(--cx-withheld-border)] bg-[var(--cx-withheld-bg)] text-[var(--cx-withheld-fg)]',
    CANCELLED: 'border-[color:var(--cx-danger)]/25 bg-[var(--danger-bg)] text-[var(--cx-danger)]',
    ONBOARDING: 'border-[color:var(--cx-warn)]/25 bg-[var(--warn-bg)] text-[var(--cx-warn)]',
    ACTIVE: 'border-[color:var(--cx-success)]/25 bg-[var(--success-bg)] text-[var(--cx-success)]',
    SUSPENDED: 'border-[color:var(--cx-danger)]/25 bg-[var(--danger-bg)] text-[var(--cx-danger)]',
    OFFBOARDED: 'border-cx-line bg-[var(--cx-withheld-bg)] text-[var(--cx-withheld-fg)]',
    INACTIVE: 'border-cx-line bg-[var(--cx-withheld-bg)] text-[var(--cx-withheld-fg)]',
    ARCHIVED: 'border-cx-line bg-[var(--cx-withheld-bg)] text-[var(--cx-withheld-fg)]',
    PENDING: 'border-[color:var(--cx-warn)]/25 bg-[var(--warn-bg)] text-[var(--cx-warn)]',
    APPROVED: 'border-[color:var(--cx-success)]/25 bg-[var(--success-bg)] text-[var(--cx-success)]',
    REJECTED: 'border-[color:var(--cx-danger)]/25 bg-[var(--danger-bg)] text-[var(--cx-danger)]',
  };

  const roleStyles = {
    platform: 'bg-[#0B1F3A] text-white border-transparent',
    college: 'bg-[#1D4ED8] text-white border-transparent',
    registrar: 'bg-[#4338CA] text-white border-transparent',
    faculty: 'bg-[#0F766E] text-white border-transparent',
    student: 'bg-[#475569] text-white border-transparent',
  };

  const computedStyle =
    variant === 'role' && roleType
      ? roleStyles[roleType]
      : normStatus && statusStyles[normStatus]
      ? statusStyles[normStatus]
      : 'bg-cx-canvas text-cx-ink border-cx-line';

  return (
    <span
      className={cn(
        'inline-flex items-center px-2 py-0.5 rounded-[6px] text-xs font-semibold border tracking-wide uppercase',
        computedStyle,
        className
      )}
      {...props}
    >
      {children || label || status}
    </span>
  );
}
