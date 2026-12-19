import { Suspense } from "react";
import Link from "next/link";
import { redirect } from "next/navigation";
import { connection } from "next/server";
import { db } from "@/lib/db";
import { now } from "@/lib/clock";
import { getSession } from "@/lib/auth/session";
import { t } from "@/lib/i18n";
import { getLocale } from "@/lib/i18n/server";
import { AppShell } from "@/components/shell/app-shell";
import { ROLE_MENUS } from "@/components/shell/nav-config";
import { FleetTable, type FleetRow } from "@/components/shell/fleet-table";
import { Card, CardContent, CardHeader, CardTitle } from "@/components/ui/card";
import { LoadingState } from "@/components/ui/state-views";
import { signOutAction } from "@/app/(auth)/login/actions";

async function HomeContent() {
  await connection();
  const session = await getSession();
  if (!session) {
    redirect("/login");
  }

  const locale = await getLocale();
  const [seasonDate, resources] = await Promise.all([
    now().catch(() => null),
    db.resource.findMany({ orderBy: { id: "asc" }, take: 50 }),
  ]);

  const fleetRows: FleetRow[] = resources.map((r) => {
    const hrs = Number(r.engine_hours);
    const nextSvc = r.next_service_at ? Number(r.next_service_at) : null;
    const overdue = nextSvc !== null && hrs >= nextSvc;
    return {
      id: r.id,
      model: r.model,
      kind: r.kind,
      engineHours: `${hrs.toFixed(1)} h`,
      nextServiceAt: nextSvc !== null ? `${nextSvc.toFixed(0)} h` : "—",
      status: r.quarantined ? "quarantined" : overdue ? "overdue" : "available",
    };
  });

  const menu = ROLE_MENUS[session.role];
  const primary = menu[0];

  return (
    <AppShell
      session={session}
      locale={locale}
      seasonTime={seasonDate?.toISOString()}
      title={t(locale, "home.title")}
      breadcrumbs={[{ label: t(locale, "home.breadcrumb") }]}
      signOutAction={signOutAction}
      primaryAction={
        primary ? (
          <Link
            href={primary.href}
            className="inline-flex min-h-10 items-center justify-center rounded-md bg-[var(--dharti-primary)] px-4 text-sm font-medium text-white transition-colors hover:bg-[var(--dharti-primary-hover)]"
          >
            {t(locale, primary.key)}
          </Link>
        ) : undefined
      }
    >
      <div className="space-y-6">
        <section aria-labelledby="workspace-heading">
          <h2
            id="workspace-heading"
            className="mb-3 text-sm font-semibold uppercase tracking-wide text-[var(--dharti-text-muted)]"
          >
            {t(locale, "home.quickLinks")}
          </h2>
          <div className="grid grid-cols-2 gap-3 sm:grid-cols-3 lg:grid-cols-6">
            {menu.map((item) => (
              <Link
                key={item.href}
                href={item.href}
                className="flex min-h-16 flex-col justify-center rounded-lg border border-[var(--dharti-divider)] bg-[var(--dharti-surface)] p-4 text-sm font-medium text-[var(--dharti-text)] shadow-xs transition-colors hover:border-[var(--dharti-accent)] hover:text-[var(--dharti-primary)]"
              >
                {t(locale, item.key)}
              </Link>
            ))}
          </div>
        </section>

        <Card>
          <CardHeader>
            <CardTitle>{t(locale, "home.fleetTitle")}</CardTitle>
          </CardHeader>
          <CardContent>
            <FleetTable rows={fleetRows} locale={locale} />
          </CardContent>
        </Card>
      </div>
    </AppShell>
  );
}

export default function HomePage() {
  return (
    <Suspense
      fallback={
        <div className="mx-auto max-w-5xl p-6">
          <LoadingState locale="en" rows={6} />
        </div>
      }
    >
      <HomeContent />
    </Suspense>
  );
}
