import { cookies } from "next/headers";
import { LOCALE_COOKIE, type Locale, normalizeLocale } from "./index";

export async function getLocale(): Promise<Locale> {
  const store = await cookies();
  return normalizeLocale(store.get(LOCALE_COOKIE)?.value);
}
