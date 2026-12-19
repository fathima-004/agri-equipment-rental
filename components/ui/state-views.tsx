import * as React from "react";
import { AlertCircle, Inbox, Loader2, RefreshCw } from "lucide-react";
import { type Locale, t } from "@/lib/i18n";
import { Button } from "./button";
import { cn } from "./cn";

export function EmptyState({
  title,
  description,
  action,
  className,
}: {
  title: string;
  description?: string;
  action?: React.ReactNode;
  className?: string;
}) {
  return (
    <div
      className={cn(
        "flex flex-col items-center justify-center rounded-lg border border-dashed border-[var(--dharti-divider)] bg-[var(--dharti-surface)] px-6 py-10 text-center",
        className,
      )}
    >
      <div className="mb-3 flex h-11 w-11 items-center justify-center rounded-full bg-[var(--dharti-primary-soft)] text-[var(--dharti-primary)]">
        <Inbox className="h-5 w-5" aria-hidden="true" />
      </div>
      <p className="text-base font-semibold text-[var(--dharti-text)]">{title}</p>
      {description && (
        <p className="mt-1 max-w-sm text-sm text-[var(--dharti-text-muted)]">{description}</p>
      )}
      {action && <div className="mt-4">{action}</div>}
    </div>
  );
}

export function LoadingState({
  locale,
  label,
  rows = 4,
  className,
}: {
  locale: Locale;
  label?: string;
  rows?: number;
  className?: string;
}) {
  return (
    <div
      role="status"
      aria-live="polite"
      className={cn(
        "rounded-lg border border-[var(--dharti-divider)] bg-[var(--dharti-surface)] p-4",
        className,
      )}
    >
      <div className="mb-4 flex items-center gap-2 text-sm text-[var(--dharti-text-muted)]">
        <Loader2 className="h-4 w-4 animate-spin text-[var(--dharti-primary)]" aria-hidden="true" />
        <span>{label ?? t(locale, "table.loading")}</span>
      </div>
      <div className="space-y-3">
        {Array.from({ length: rows }).map((_, i) => (
          <div
            key={i}
            className="h-9 w-full animate-pulse rounded bg-[var(--dharti-surface-muted)]"
          />
        ))}
      </div>
    </div>
  );
}

export function ErrorState({
  locale,
  title,
  description,
  onRetry,
  className,
}: {
  locale: Locale;
  title?: string;
  description?: string;
  onRetry?: () => void;
  className?: string;
}) {
  return (
    <div
      role="alert"
      className={cn(
        "flex flex-col items-center justify-center rounded-lg border border-[var(--dharti-status-overdue-bg)] bg-[var(--dharti-surface)] px-6 py-8 text-center",
        className,
      )}
    >
      <div className="mb-3 flex h-11 w-11 items-center justify-center rounded-full bg-[var(--dharti-status-overdue-bg)] text-[var(--dharti-status-overdue-fg)]">
        <AlertCircle className="h-5 w-5" aria-hidden="true" />
      </div>
      <p className="text-base font-semibold text-[var(--dharti-text)]">
        {title ?? t(locale, "table.errorTitle")}
      </p>
      <p className="mt-1 max-w-sm text-sm text-[var(--dharti-text-muted)]">
        {description ?? t(locale, "table.errorHint")}
      </p>
      {onRetry && (
        <Button variant="outline" size="sm" onClick={onRetry} className="mt-4">
          <RefreshCw className="h-4 w-4" aria-hidden="true" />
          {t(locale, "table.retry")}
        </Button>
      )}
    </div>
  );
}
