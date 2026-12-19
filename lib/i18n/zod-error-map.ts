import type { z } from "zod";
import { type Locale, t } from "./index";

type ZodIssueLike = {
  code?: string;
  format?: string;
  pattern?: string;
  origin?: string;
  minimum?: number | bigint;
  maximum?: number | bigint;
  path?: PropertyKey[];
  params?: Record<string, unknown>;
  input?: unknown;
};

/**
 * Single shared Zod v4 error map that translates every validation issue into
 * a message key from messages/en.json or messages/hi.json.
 */
export function makeZodErrorMap(locale: Locale): z.core.$ZodErrorMap {
  return (rawIssue) => {
    const issue = rawIssue as unknown as ZodIssueLike;
    const field = issue.path?.[issue.path.length - 1];

    if (issue.code === "custom" && typeof issue.params?.key === "string") {
      return { message: t(locale, `errors.${issue.params.key}`) };
    }

    if (issue.code === "invalid_type") {
      if (issue.input === undefined || issue.input === null || issue.input === "") {
        return { message: t(locale, "errors.required") };
      }
      return { message: t(locale, "errors.invalid_type") };
    }

    if (issue.code === "invalid_format") {
      if (issue.format === "email") {
        return { message: t(locale, "errors.invalid_email") };
      }
      if (issue.format === "regex") {
        if (field === "phone" || issue.pattern?.includes("[6-9]")) {
          return { message: t(locale, "errors.invalid_phone") };
        }
        if (field === "pin") {
          return { message: t(locale, "errors.invalid_pin") };
        }
        if (field === "otp") {
          return { message: t(locale, "errors.invalid_otp") };
        }
        if (field === "id_last_four" || field === "idLastFour") {
          return { message: t(locale, "errors.invalid_id_last_four") };
        }
      }
      return { message: t(locale, "errors.invalid_format") };
    }

    if (issue.code === "too_small") {
      const min = Number(issue.minimum ?? 1);
      if (issue.origin === "string") {
        if (min <= 1) return { message: t(locale, "errors.required") };
        return { message: t(locale, "errors.too_small_string", { min }) };
      }
      return { message: t(locale, "errors.too_small_number", { min }) };
    }

    if (issue.code === "too_big") {
      const max = Number(issue.maximum ?? 0);
      if (issue.origin === "string") {
        return { message: t(locale, "errors.too_big_string", { max }) };
      }
      return { message: t(locale, "errors.too_big_number", { max }) };
    }

    if (issue.code === "invalid_value") {
      return { message: t(locale, "errors.invalid_value") };
    }

    return { message: t(locale, "errors.unknown") };
  };
}

/** Parse with the shared localized Zod error map and return field-indexed errors. */
export function parseWithLocale<T extends z.ZodType>(
  schema: T,
  input: unknown,
  locale: Locale,
):
  | { success: true; data: z.infer<T> }
  | { success: false; fieldErrors: Record<string, string>; formError: string } {
  const result = schema.safeParse(input, { error: makeZodErrorMap(locale) });
  if (result.success) {
    return { success: true, data: result.data };
  }
  const fieldErrors: Record<string, string> = {};
  for (const issue of result.error.issues) {
    const key = issue.path.length > 0 ? String(issue.path[0]) : "_form";
    if (!(key in fieldErrors)) {
      fieldErrors[key] = issue.message;
    }
  }
  return {
    success: false,
    fieldErrors,
    formError: fieldErrors._form ?? Object.values(fieldErrors)[0] ?? t(locale, "errors.unknown"),
  };
}

const KNOWN_DOMAIN_ERRORS = new Set([
  "unauthorized",
  "forbidden",
  "demo_disabled",
  "select_farmer",
  "frozen_group",
  "double_booking",
  "service_overdue",
  "invalid_claim_start",
  "invalid_claim_transition",
]);

/** Translate known domain or Postgres constraint error codes via messages/*.json. */
export function mapDomainError(err: unknown, locale: Locale): string {
  const raw = err instanceof Error ? err.message : String(err ?? "");
  for (const code of KNOWN_DOMAIN_ERRORS) {
    if (raw.includes(code)) {
      return t(locale, `errors.${code}`);
    }
  }
  if (raw.includes("resource_reservation") || raw.includes("23P01")) {
    return t(locale, "errors.double_booking");
  }
  return t(locale, "errors.unknown");
}
