"use client";

import * as React from "react";
import Link from "next/link";
import { usePathname } from "next/navigation";
import {
  AlertTriangle,
  CalendarClock,
  ChevronRight,
  ClipboardList,
  Clock,
  FileCheck,
  Gauge,
  HelpCircle,
  Home,
  Inbox,
  IndianRupee,
  LayoutDashboard,
  LogOut,
  Package,
  Receipt,
  ScanLine,
  Settings,
  Sun,
  Tractor,
  Users,
  Wallet,
  Wrench,
} from "lucide-react";
import type { Session } from "@/lib/auth/session";
import { formatIST, type Locale, t } from "@/lib/i18n";
import { cn } from "@/components/ui/cn";
import { Button } from "@/components/ui/button";
import { LanguageToggle } from "./language-toggle";
import { type NavIconName, ROLE_MENUS } from "./nav-config";

const ICONS: Record<NavIconName, typeof Home> = {
  "layout-dashboard": LayoutDashboard,
  "calendar-clock": CalendarClock,
  "clipboard-list": ClipboardList,
  "indian-rupee": IndianRupee,
  tractor: Tractor,
  settings: Settings,
  inbox: Inbox,
  "scan-line": ScanLine,
  "alert-triangle": AlertTriangle,
  users: Users,
  sun: Sun,
  "file-check": FileCheck,
  wallet: Wallet,
  wrench: Wrench,
  gauge: Gauge,
  package: Package,
  home: Home,
  receipt: Receipt,
  "help-circle": HelpCircle,
};

export interface BreadcrumbItem {
  label: string;
  href?: string;
}

export interface AppShellProps {
  session: Session;
  locale: Locale;
  seasonTime?: string;
  title: string;
  breadcrumbs?: BreadcrumbItem[];
  primaryAction?: React.ReactNode;
  signOutAction: () => Promise<void>;
  children: React.ReactNode;
}

export function AppShell({
  session,
  locale,
  seasonTime,
  title,
  breadcrumbs,
  primaryAction,
  signOutAction,
  children,
}: AppShellProps) {
  const pathname = usePathname();
  const menu = ROLE_MENUS[session.role];
  const formattedClock = seasonTime ? formatIST(new Date(seasonTime), locale) : null;

  return (
    <div className="flex min-h-screen flex-col md:flex-row">
      {/* Desktop sidebar (max 6 items per role) */}
      <aside className="hidden w-60 shrink-0 flex-col border-r border-[var(--dharti-divider)] bg-[var(--dharti-surface)] md:flex">
        <div className="flex h-16 items-center justify-between border-b border-[var(--dharti-divider)] px-4">
          <Link href="/" className="flex items-center gap-2 font-semibold text-[var(--dharti-primary)]">
            <span className="flex h-8 w-8 items-center justify-center rounded-md bg-[var(--dharti-primary)] text-sm font-bold text-white">
              D
            </span>
            <span className="text-base tracking-tight">{t(locale, "app.name")}</span>
          </Link>
        </div>

        <div className="border-b border-[var(--dharti-divider)] px-4 py-3">
          <p className="text-xs text-[var(--dharti-text-muted)]">{t(locale, "app.signedInAs")}</p>
          <p className="mt-0.5 text-sm font-medium text-[var(--dharti-text)]">
            {t(locale, `roles.${session.role}`)}
          </p>
        </div>

        <nav aria-label="Role navigation" className="flex-1 space-y-1 p-3">
          {menu.map((item) => {
            const Icon = ICONS[item.icon];
            const active = pathname === item.href || pathname.startsWith(item.href + "/");
            return (
              <Link
                key={item.href}
                href={item.href}
                className={cn(
                  "flex min-h-10 items-center gap-3 rounded-md px-3 py-2 text-sm font-medium transition-colors",
                  active
                    ? "bg-[var(--dharti-primary)] text-white"
                    : "text-[var(--dharti-text)] hover:bg-[var(--dharti-primary-soft)]",
                )}
              >
                <Icon className="h-4 w-4 shrink-0" aria-hidden="true" />
                <span>{t(locale, item.key)}</span>
              </Link>
            );
          })}
        </nav>

        <div className="border-t border-[var(--dharti-divider)] p-3">
          <form action={signOutAction}>
            <Button
              type="submit"
              variant="outline"
              size="sm"
              className="w-full justify-start"
            >
              <LogOut className="h-4 w-4" aria-hidden="true" />
              {t(locale, "app.signOut")}
            </Button>
          </form>
        </div>
      </aside>

      {/* Main column */}
      <div className="flex min-w-0 flex-1 flex-col pb-20 md:pb-0">
        {/* Top bar: breadcrumbs + title on left; clock, language toggle, and ONE primary action on right */}
        <header className="sticky top-0 z-20 border-b border-[var(--dharti-divider)] bg-[var(--dharti-surface)] px-4 py-3 md:px-6">
          <div className="flex flex-wrap items-center justify-between gap-3">
            <div className="min-w-0">
              {breadcrumbs && breadcrumbs.length > 0 && (
                <nav aria-label="Breadcrumb" className="mb-1 flex items-center gap-1 text-xs text-[var(--dharti-text-muted)]">
                  {breadcrumbs.map((crumb, idx) => (
                    <React.Fragment key={crumb.label}>
                      {idx > 0 && <ChevronRight className="h-3.5 w-3.5" aria-hidden="true" />}
                      {crumb.href ? (
                        <Link
                          href={crumb.href}
                          className="text-[var(--dharti-accent)] hover:underline"
                        >
                          {crumb.label}
                        </Link>
                      ) : (
                        <span>{crumb.label}</span>
                      )}
                    </React.Fragment>
                  ))}
                </nav>
              )}
              <h1 className="truncate text-lg font-semibold text-[var(--dharti-text)] md:text-xl">
                {title}
              </h1>
            </div>

            <div className="flex flex-wrap items-center gap-2">
              {formattedClock && (
                <span
                  title={t(locale, "app.seasonClock")}
                  className="inline-flex min-h-9 items-center gap-1.5 rounded-md border border-[var(--dharti-divider)] bg-[var(--dharti-surface-muted)] px-2.5 text-xs font-medium text-[var(--dharti-text)]"
                >
                  <Clock className="h-3.5 w-3.5 text-[var(--dharti-primary)]" aria-hidden="true" />
                  <span>{formattedClock}</span>
                </span>
              )}
              <LanguageToggle locale={locale} />
              <form action={signOutAction} className="md:hidden">
                <Button
                  type="submit"
                  variant="outline"
                  size="sm"
                  aria-label={t(locale, "app.signOut")}
                  className="min-h-10 px-2.5"
                >
                  <LogOut className="h-4 w-4" aria-hidden="true" />
                </Button>
              </form>
              {primaryAction}
            </div>
          </div>
        </header>

        <main className="mx-auto w-full max-w-7xl flex-1 p-4 md:p-6">{children}</main>
      </div>

      {/* Mobile bottom tab bar (360px first, 44px+ tap targets) */}
      <nav
        aria-label="Mobile navigation"
        className="fixed inset-x-0 bottom-0 z-30 border-t border-[var(--dharti-divider)] bg-[var(--dharti-surface)] md:hidden"
      >
        <ul
          className="grid"
          style={{ gridTemplateColumns: `repeat(${menu.length}, minmax(0, 1fr))` }}
        >
          {menu.map((item) => {
            const Icon = ICONS[item.icon];
            const active = pathname === item.href || pathname.startsWith(item.href + "/");
            return (
              <li key={item.href}>
                <Link
                  href={item.href}
                  className={cn(
                    "flex min-h-14 flex-col items-center justify-center gap-1 px-1 py-1.5 text-[11px] font-medium leading-tight",
                    active
                      ? "text-[var(--dharti-primary)]"
                      : "text-[var(--dharti-text-muted)]",
                  )}
                >
                  <Icon className="h-5 w-5 shrink-0" aria-hidden="true" />
                  <span className="truncate max-w-full">{t(locale, item.key)}</span>
                </Link>
              </li>
            );
          })}
        </ul>
      </nav>
    </div>
  );
}
