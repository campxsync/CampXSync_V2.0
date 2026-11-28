'use client';

import React from 'react';
import { cn } from '@/lib/utils';

export interface InputProps extends React.InputHTMLAttributes<HTMLInputElement> {
  label?: string;
  hint?: string;
  error?: string;
}

export const Input = React.forwardRef<HTMLInputElement, InputProps>(
  ({ className, type = 'text', label, hint, error, id, ...props }, ref) => {
    const inputId = id || (label ? label.toLowerCase().replace(/\s+/g, '-') : undefined);

    return (
      <div className="w-full flex flex-col gap-1.5 text-left">
        {label && (
          <label htmlFor={inputId} className="font-label text-xs font-semibold tracking-wide text-cx-ink">
            {label}
          </label>
        )}
        <input
          id={inputId}
          type={type}
          ref={ref}
          suppressHydrationWarning
          className={cn(
            'flex h-10 w-full rounded-[8px] border bg-cx-surface px-3 py-2 text-sm text-cx-ink placeholder:text-cx-muted',
            'transition-colors duration-150',
            'focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-offset-1',
            error
              ? 'border-cx-danger focus-visible:ring-cx-danger'
              : 'border-cx-line focus-visible:border-cx-primary focus-visible:ring-cx-primary',
            'disabled:cursor-not-allowed disabled:opacity-50',
            className
          )}
          {...props}
        />
        {hint && !error && (
          <span className="text-xs text-cx-muted">{hint}</span>
        )}
        {error && (
          <span className="flex items-center gap-1 text-xs font-medium text-cx-danger">
            {error}
          </span>
        )}
      </div>
    );
  }
);

Input.displayName = 'Input';
