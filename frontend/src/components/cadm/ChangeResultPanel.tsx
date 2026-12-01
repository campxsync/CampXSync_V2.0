'use client';

import { AlertCircle, CheckCircle2, HelpCircle, RefreshCw, ShieldAlert, X } from 'lucide-react';

export type SaveOutcome =
  | 'saved'
  | 'blocked'
  | 'validation'
  | 'conflict'
  | 'technical'
  | 'unknown';

export type SaveResult = {
  outcome?: SaveOutcome | string;
  field?: string | null;
  newValue?: string | null;
  previousValue?: string | null;
  currentVersion?: number | null;
  auditReference?: string | null;
  code?: string | null;
  message?: string | null;
  detail?: string | null;
  saved?: boolean;
  delegationOutcome?: string | null;
  /** US-033 — server request reference (no secrets). */
  requestReference?: string | null;
  nextStep?: string | null;
  action?: string | null;
};

const UNKNOWN_MESSAGE = 'The result could not be confirmed';

const TONE: Record<
  SaveOutcome,
  { title: string; border: string; bg: string; icon: typeof CheckCircle2; testId: string }
> = {
  saved: {
    title: 'Confirmed success',
    border: 'border-emerald-300',
    bg: 'bg-emerald-50',
    icon: CheckCircle2,
    testId: 'cadm01-s06-saved',
  },
  blocked: {
    title: 'Blocked by authority',
    border: 'border-amber-300',
    bg: 'bg-amber-50',
    icon: ShieldAlert,
    testId: 'cadm01-s06-blocked',
  },
  validation: {
    title: 'Validation error',
    border: 'border-rose-300',
    bg: 'bg-rose-50',
    icon: AlertCircle,
    testId: 'cadm01-s06-validation',
  },
  conflict: {
    title: 'Conflict / stale version',
    border: 'border-amber-400',
    bg: 'bg-amber-50',
    icon: RefreshCw,
    testId: 'cadm01-s06-conflict',
  },
  technical: {
    title: 'Technical failure',
    border: 'border-rose-400',
    bg: 'bg-rose-50',
    icon: AlertCircle,
    testId: 'cadm01-s06-technical',
  },
  unknown: {
    title: 'Outcome unknown',
    border: 'border-slate-400',
    bg: 'bg-slate-50',
    icon: HelpCircle,
    testId: 'cadm01-s06-unknown',
  },
};

function normalize(outcome?: string | null): SaveOutcome {
  const o = (outcome || '').toLowerCase();
  if (o === 'saved') return 'saved';
  if (o === 'blocked') return 'blocked';
  if (o === 'validation') return 'validation';
  if (o === 'conflict') return 'conflict';
  if (o === 'unknown' || o === 'unconfirmed' || o === 'outcome_unknown') return 'unknown';
  return 'technical';
}

/** S07 Change Result panel — no pre-save review/approval step (US-027). */
export function ChangeResultPanel({
  result,
  onDismiss,
  onReload,
  onRetry,
}: {
  result: SaveResult;
  onDismiss: () => void;
  onReload?: () => void;
  onRetry?: () => void;
}) {
  const key = normalize(result.outcome);
  const tone = TONE[key];
  const Icon = tone.icon;
  const rawMessage = result.message || result.detail || '';
  const message =
    key === 'unknown'
      ? UNKNOWN_MESSAGE
      : rawMessage || (key === 'technical' ? UNKNOWN_MESSAGE : 'Save outcome recorded.');

  return (
    <section
      className={`mb-4 overflow-hidden rounded-lg border ${tone.border} ${tone.bg}`}
      data-testid="cadm01-s06-result"
      data-outcome={key}
      id="cadm01-s06"
    >
      <div className="flex items-start justify-between gap-3 border-l-4 border-current px-4 py-3" data-testid={tone.testId}>
        <div className="flex min-w-0 flex-1 items-start gap-3">
          <Icon className="mt-0.5 h-5 w-5 shrink-0 text-cx-ink" />
          <div className="min-w-0 space-y-1">
            <p className="font-mono text-[10px] font-bold uppercase tracking-[0.16em] text-cx-muted">
              S07 Change Result · no approval step
            </p>
            <h3 className="font-display text-base font-semibold text-cx-ink">{tone.title}</h3>
            <p className="text-sm text-cx-ink" data-testid="cadm01-s06-message">
              {message}
            </p>
            <dl className="mt-2 grid gap-1 text-xs text-cx-muted sm:grid-cols-2">
              <div>
                Field: <span className="font-mono text-cx-ink">{result.field || '—'}</span>
              </div>
              {key === 'saved' && (
                <div>
                  New value:{' '}
                  <span className="font-mono text-cx-ink" data-testid="cadm01-s06-new-value">
                    {String(result.newValue ?? '—')}
                  </span>
                </div>
              )}
              {result.previousValue != null && key !== 'saved' && (
                <div>
                  Previous value unchanged:{' '}
                  <span className="font-mono text-cx-ink">{String(result.previousValue)}</span>
                </div>
              )}
              {result.auditReference && (
                <div className="sm:col-span-2">
                  History reference:{' '}
                  <span className="font-mono text-cx-ink" data-testid="cadm01-s06-audit-ref">
                    {result.auditReference}
                  </span>
                </div>
              )}
              {result.currentVersion != null && (
                <div>
                  Version: <span className="font-mono text-cx-ink">{String(result.currentVersion)}</span>
                </div>
              )}
              {result.code && (
                <div>
                  Code: <span className="font-mono text-cx-ink">{result.code}</span>
                </div>
              )}
              {result.action ? (
                <div>
                  Action: <span className="font-mono text-cx-ink">{result.action}</span>
                </div>
              ) : null}
              {result.nextStep ? (
                <div className="sm:col-span-2" data-testid="cadm02-error-next-step">
                  Next: <span className="text-cx-ink">{result.nextStep}</span>
                </div>
              ) : null}
              {result.requestReference ? (
                <div className="sm:col-span-2" data-testid="cadm02-error-request-ref">
                  Request reference:{' '}
                  <span className="font-mono text-cx-ink">{result.requestReference}</span>
                </div>
              ) : null}
            </dl>
          </div>
        </div>
        <div className="flex shrink-0 items-center gap-2">
          {(key === 'conflict' || key === 'technical' || key === 'unknown' || key === 'blocked') &&
            onReload && (
            <button
              type="button"
              className="rounded border border-cx-line bg-white px-3 py-1.5 text-xs font-medium text-cx-ink"
              onClick={onReload}
              data-testid="cadm01-s06-reload"
            >
              Reload
            </button>
          )}
          {key === 'unknown' && onRetry && (
            <button
              type="button"
              className="rounded border border-cx-line bg-white px-3 py-1.5 text-xs font-medium text-cx-ink"
              onClick={onRetry}
              data-testid="cadm01-s06-retry"
            >
              Retry
            </button>
          )}
          <button
            type="button"
            className="rounded border border-cx-line bg-white p-1.5 text-cx-muted hover:text-cx-ink"
            onClick={onDismiss}
            aria-label="Dismiss"
            data-testid="cadm01-s06-dismiss"
          >
            <X className="h-4 w-4" />
          </button>
        </div>
      </div>
    </section>
  );
}
