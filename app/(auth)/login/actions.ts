"use server";

import { redirect } from "next/navigation";
import { db } from "@/lib/db";
import { issueDemoOtp, verifyLogin } from "@/lib/domain/users";
import {
  farmerLoginSchema,
  farmerRequestOtpSchema,
  operatorLoginSchema,
  staffLoginSchema,
} from "@/lib/auth/schemas";
import { createSession, destroySession, roleHomePath } from "@/lib/auth/session";
import { t } from "@/lib/i18n";
import { getLocale } from "@/lib/i18n/server";
import { mapDomainError, parseWithLocale } from "@/lib/i18n/zod-error-map";

export interface AuthActionState {
  ok?: boolean;
  fieldErrors?: Record<string, string>;
  formError?: string;
}

export interface FarmerOtpActionState extends AuthActionState {
  demoOtp?: { label: string; code: string };
  candidates?: { id: string; name: string; village_id: string }[];
}

export async function staffLoginAction(
  _prev: AuthActionState,
  formData: FormData,
): Promise<AuthActionState> {
  const locale = await getLocale();
  const parsed = parseWithLocale(
    staffLoginSchema,
    {
      email: String(formData.get("email") ?? ""),
      password: String(formData.get("password") ?? ""),
    },
    locale,
  );
  if (!parsed.success) {
    return { fieldErrors: parsed.fieldErrors, formError: parsed.formError };
  }

  const identity = await verifyLogin(parsed.data);
  if (!identity) {
    return { formError: t(locale, "auth.invalidCredentials") };
  }

  await createSession(identity);
  redirect(roleHomePath(identity.role));
}

export async function operatorLoginAction(
  _prev: AuthActionState,
  formData: FormData,
): Promise<AuthActionState> {
  const locale = await getLocale();
  const parsed = parseWithLocale(
    operatorLoginSchema,
    {
      phone: String(formData.get("phone") ?? ""),
      pin: String(formData.get("pin") ?? ""),
    },
    locale,
  );
  if (!parsed.success) {
    return { fieldErrors: parsed.fieldErrors, formError: parsed.formError };
  }

  const identity = await verifyLogin(parsed.data);
  if (!identity) {
    return { formError: t(locale, "auth.invalidCredentials") };
  }

  await createSession(identity);
  redirect(roleHomePath(identity.role));
}

export async function requestFarmerOtpAction(
  phone: string,
  farmerId?: string,
): Promise<FarmerOtpActionState> {
  const locale = await getLocale();
  if (process.env.DEMO_MODE !== "true") {
    return { ok: false, formError: t(locale, "errors.demo_disabled") };
  }
  const parsed = parseWithLocale(
    farmerRequestOtpSchema,
    { phone, farmerId: farmerId || undefined },
    locale,
  );
  if (!parsed.success) {
    return { ok: false, fieldErrors: parsed.fieldErrors, formError: parsed.formError };
  }

  const matches = await db.farmer.findMany({
    where: {
      phone: parsed.data.phone,
      ...(parsed.data.farmerId ? { id: parsed.data.farmerId } : {}),
    },
    select: { id: true, name: true, village_id: true },
    take: 10,
  });

  if (matches.length === 0) {
    return { ok: false, formError: t(locale, "auth.otpFailed") };
  }

  if (matches.length > 1) {
    return {
      ok: false,
      candidates: matches,
      formError: t(locale, "auth.selectFamilyMember"),
    };
  }

  try {
    const demoOtp = await issueDemoOtp(parsed.data.phone, matches[0].id);
    return { ok: true, demoOtp };
  } catch (err) {
    return { ok: false, formError: mapDomainError(err, locale) };
  }
}

export async function farmerLoginAction(
  _prev: AuthActionState,
  formData: FormData,
): Promise<AuthActionState> {
  const locale = await getLocale();
  const rawFarmerId = String(formData.get("farmerId") ?? "").trim();
  const parsed = parseWithLocale(
    farmerLoginSchema,
    {
      phone: String(formData.get("phone") ?? ""),
      otp: String(formData.get("otp") ?? ""),
      farmerId: rawFarmerId || undefined,
    },
    locale,
  );
  if (!parsed.success) {
    return { fieldErrors: parsed.fieldErrors, formError: parsed.formError };
  }

  const identity = await verifyLogin(parsed.data);
  if (!identity) {
    return { formError: t(locale, "auth.invalidCredentials") };
  }

  await createSession(identity);
  redirect(roleHomePath(identity.role));
}

export async function signOutAction() {
  await destroySession();
  redirect("/login");
}
