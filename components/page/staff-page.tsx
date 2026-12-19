import { Suspense, type ReactNode } from "react";
import { redirect } from "next/navigation";
import { connection } from "next/server";
import { now } from "@/lib/clock";
import { getSession, type Role, type Session } from "@/lib/auth/session";
import { t, type Locale } from "@/lib/i18n";
import { getLocale } from "@/lib/i18n/server";
import { AppShell } from "@/components/shell/app-shell";
import { LoadingState, EmptyState } from "@/components/ui/state-views";
import { signOutAction } from "@/app/(auth)/login/actions";

export type PageContext = { session: Session; locale: Locale; seasonNow: Date };

/** Server page frame: checks the session and role, then renders the app shell. */
export function StaffPage({
  titleKey,
  roles,
  render,
}: {
  titleKey: string;
  roles: Role[];
  render: (ctx: PageContext) => Promise<ReactNode>;
}) {
  return (
    <Suspense fallback={<div className="mx-auto max-w-5xl p-6"><LoadingState locale="en" rows={6} /></div>}>
      <Content titleKey={titleKey} roles={roles} render={render} />
    </Suspense>
  );
}

async function Content({ titleKey, roles, render }: Parameters<typeof StaffPage>[0]) {
  await connection();
  const session = await getSession();
  if (!session) redirect("/login");
  const locale = await getLocale();
  const seasonNow = await now().catch(() => new Date());
  const allowed = roles.includes(session.role);
  return (
    <AppShell
      session={session}
      locale={locale}
      seasonTime={seasonNow.toISOString()}
      title={t(locale, titleKey)}
      breadcrumbs={[{ label: t(locale, "home.breadcrumb"), href: "/" }, { label: t(locale, titleKey) }]}
      signOutAction={signOutAction}
    >
      {allowed ? await render({ session, locale, seasonNow }) : (
        <EmptyState title="Not available for your role" description="Sign in with a role that has this menu item." />
      )}
    </AppShell>
  );
}

/** Honest placeholder for screens that are scheduled later in the build. */
export function PlannedPage({ titleKey, roles, task, what }: { titleKey: string; roles: Role[]; task: string; what: string }) {
  return (
    <StaffPage titleKey={titleKey} roles={roles} render={async () => (
      <EmptyState title={`Being built (${task})`} description={what} />
    )} />
  );
}
