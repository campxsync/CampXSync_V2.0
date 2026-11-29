'use client';

import React from 'react';
import { Loader2 } from 'lucide-react';
import { cn } from '@/lib/utils';

export interface ButtonProps extends React.ButtonHTMLAttributes<HTMLButtonElement> {
  variant?: 'primary' | 'secondary' | 'ghost' | 'danger' | 'outline';
  size?: 'sm' | 'md' | 'lg';
  isLoading?: boolean;
}

export const Button = React.forwardRef<HTMLButtonElement, ButtonProps>(
  ({ className, variant = 'primary', size = 'md', isLoading = false, disabled, children, ...props }, ref) => {
    const baseStyles = 'inline-flex items-center justify-center font-medium transition-colors focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-offset-2 disabled:opacity-50 disabled:pointer-events-none select-none';

    const variants = {
      primary:
        'bg-cx-primary text-white hover:bg-cx-primary-strong focus-visible:ring-cx-primary shadow-cx-sm',
      secondary:
        'bg-[#E8F0FE] text-cx-primary hover:bg-[#D0E2FD] focus-visible:ring-cx-primary',
      outline:
        'border border-cx-line bg-cx-surface text-cx-ink hover:bg-cx-canvas focus-visible:ring-cx-primary',
      ghost: 'text-cx-muted hover:text-cx-ink hover:bg-cx-canvas focus-visible:ring-cx-primary',
      danger: 'bg-cx-danger text-white hover:bg-[#B91C1C] focus-visible:ring-cx-danger shadow-cx-sm',
    };

    const sizes = {
      sm: 'h-8 px-3 text-xs rounded-[8px]',
      md: 'h-10 px-4 text-sm rounded-[8px]',
      lg: 'h-12 px-6 text-base rounded-[8px]',
    };

    return (
      <button
        ref={ref}
        suppressHydrationWarning
        disabled={disabled || isLoading}
        className={cn(baseStyles, variants[variant], sizes[size], className)}
        {...props}
      >
        {isLoading && <Loader2 className="mr-2 h-4 w-4 animate-spin" />}
        {children}
      </button>
    );
  }
);

Button.displayName = 'Button';
