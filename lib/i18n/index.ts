import en from "../../messages/en.json";
import hi from "../../messages/hi.json";

export type Locale = "en" | "hi";
export const LOCALE_COOKIE = "dharti_lang";
export const DEFAULT_LOCALE: Locale = "en";

const catalogs: Record<Locale, Record<string, unknown>> = {
  en,
  hi,
};

export function normalizeLocale(value?: string | null): Locale {
  return value === "hi" ? "hi" : "en";
}

export function getMessages(locale: Locale): Record<string, unknown> {
  return catalogs[locale] ?? catalogs.en;
}

function lookup(obj: Record<string, unknown>, path: string): string | undefined {
  let current: unknown = obj;
  for (const part of path.split(".")) {
    if (current && typeof current === "object" && part in current) {
      current = (current as Record<string, unknown>)[part];
    } else {
      return undefined;
    }
  }
  return typeof current === "string" ? current : undefined;
}

export function t(
  locale: Locale,
  key: string,
  params?: Record<string, string | number>,
): string {
  const template =
    lookup(catalogs[locale], key) ?? lookup(catalogs.en, key) ?? key;
  if (!params) return template;
  return template.replace(/\{(\w+)\}/g, (_, name: string) =>
    name in params ? String(params[name]) : `{${name}}`,
  );
}

/** Format integer paise as Indian Rupee display string without floating-point math. */
export function formatRupeesFromPaise(paise: bigint | number): string {
  const raw = typeof paise === "bigint" ? paise : BigInt(Math.trunc(paise));
  const neg = raw < 0n;
  const abs = neg ? -raw : raw;
  const rupees = abs / 100n;
  const rem = abs % 100n;
  const formatted = rupees.toLocaleString("en-IN");
  const suffix = rem === 0n ? "" : "." + rem.toString().padStart(2, "0");
  return `${neg ? "-" : ""}₹${formatted}${suffix}`;
}

/** Format a Date in IST (UTC+5:30) without depending on host timezone. */
export function formatIST(date: Date, locale: Locale = "en"): string {
  const ist = new Date(date.getTime() + 19800000);
  const y = ist.getUTCFullYear();
  const m = String(ist.getUTCMonth() + 1).padStart(2, "0");
  const d = String(ist.getUTCDate()).padStart(2, "0");
  const hh = String(ist.getUTCHours()).padStart(2, "0");
  const mm = String(ist.getUTCMinutes()).padStart(2, "0");
  return locale === "hi"
    ? `${d}/${m}/${y} · ${hh}:${mm} IST`
    : `${y}-${m}-${d} ${hh}:${mm} IST`;
}
