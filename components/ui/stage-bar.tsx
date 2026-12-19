import { Check } from "lucide-react";
import { type Locale, t } from "@/lib/i18n";
import { cn } from "./cn";

export const BOOKING_STAGES = [
  "REQUESTED",
  "CONFIRMED",
  "ACTIVE",
  "COMPLETED",
  "BILLED",
  "PAID",
] as const;

export type BookingStage = (typeof BOOKING_STAGES)[number];

/** Horizontal record stage bar showing completed, current, and upcoming stages. */
export function StageBar({
  current,
  stages = BOOKING_STAGES,
  locale,
  className,
}: {
  current: string;
  stages?: readonly string[];
  locale: Locale;
  className?: string;
}) {
  const activeIdx = stages.indexOf(current);

  return (
    <ol
      aria-label="Record stages"
      className={cn(
        "flex items-center gap-1 overflow-x-auto rounded-lg border border-[var(--dharti-divider)] bg-[var(--dharti-surface)] p-2",
        className,
      )}
    >
      {stages.map((stage, idx) => {
        const isDone = activeIdx > idx;
        const isCurrent = activeIdx === idx;
        return (
          <li key={stage} className="flex items-center gap-1 shrink-0">
            <span
              aria-current={isCurrent ? "step" : undefined}
              className={cn(
                "inline-flex items-center gap-1.5 rounded-md px-3 py-1.5 text-xs font-medium",
                isCurrent && "bg-[var(--dharti-primary)] text-white",
                isDone &&
                  "bg-[var(--dharti-status-done-bg)] text-[var(--dharti-status-done-fg)]",
                !isCurrent &&
                  !isDone &&
                  "bg-[var(--dharti-surface-muted)] text-[var(--dharti-text-muted)]",
              )}
            >
              {isDone && <Check className="h-3.5 w-3.5" aria-hidden="true" />}
              {t(locale, `stages.${stage}`)}
            </span>
          </li>
        );
      })}
    </ol>
  );
}
