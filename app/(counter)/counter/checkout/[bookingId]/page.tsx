import { Suspense } from "react";
import { notFound, redirect } from "next/navigation";
import { connection } from "next/server";
import { signOutAction } from "@/app/(auth)/login/actions";
import { readCaptureManifest } from "@/app/(counter)/counter/actions";
import { CheckoutFlow } from "@/app/(counter)/counter/checkout/[bookingId]/checkout-flow";
import { getCaptureTemplate } from "@/components/counter/templates";
import { AppShell } from "@/components/shell/app-shell";
import { LoadingState } from "@/components/ui/state-views";
import { getSession, roleHomePath } from "@/lib/auth/session";
import { now } from "@/lib/clock";
import { db } from "@/lib/db";
import { formatIST, t } from "@/lib/i18n";
import { getLocale } from "@/lib/i18n/server";

function termAmount(terms: unknown, key: "deposit" | "rate"): string {
  if (terms && typeof terms === "object" && key in terms) {
    const val = (terms as Record<string, unknown>)[key];
    if (typeof val === "number" || typeof val === "string") return String(val);
  }
  return "0";
}

async function CheckoutContent({ params }: { params: Promise<{ bookingId: string }> }) {
  await connection();
  const { bookingId } = await params;
  const session = await getSession();
  if (!session) redirect("/login");
  if (session.role !== "store_manager" && session.role !== "owner") {
    redirect(roleHomePath(session.role));
  }

  const locale = await getLocale();
  const [seasonDate, booking, manifest] = await Promise.all([
    now().catch(() => null),
    db.booking.findUnique({
      where: { id: bookingId },
      include: {
        farmer: true,
        resource_reservation: {
          where: { resource: { kind: "TOOL" } },
          include: { resource: true },
        },
      },
    }),
    readCaptureManifest(bookingId, "checkout"),
  ]);

  if (!booking || !booking.resource_reservation[0]) {
    notFound();
  }

  const asset = booking.resource_reservation[0].resource;
  const template = getCaptureTemplate(asset.model, 1);

  return (
    <AppShell
      session={session}
      locale={locale}
      seasonTime={seasonDate ? formatIST(seasonDate, locale) : undefined}
      title={t(locale, "counter.checkoutTitle")}
      breadcrumbs={[
        { label: t(locale, "counter.breadcrumb"), href: "/counter" },
        { label: `#${booking.token}` },
      ]}
      signOutAction={signOutAction}
    >
      <CheckoutFlow
        locale={locale}
        bookingId={booking.id}
        token={booking.token}
        farmerId={booking.farmer.id}
        farmerName={booking.farmer.name}
        farmerKycVerified={Boolean(
          booking.farmer.id_type &&
            booking.farmer.id_last_four &&
            booking.farmer.consent_at,
        )}
        farmerIdType={booking.farmer.id_type}
        farmerIdLastFour={booking.farmer.id_last_four}
        assetId={asset.id}
        assetModel={asset.model}
        depositPaise={termAmount(booking.terms, "deposit")}
        ratePaise={termAmount(booking.terms, "rate")}
        template={template}
        initialSteps={manifest && manifest.assetId === asset.id ? manifest.steps : {}}
      />
    </AppShell>
  );
}

export default function CheckoutPage({
  params,
}: {
  params: Promise<{ bookingId: string }>;
}) {
  return (
    <Suspense
      fallback={
        <div className="min-h-screen bg-dharti-surface-muted p-6">
          <LoadingState locale="en" label="Loading checkout..." />
        </div>
      }
    >
      <CheckoutContent params={params} />
    </Suspense>
  );
}
