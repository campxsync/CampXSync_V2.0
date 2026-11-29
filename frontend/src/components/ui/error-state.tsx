import React from 'react';
import { AlertTriangle, RefreshCw } from 'lucide-react';
import { Button } from './button';
import { cn } from '@/lib/utils';

export interface ErrorStateProps {
  title?: string;
  message: string;
  onRetry?: () => void;
  className?: string;
}

export function ErrorState({
  title = 'Something went wrong',
  message,
  onRetry,
  className,
}: ErrorStateProps) {
  return (
    <div
      className={cn(
        'flex min-h-[200px] flex-col items-center justify-center rounded-card border border-[var(--cx-danger)]/30 bg-[var(--danger-bg)]/40 p-6 text-center',
        className
      )}
    >
      <div className="flex h-10 w-10 items-center justify-center rounded-full bg-[var(--danger-bg)] text-cx-danger">
        <AlertTriangle className="h-5 w-5" />
      </div>
      <h3 className="mt-3 font-label text-sm font-semibold text-cx-danger">{title}</h3>
      <p className="mt-1 max-w-md text-xs text-cx-muted">{message}</p>
      {onRetry && (
        <Button
          variant="outline"
          size="sm"
          onClick={onRetry}
          className="mt-4 border-[var(--cx-danger)]/40 text-cx-danger hover:bg-[var(--danger-bg)]"
        >
          <RefreshCw className="mr-1.5 h-3.5 w-3.5" />
          Try Again
        </Button>
      )}
    </div>
  );
}
