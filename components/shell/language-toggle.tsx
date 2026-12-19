"use client";

import { useEffect, useTransition } from "react";
import { Languages } from "lucide-react";
import { type Locale, t } from "@/lib/i18n";
import { setLocaleAction } from "@/lib/i18n/actions";
import { Button } from "@/components/ui/button";

export function LanguageToggle({ locale }: { locale: Locale }) {
  const [pending, startTransition] = useTransition();
  const nextLocale: Locale = locale === "en" ? "hi" : "en";

  useEffect(() => {
    document.documentElement.lang = locale;
  }, [locale]);

  return (
    <Button
      variant="outline"
      size="sm"
      disabled={pending}
      onClick={() => startTransition(() => setLocaleAction(nextLocale))}
      aria-label={`Switch language to ${nextLocale === "hi" ? "Hindi" : "English"}`}
      className="min-h-10 gap-1.5 px-3"
    >
      <Languages className="h-4 w-4 text-[var(--dharti-accent)]" aria-hidden="true" />
      <span>{t(locale, "app.languageToggle")}</span>
    </Button>
  );
}
