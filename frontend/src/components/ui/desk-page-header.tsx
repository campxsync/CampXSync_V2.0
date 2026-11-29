import React from 'react';
import { cn } from '@/lib/utils';

export interface DeskPageHeaderProps {
  eyebrow?: string;
  title: string;
  description?: string;
  badge?: string;
  actions?: React.ReactNode;
  className?: string;
  'data-testid'?: string;
}

/**
 * Shared desk page header matching Stitch desk chrome:
 * eyebrow mono label, bold title, muted description, optional badge/actions.
 */
export function DeskPageHeader({
  eyebrow,
  title,
  description,
  badge,
  actions,
  className,
  'data-testid': testId,
}: DeskPageHeaderProps) {
  return (
    <div
      className={cn('mb-6 flex flex-col gap-4 sm:flex-row sm:items-start sm:justify-between', className)}
      data-testid={testId}
    >
      <div className="min-w-0 space-y-1.5">
        {eyebrow ? (
          <p className="font-mono text-[10px] font-bold uppercase tracking-wider text-slate-400">
            {eyebrow}
          </p>
        ) : null}
        <div className="flex flex-wrap items-center gap-2">
          <h1 className="text-2xl font-bold tracking-tight text-slate-900">{title}</h1>
          {badge ? (
            <span className="rounded border border-slate-200/80 bg-slate-100 px-2 py-0.5 font-mono text-[10px] font-semibold text-slate-600">
              {badge}
            </span>
          ) : null}
        </div>
        {description ? <p className="max-w-2xl text-sm leading-relaxed text-slate-500">{description}</p> : null}
      </div>
      {actions ? <div className="flex shrink-0 flex-wrap items-center gap-2">{actions}</div> : null}
    </div>
  );
}
