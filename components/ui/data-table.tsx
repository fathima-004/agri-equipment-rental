"use client";

import * as React from "react";
import {
  type ColumnDef,
  type SortingState,
  flexRender,
  getCoreRowModel,
  getFilteredRowModel,
  getPaginationRowModel,
  getSortedRowModel,
  useReactTable,
} from "@tanstack/react-table";
import { ArrowUpDown, ChevronLeft, ChevronRight, Search } from "lucide-react";
import { type Locale, t } from "@/lib/i18n";
import { Button } from "./button";
import { Input } from "./input";
import { EmptyState, ErrorState, LoadingState } from "./state-views";
import { cn } from "./cn";

export interface DataTableProps<TData, TValue> {
  columns: ColumnDef<TData, TValue>[];
  data: TData[];
  locale: Locale;
  searchPlaceholder?: string;
  filterSlot?: React.ReactNode;
  loading?: boolean;
  error?: string | null;
  onRetry?: () => void;
  emptyTitle?: string;
  emptyDescription?: string;
  pageSize?: number;
  className?: string;
}

/**
 * Shared shadcn-style DataTable powered by @tanstack/react-table.
 * Includes global search, sorting, pagination, and designed empty/loading/error states.
 */
export function DataTable<TData, TValue>({
  columns,
  data,
  locale,
  searchPlaceholder,
  filterSlot,
  loading = false,
  error = null,
  onRetry,
  emptyTitle,
  emptyDescription,
  pageSize = 10,
  className,
}: DataTableProps<TData, TValue>) {
  const [sorting, setSorting] = React.useState<SortingState>([]);
  const [globalFilter, setGlobalFilter] = React.useState("");

  // eslint-disable-next-line react-hooks/incompatible-library
  const table = useReactTable({
    data,
    columns,
    state: { sorting, globalFilter },
    onSortingChange: setSorting,
    onGlobalFilterChange: setGlobalFilter,
    getCoreRowModel: getCoreRowModel(),
    getSortedRowModel: getSortedRowModel(),
    getFilteredRowModel: getFilteredRowModel(),
    getPaginationRowModel: getPaginationRowModel(),
    initialState: { pagination: { pageSize } },
  });

  if (loading) {
    return <LoadingState locale={locale} className={className} />;
  }

  if (error) {
    return (
      <ErrorState
        locale={locale}
        description={error}
        onRetry={onRetry}
        className={className}
      />
    );
  }

  const filteredCount = table.getFilteredRowModel().rows.length;
  const pageIndex = table.getState().pagination.pageIndex;
  const pageCount = Math.max(1, table.getPageCount());

  return (
    <div className={cn("space-y-3", className)}>
      <div className="flex flex-col gap-2 sm:flex-row sm:items-center sm:justify-between">
        <div className="relative w-full sm:max-w-xs">
          <Search
            className="pointer-events-none absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-[var(--dharti-text-muted)]"
            aria-hidden="true"
          />
          <Input
            value={globalFilter}
            onChange={(e) => setGlobalFilter(e.target.value)}
            placeholder={searchPlaceholder ?? t(locale, "table.searchPlaceholder")}
            className="pl-9"
            aria-label={searchPlaceholder ?? t(locale, "table.searchPlaceholder")}
          />
        </div>
        <div className="flex flex-wrap items-center gap-2">
          {filterSlot}
          <span className="text-xs text-[var(--dharti-text-muted)]">
            {t(locale, "table.rowsCount", { count: filteredCount })}
          </span>
        </div>
      </div>

      {filteredCount === 0 ? (
        <EmptyState
          title={emptyTitle ?? t(locale, "table.noResults")}
          description={emptyDescription ?? t(locale, "table.noResultsHint")}
        />
      ) : (
        <div className="overflow-x-auto rounded-lg border border-[var(--dharti-divider)] bg-[var(--dharti-surface)]">
          <table className="w-full border-collapse text-left text-sm">
            <thead className="border-b border-[var(--dharti-divider)] bg-[var(--dharti-surface-muted)]">
              {table.getHeaderGroups().map((headerGroup) => (
                <tr key={headerGroup.id}>
                  {headerGroup.headers.map((header) => {
                    const canSort = header.column.getCanSort();
                    return (
                      <th
                        key={header.id}
                        scope="col"
                        className="px-4 py-3 text-xs font-semibold uppercase tracking-wide text-[var(--dharti-text-muted)] whitespace-nowrap"
                      >
                        {header.isPlaceholder ? null : canSort ? (
                          <button
                            type="button"
                            onClick={header.column.getToggleSortingHandler()}
                            className="inline-flex items-center gap-1 hover:text-[var(--dharti-text)] cursor-pointer"
                          >
                            {flexRender(
                              header.column.columnDef.header,
                              header.getContext(),
                            )}
                            <ArrowUpDown className="h-3.5 w-3.5" aria-hidden="true" />
                          </button>
                        ) : (
                          flexRender(
                            header.column.columnDef.header,
                            header.getContext(),
                          )
                        )}
                      </th>
                    );
                  })}
                </tr>
              ))}
            </thead>
            <tbody className="divide-y divide-[var(--dharti-divider)]">
              {table.getRowModel().rows.map((row) => (
                <tr
                  key={row.id}
                  className="hover:bg-[var(--dharti-surface-muted)] transition-colors"
                >
                  {row.getVisibleCells().map((cell) => (
                    <td
                      key={cell.id}
                      className="px-4 py-3 text-[var(--dharti-text)] whitespace-nowrap"
                    >
                      {flexRender(cell.column.columnDef.cell, cell.getContext())}
                    </td>
                  ))}
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}

      {pageCount > 1 && (
        <div className="flex items-center justify-between gap-2 pt-1">
          <span className="text-xs text-[var(--dharti-text-muted)]">
            {t(locale, "table.pageOf", { page: pageIndex + 1, total: pageCount })}
          </span>
          <div className="flex items-center gap-2">
            <Button
              variant="outline"
              size="sm"
              onClick={() => table.previousPage()}
              disabled={!table.getCanPreviousPage()}
            >
              <ChevronLeft className="h-4 w-4" aria-hidden="true" />
              {t(locale, "table.previous")}
            </Button>
            <Button
              variant="outline"
              size="sm"
              onClick={() => table.nextPage()}
              disabled={!table.getCanNextPage()}
            >
              {t(locale, "table.next")}
              <ChevronRight className="h-4 w-4" aria-hidden="true" />
            </Button>
          </div>
        </div>
      )}
    </div>
  );
}
