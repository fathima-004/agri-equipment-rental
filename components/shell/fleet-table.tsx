"use client";

import type { ColumnDef } from "@tanstack/react-table";
import { type Locale, t } from "@/lib/i18n";
import { DataTable } from "@/components/ui/data-table";
import { StatusBadge, type StatusKind } from "@/components/ui/status-badge";

export interface FleetRow {
  id: string;
  model: string;
  kind: string;
  engineHours: string;
  nextServiceAt: string;
  status: StatusKind;
}

export function FleetTable({ rows, locale }: { rows: FleetRow[]; locale: Locale }) {
  const columns: ColumnDef<FleetRow>[] = [
    {
      accessorKey: "id",
      header: t(locale, "home.colId"),
      cell: ({ row }) => (
        <span className="font-mono text-xs font-medium">{row.original.id}</span>
      ),
    },
    {
      accessorKey: "model",
      header: t(locale, "home.colModel"),
    },
    {
      accessorKey: "kind",
      header: t(locale, "home.colKind"),
    },
    {
      accessorKey: "engineHours",
      header: t(locale, "home.colHours"),
    },
    {
      accessorKey: "nextServiceAt",
      header: t(locale, "home.colService"),
    },
    {
      id: "status",
      accessorFn: (row) => t(locale, `status.${row.status}`),
      header: t(locale, "home.colStatus"),
      cell: ({ row }) => <StatusBadge status={row.original.status} locale={locale} />,
    },
  ];

  return (
    <DataTable
      columns={columns}
      data={rows}
      locale={locale}
      emptyTitle={t(locale, "home.fleetEmpty")}
      pageSize={8}
    />
  );
}
