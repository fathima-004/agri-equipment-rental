import {
  AlertTriangle,
  CheckCircle2,
  Clock,
  Info,
  ShieldAlert,
  XCircle,
} from "lucide-react";
import { type Locale, t } from "@/lib/i18n";
import { cn } from "./cn";

export type StatusKind =
  | "done"
  | "due"
  | "overdue"
  | "failed"
  | "active"
  | "requested"
  | "confirmed"
  | "quarantined"
  | "available"
  | "cancelled";

const styleMap: Record<StatusKind, { bg: string; fg: string; Icon: typeof Info }> = {
  done: {
    bg: "bg-[var(--dharti-status-done-bg)]",
    fg: "text-[var(--dharti-status-done-fg)]",
    Icon: CheckCircle2,
  },
  available: {
    bg: "bg-[var(--dharti-status-done-bg)]",
    fg: "text-[var(--dharti-status-done-fg)]",
    Icon: CheckCircle2,
  },
  due: {
    bg: "bg-[var(--dharti-status-due-bg)]",
    fg: "text-[var(--dharti-status-due-fg)]",
    Icon: Clock,
  },
  requested: {
    bg: "bg-[var(--dharti-status-due-bg)]",
    fg: "text-[var(--dharti-status-due-fg)]",
    Icon: Clock,
  },
  overdue: {
    bg: "bg-[var(--dharti-status-overdue-bg)]",
    fg: "text-[var(--dharti-status-overdue-fg)]",
    Icon: AlertTriangle,
  },
  quarantined: {
    bg: "bg-[var(--dharti-status-overdue-bg)]",
    fg: "text-[var(--dharti-status-overdue-fg)]",
    Icon: ShieldAlert,
  },
  failed: {
    bg: "bg-[var(--dharti-status-failed-bg)]",
    fg: "text-[var(--dharti-status-failed-fg)]",
    Icon: XCircle,
  },
  cancelled: {
    bg: "bg-[var(--dharti-status-failed-bg)]",
    fg: "text-[var(--dharti-status-failed-fg)]",
    Icon: XCircle,
  },
  active: {
    bg: "bg-[var(--dharti-status-info-bg)]",
    fg: "text-[var(--dharti-status-info-fg)]",
    Icon: Info,
  },
  confirmed: {
    bg: "bg-[var(--dharti-status-info-bg)]",
    fg: "text-[var(--dharti-status-info-fg)]",
    Icon: CheckCircle2,
  },
};

/** Status pill that always pairs colour with an icon and localized label. */
export function StatusBadge({
  status,
  locale,
  label,
  className,
}: {
  status: StatusKind;
  locale: Locale;
  label?: string;
  className?: string;
}) {
  const { bg, fg, Icon } = styleMap[status];
  return (
    <span
      className={cn(
        "inline-flex items-center gap-1.5 rounded-full px-2.5 py-0.5 text-xs font-medium whitespace-nowrap",
        bg,
        fg,
        className,
      )}
    >
      <Icon className="h-3.5 w-3.5 shrink-0" aria-hidden="true" />
      <span>{label ?? t(locale, `status.${status}`)}</span>
    </span>
  );
}
