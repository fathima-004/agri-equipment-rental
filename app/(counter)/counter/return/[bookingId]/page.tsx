import { Suspense } from "react";
import { notFound, redirect } from "next/navigation";
import { connection } from "next/server";
import { signOutAction } from "@/app/(auth)/login/actions";
import { readCaptureManifest } from "@/app/(counter)/counter/actions";
import { ReturnFlow } from "@/app/(counter)/counter/return/[bookingId]/return-flow";
import { getCaptureTemplate } from "@/components/counter/templates";
import { AppShell } from "@/components/shell/app-shell";
import { LoadingState } from "@/components/ui/state-views";
import { getSession, roleHomePath } from "@/lib/auth/session";
import { now } from "@/lib/clock";
import { db } from "@/lib/db";
import { formatIST, t } from "@/lib/i18n";
import { getLocale } from "@/lib/i18n/server";

async function ReturnContent({ params }: { params: Promise<{ bookingId: string }> }) {
  await connection();
  const { bookingId } = await params;
  const session = await getSession();
  if (!session) redirect("/login");
  if (session.role !== "store_manager" && session.role !== "owner") {
    redirect(roleHomePath(session.role));
  }

  const locale = await getLocale();
  const [seasonDate, rental, manifest] = await Promise.all([
    now().catch(() => null),
    db.rental.findUnique({
      where: { booking_id: bookingId },
      include: {
        resource: true,
        booking: { include: { farmer: true } },
      },
    }),
    readCaptureManifest(bookingId, "return"),
  ]);

  if (!rental) {
    notFound();
  }

  const template = getCaptureTemplate(rental.resource.model, rental.template_version);

  return (
    <AppShell
      session={session}
      locale={locale}
      seasonTime={seasonDate ? formatIST(seasonDate, locale) : undefined}
      title={t(locale, "counter.returnTitle")}
      breadcrumbs={[
        { label: t(locale, "counter.breadcrumb"), href: "/counter" },
        { label: `#${rental.booking.token}` },
      ]}
      signOutAction={signOutAction}
    >
      <ReturnFlow
        locale={locale}
        bookingId={rental.booking_id}
        token={rental.booking.token}
        farmerName={rental.booking.farmer.name}
        assetId={rental.asset_id}
        assetModel={rental.resource.model}
        dueAtIso={rental.due_at.toISOString()}
        initialReceivedAtIso={rental.received_at?.toISOString() ?? null}
        template={template}
        initialSteps={manifest && manifest.assetId === rental.asset_id ? manifest.steps : {}}
      />
    </AppShell>
  );
}

export default function ReturnPage({
  params,
}: {
  params: Promise<{ bookingId: string }>;
}) {
  return (
    <Suspense
      fallback={
        <div className="min-h-screen bg-dharti-surface-muted p-6">
          <LoadingState locale="en" label="Loading return..." />
        </div>
      }
    >
      <ReturnContent params={params} />
    </Suspense>
  );
}
