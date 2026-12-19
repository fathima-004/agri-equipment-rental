import { Suspense } from "react";
import Link from "next/link";
import { redirect } from "next/navigation";
import { connection } from "next/server";
import { QrCode } from "lucide-react";
import { signOutAction } from "@/app/(auth)/login/actions";
import {
  CheckoutQueueTable,
  type CheckoutRow,
  type OfferRow,
  ReturnQueueTable,
  type ReturnRow,
  WaitlistOffersTable,
} from "@/components/counter/counter-tables";
import { AppShell } from "@/components/shell/app-shell";
import { Card, CardContent, CardHeader, CardTitle } from "@/components/ui/card";
import { LoadingState } from "@/components/ui/state-views";
import { getSession, roleHomePath } from "@/lib/auth/session";
import { now } from "@/lib/clock";
import { db } from "@/lib/db";
import { formatIST, t } from "@/lib/i18n";
import { getLocale } from "@/lib/i18n/server";

function depositFromTerms(terms: unknown): string {
  if (terms && typeof terms === "object" && "deposit" in terms) {
    const val = (terms as { deposit?: unknown }).deposit;
    if (typeof val === "number" || typeof val === "string") return String(val);
  }
  return "0";
}

async function CounterContent() {
  await connection();
  const session = await getSession();
  if (!session) redirect("/login");
  if (session.role !== "store_manager" && session.role !== "owner") {
    redirect(roleHomePath(session.role));
  }

  const locale = await getLocale();
  const [seasonDate, confirmedBookings, activeRentals, openOffers] = await Promise.all([
    now().catch(() => null),
    db.booking.findMany({
      where: {
        state: "CONFIRMED",
        rental: null,
        resource_reservation: { some: { resource: { kind: "TOOL" } } },
      },
      include: {
        farmer: true,
        village: true,
        resource_reservation: {
          where: { resource: { kind: "TOOL" } },
          include: { resource: true },
        },
      },
      orderBy: { requested_at: "asc" },
      take: 50,
    }),
    db.rental.findMany({
      where: { decision: null },
      include: {
        resource: true,
        booking: { include: { farmer: true, village: true } },
      },
      orderBy: { due_at: "asc" },
      take: 50,
    }),
    db.tool_offer.findMany({
      where: { status: "OPEN" },
      include: {
        booking: { include: { farmer: true, village: true } },
      },
      orderBy: { offer_expires_at: "asc" },
      take: 50,
    }),
  ]);

  const checkoutRows: CheckoutRow[] = confirmedBookings
    .filter((b) => b.resource_reservation[0])
    .map((b) => {
      const resv = b.resource_reservation[0];
      return {
        bookingId: b.id,
        token: `#${b.token}`,
        farmerName: b.farmer.name,
        village: b.village.id,
        assetId: resv.resource_id,
        assetModel: resv.resource.model,
        startAtIso: resv.starts_at.toISOString(),
        depositPaise: depositFromTerms(b.terms),
        status: b.state,
      };
    });

  const returnRows: ReturnRow[] = activeRentals.map((r) => ({
    bookingId: r.booking_id,
    rentalId: r.booking_id,
    token: `#${r.booking.token}`,
    farmerName: r.booking.farmer.name,
    village: r.booking.village.id,
    assetId: r.asset_id,
    assetModel: r.resource.model,
    dueAtIso: r.due_at.toISOString(),
    returnedAtIso: r.received_at?.toISOString() ?? null,
    status: r.received_at ? "done" : "active",
  }));

  const offerRows: OfferRow[] = openOffers.map((o) => ({
    offerId: o.id,
    bookingId: o.booking_id,
    token: `#${o.booking.token}`,
    farmerName: o.booking.farmer.name,
    village: o.booking.village.id,
    assetId: o.asset_id,
    expiresAtIso: o.offer_expires_at.toISOString(),
  }));

  return (
    <AppShell
      session={session}
      locale={locale}
      seasonTime={seasonDate ? formatIST(seasonDate, locale) : undefined}
      title={t(locale, "counter.title")}
      breadcrumbs={[{ label: t(locale, "counter.breadcrumb") }]}
      primaryAction={
        <Link
          href="/counter/labels"
          className="inline-flex min-h-[40px] items-center gap-1.5 rounded-md bg-dharti-primary px-3 py-2 text-sm font-medium text-white hover:bg-dharti-primary-hover"
        >
          <QrCode className="h-4 w-4" aria-hidden="true" />
          <span>{t(locale, "counter.qrLabelsAction")}</span>
        </Link>
      }
      signOutAction={signOutAction}
    >
      <div className="space-y-6">
        <Card>
          <CardHeader>
            <CardTitle>
              {t(locale, "counter.tabs.checkouts")} ({checkoutRows.length})
            </CardTitle>
          </CardHeader>
          <CardContent>
            <CheckoutQueueTable rows={checkoutRows} locale={locale} />
          </CardContent>
        </Card>

        <Card>
          <CardHeader>
            <CardTitle>
              {t(locale, "counter.tabs.returns")} ({returnRows.length})
            </CardTitle>
          </CardHeader>
          <CardContent>
            <ReturnQueueTable rows={returnRows} locale={locale} />
          </CardContent>
        </Card>

        <Card>
          <CardHeader>
            <CardTitle>
              {t(locale, "counter.tabs.offers")} ({offerRows.length})
            </CardTitle>
          </CardHeader>
          <CardContent>
            <WaitlistOffersTable rows={offerRows} locale={locale} />
          </CardContent>
        </Card>
      </div>
    </AppShell>
  );
}

export default function CounterPage() {
  return (
    <Suspense
      fallback={
        <div className="min-h-screen bg-dharti-surface-muted p-6">
          <LoadingState locale="en" label="Loading counter..." />
        </div>
      }
    >
      <CounterContent />
    </Suspense>
  );
}
