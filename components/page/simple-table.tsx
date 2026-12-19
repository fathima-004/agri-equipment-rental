import type { ReactNode } from "react";
import { EmptyState } from "@/components/ui/state-views";

export function SimpleTable({ head, rows, empty }: { head: string[]; rows: ReactNode[][]; empty: string }) {
  if (rows.length === 0) return <EmptyState title={empty} />;
  return (
    <div className="overflow-x-auto rounded-lg border border-[var(--dharti-divider)] bg-[var(--dharti-surface)]">
      <table className="w-full text-sm">
        <thead className="bg-[var(--dharti-primary-soft)] text-left text-xs uppercase tracking-wide text-[var(--dharti-text-muted)]">
          <tr>{head.map((h) => <th key={h} className="px-3 py-2 font-semibold whitespace-nowrap">{h}</th>)}</tr>
        </thead>
        <tbody>
          {rows.map((cells, i) => (
            <tr key={i} className="border-t border-[var(--dharti-divider)]">
              {cells.map((c, j) => <td key={j} className="px-3 py-2 align-top">{c}</td>)}
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  );
}

export function Stat({ label, value, hint, href }: { label: string; value: ReactNode; hint?: string; href?: string }) {
  const body = (
    <div className="rounded-lg border border-[var(--dharti-divider)] bg-[var(--dharti-surface)] p-4 shadow-xs hover:border-[var(--dharti-accent)]">
      <p className="text-xs font-semibold uppercase tracking-wide text-[var(--dharti-text-muted)]">{label}</p>
      <p className="mt-1 text-2xl font-semibold text-[var(--dharti-text)]">{value}</p>
      {hint && <p className="mt-1 text-xs text-[var(--dharti-text-muted)]">{hint}</p>}
    </div>
  );
  return href ? <a href={href}>{body}</a> : body;
}

export const rupees = (paise: bigint | number | null | undefined) =>
  paise == null ? "—" : "₹" + (Number(paise) / 100).toLocaleString("en-IN", { maximumFractionDigits: 0 });

export const ist = (d: Date | null | undefined) =>
  d ? new Date(+d + 19800000).toISOString().slice(0, 16).replace("T", " ") : "—";
