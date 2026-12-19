"use client";

import { useMemo, useState, useTransition } from "react";
import Link from "next/link";
import { useRouter } from "next/navigation";
import type { ColumnDef } from "@tanstack/react-table";
import { ArrowRight, Check, SkipForward } from "lucide-react";
import { resolveWaitlistOfferAction } from "@/app/(counter)/counter/actions";
import { Button } from "@/components/ui/button";
import { DataTable } from "@/components/ui/data-table";
import { StatusBadge, type StatusKind } from "@/components/ui/status-badge";
import { formatIST, formatRupeesFromPaise, type Locale, t } from "@/lib/i18n";

export interface CheckoutRow {
  bookingId: string;
  token: string;
  farmerName: string;
  village: string;
  assetId: string;
  assetModel: string;
  startAtIso: string;
  depositPaise: string;
  status: string;
}

export interface ReturnRow {
  bookingId: string;
  rentalId: string;
  token: string;
  farmerName: string;
  village: string;
  assetId: string;
  assetModel: string;
  dueAtIso: string;
  returnedAtIso: string | null;
  status: StatusKind;
}

export interface OfferRow {
  offerId: number;
  bookingId: string;
  token: string;
  farmerName: string;
  village: string;
  assetId: string;
  expiresAtIso: string;
}

export function CheckoutQueueTable({
  rows,
  locale,
}: {
  rows: CheckoutRow[];
  locale: Locale;
}) {
  const columns = useMemo<ColumnDef<CheckoutRow>[]>(
    () => [
      {
        accessorKey: "token",
        header: t(locale, "counter.colToken"),
        cell: ({ row }) => (
          <span className="font-mono text-xs font-semibold text-dharti-primary">
            {row.original.token}
          </span>
        ),
      },
      { accessorKey: "farmerName", header: t(locale, "counter.colFarmer") },
      { accessorKey: "village", header: t(locale, "counter.colVillage") },
      {
        id: "asset",
        accessorFn: (r) => `${r.assetId} ${r.assetModel}`,
        header: t(locale, "counter.colAsset"),
        cell: ({ row }) => (
          <div>
            <div className="font-medium text-dharti-text">{row.original.assetModel}</div>
            <div className="font-mono text-xs text-dharti-text-muted">{row.original.assetId}</div>
          </div>
        ),
      },
      {
        accessorKey: "startAtIso",
        header: t(locale, "counter.colWindow"),
        cell: ({ row }) => (
          <span className="text-xs text-dharti-text-muted">
            {formatIST(new Date(row.original.startAtIso), locale)}
          </span>
        ),
      },
      {
        id: "deposit",
        header: t(locale, "counter.depositLabel"),
        cell: ({ row }) => (
          <span className="tabular-nums font-medium">
            {formatRupeesFromPaise(BigInt(row.original.depositPaise))}
          </span>
        ),
      },
      {
        id: "action",
        header: t(locale, "counter.colAction"),
        cell: ({ row }) => (
          <Link
            href={`/counter/checkout/${row.original.bookingId}`}
            className="inline-flex min-h-[36px] items-center gap-1.5 rounded-md bg-dharti-primary px-3 py-1.5 text-xs font-medium text-white hover:bg-dharti-primary-hover"
          >
            {t(locale, "counter.startCheckout")}
            <ArrowRight className="h-3.5 w-3.5" aria-hidden="true" />
          </Link>
        ),
      },
    ],
    [locale],
  );

  return (
    <DataTable
      columns={columns}
      data={rows}
      locale={locale}
      emptyTitle={t(locale, "counter.noCheckouts")}
      emptyDescription={t(locale, "counter.noCheckoutsHint")}
    />
  );
}

export function ReturnQueueTable({
  rows,
  locale,
}: {
  rows: ReturnRow[];
  locale: Locale;
}) {
  const columns = useMemo<ColumnDef<ReturnRow>[]>(
    () => [
      {
        accessorKey: "token",
        header: t(locale, "counter.colToken"),
        cell: ({ row }) => (
          <span className="font-mono text-xs font-semibold text-dharti-primary">
            {row.original.token}
          </span>
        ),
      },
      { accessorKey: "farmerName", header: t(locale, "counter.colFarmer") },
      {
        id: "asset",
        accessorFn: (r) => `${r.assetId} ${r.assetModel}`,
        header: t(locale, "counter.colAsset"),
        cell: ({ row }) => (
          <div>
            <div className="font-medium text-dharti-text">{row.original.assetModel}</div>
            <div className="font-mono text-xs text-dharti-text-muted">{row.original.assetId}</div>
          </div>
        ),
      },
      {
        accessorKey: "dueAtIso",
        header: t(locale, "counter.colDue"),
        cell: ({ row }) => (
          <span className="text-xs text-dharti-text-muted">
            {formatIST(new Date(row.original.dueAtIso), locale)}
          </span>
        ),
      },
      {
        id: "status",
        accessorFn: (r) => t(locale, `status.${r.status}`),
        header: t(locale, "home.colStatus"),
        cell: ({ row }) => <StatusBadge status={row.original.status} locale={locale} />,
      },
      {
        id: "action",
        header: t(locale, "counter.colAction"),
        cell: ({ row }) => (
          <div className="flex flex-wrap items-center gap-2">
            <Link
              href={`/counter/return/${row.original.bookingId}`}
              className="inline-flex min-h-[36px] items-center gap-1.5 rounded-md bg-dharti-accent px-3 py-1.5 text-xs font-medium text-white hover:bg-dharti-accent-hover"
            >
              {t(locale, "counter.startReturn")}
              <ArrowRight className="h-3.5 w-3.5" aria-hidden="true" />
            </Link>
            {row.original.returnedAtIso && (
              <Link
                href={`/counter/inspect/${row.original.bookingId}`}
                className="inline-flex min-h-[36px] items-center gap-1 rounded-md border border-dharti-divider bg-white px-2.5 py-1.5 text-xs font-medium text-dharti-text hover:bg-dharti-surface-muted"
              >
                {t(locale, "counter.inspectAction")}
              </Link>
            )}
          </div>
        ),
      },
    ],
    [locale],
  );

  return (
    <DataTable
      columns={columns}
      data={rows}
      locale={locale}
      emptyTitle={t(locale, "counter.noReturns")}
      emptyDescription={t(locale, "counter.noReturnsHint")}
    />
  );
}

export function WaitlistOffersTable({
  rows,
  locale,
}: {
  rows: OfferRow[];
  locale: Locale;
}) {
  const router = useRouter();
  const [isPending, startTransition] = useTransition();
  const [error, setError] = useState<string | null>(null);

  function handleDecision(row: OfferRow, decision: "ACCEPT" | "SKIP") {
    setError(null);
    startTransition(async () => {
      const res = await resolveWaitlistOfferAction({
        bookingId: row.bookingId,
        offerId: row.offerId,
        decision,
        days: 1,
      });
      if (!res.ok) {
        setError(res.error ?? t(locale, "errors.unknown"));
        return;
      }
      router.refresh();
    });
  }

  const columns = useMemo<ColumnDef<OfferRow>[]>(
    () => [
      {
        accessorKey: "token",
        header: t(locale, "counter.colToken"),
        cell: ({ row }) => (
          <span className="font-mono text-xs font-semibold text-dharti-primary">
            {row.original.token}
          </span>
        ),
      },
      { accessorKey: "farmerName", header: t(locale, "counter.colFarmer") },
      { accessorKey: "village", header: t(locale, "counter.colVillage") },
      { accessorKey: "assetId", header: t(locale, "counter.colAsset") },
      {
        accessorKey: "expiresAtIso",
        header: t(locale, "counter.colExpires"),
        cell: ({ row }) => (
          <span className="text-xs text-dharti-text-muted">
            {formatIST(new Date(row.original.expiresAtIso), locale)}
          </span>
        ),
      },
      {
        id: "action",
        header: t(locale, "counter.colAction"),
        cell: ({ row }) => (
          <div className="flex flex-wrap items-center gap-2">
            <Button
              type="button"
              size="sm"
              variant="secondary"
              disabled={isPending}
              onClick={() => handleDecision(row.original, "ACCEPT")}
            >
              <Check className="h-3.5 w-3.5" aria-hidden="true" />
              {t(locale, "counter.acceptOffer")}
            </Button>
            <Button
              type="button"
              size="sm"
              variant="outline"
              disabled={isPending}
              onClick={() => handleDecision(row.original, "SKIP")}
            >
              <SkipForward className="h-3.5 w-3.5" aria-hidden="true" />
              {t(locale, "counter.skipOffer")}
            </Button>
          </div>
        ),
      },
    ],
    // eslint-disable-next-line react-hooks/exhaustive-deps
    [locale, isPending],
  );

  return (
    <div className="space-y-2">
      {error && (
        <p role="alert" className="rounded-md bg-red-50 px-3 py-2 text-xs text-red-700">
          {error}
        </p>
      )}
      <DataTable
        columns={columns}
        data={rows}
        locale={locale}
        emptyTitle={t(locale, "counter.noOffers")}
        emptyDescription={t(locale, "counter.noOffersHint")}
      />
    </div>
  );
}
