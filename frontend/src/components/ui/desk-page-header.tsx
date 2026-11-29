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
  titleTestId?: string;
}

/** Stitch-aligned glass panel surface for desk page content (not app shell). */
export const deskGlassPanelClass =
  'rounded-2xl border border-cx-line/90 bg-cx-surface/95 shadow-sm backdrop-blur-sm';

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
  titleTestId,
}: DeskPageHeaderProps) {
  return (
    <div
      className={cn('mb-6 flex flex-col gap-4 sm:flex-row sm:items-start sm:justify-between', className)}
      data-testid={testId}
    >
      <div className="min-w-0 space-y-1.5">
        {eyebrow ? (
          <p className="font-mono text-[10px] font-bold uppercase tracking-wider text-cx-muted">
            {eyebrow}
          </p>
        ) : null}
        <div className="flex flex-wrap items-center gap-2">
          <h1
            className="font-display text-2xl font-bold tracking-tight text-cx-ink"
            data-testid={titleTestId}
          >
            {title}
          </h1>
          {badge ? (
            <span className="rounded border border-cx-line/80 bg-cx-canvas px-2 py-0.5 font-mono text-[10px] font-semibold text-cx-muted">
              {badge}
            </span>
          ) : null}
        </div>
        {description ? <p className="max-w-2xl text-sm leading-relaxed text-cx-muted">{description}</p> : null}
      </div>
      {actions ? <div className="flex shrink-0 flex-wrap items-center gap-2">{actions}</div> : null}
    </div>
  );
}
