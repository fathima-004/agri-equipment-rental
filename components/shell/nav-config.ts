import type { Role } from "@/lib/auth/session";

export type NavIconName =
  | "layout-dashboard"
  | "calendar-clock"
  | "clipboard-list"
  | "indian-rupee"
  | "tractor"
  | "settings"
  | "inbox"
  | "scan-line"
  | "alert-triangle"
  | "users"
  | "sun"
  | "file-check"
  | "wallet"
  | "wrench"
  | "gauge"
  | "package"
  | "home"
  | "receipt"
  | "help-circle";

export interface NavItem {
  key: string;
  href: string;
  icon: NavIconName;
}

/**
 * Role navigation menus from README.md (strictly at most 6 items per role).
 * Rendered in the desktop sidebar and mobile bottom tab bar.
 */
export const ROLE_MENUS: Record<Role, readonly NavItem[]> = {
  owner: [
    { key: "nav.dashboard", href: "/dashboard", icon: "layout-dashboard" },
    { key: "nav.dispatch", href: "/dispatch", icon: "calendar-clock" },
    { key: "nav.bookings", href: "/bookings", icon: "clipboard-list" },
    { key: "nav.money", href: "/money", icon: "indian-rupee" },
    { key: "nav.fleet", href: "/fleet", icon: "tractor" },
    { key: "nav.settings", href: "/settings", icon: "settings" },
  ],
  store_manager: [
    { key: "nav.inbox", href: "/inbox", icon: "inbox" },
    { key: "nav.counter", href: "/counter", icon: "scan-line" },
    { key: "nav.bookings", href: "/bookings", icon: "clipboard-list" },
    { key: "nav.overdue", href: "/overdue", icon: "alert-triangle" },
    { key: "nav.farmers", href: "/farmers", icon: "users" },
  ],
  operator: [
    { key: "nav.today", href: "/operator", icon: "sun" },
    { key: "nav.jobSheet", href: "/operator/job", icon: "file-check" },
    { key: "nav.earnings", href: "/operator/earnings", icon: "wallet" },
  ],
  mechanic: [
    { key: "nav.repairs", href: "/repairs", icon: "wrench" },
    { key: "nav.serviceDue", href: "/service-due", icon: "gauge" },
    { key: "nav.parts", href: "/parts", icon: "package" },
  ],
  farmer: [
    { key: "nav.home", href: "/farmer", icon: "home" },
    { key: "nav.bills", href: "/farmer/bills", icon: "receipt" },
    { key: "nav.bookings", href: "/farmer/bookings", icon: "clipboard-list" },
    { key: "nav.help", href: "/farmer/help", icon: "help-circle" },
  ],
};
