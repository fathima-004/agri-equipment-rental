"use client";

import * as React from "react";
import { KeyRound, Phone, ShieldCheck, UserCheck } from "lucide-react";
import { type Locale, t } from "@/lib/i18n";
import {
  farmerLoginSchema,
  operatorLoginSchema,
  staffLoginSchema,
} from "@/lib/auth/schemas";
import { parseWithLocale } from "@/lib/i18n/zod-error-map";
import { Button } from "@/components/ui/button";
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from "@/components/ui/card";
import { Input, Label } from "@/components/ui/input";
import { cn } from "@/components/ui/cn";
import { LanguageToggle } from "@/components/shell/language-toggle";
import {
  type AuthActionState,
  farmerLoginAction,
  operatorLoginAction,
  requestFarmerOtpAction,
  staffLoginAction,
} from "./actions";

type TabId = "staff" | "operator" | "farmer";

const INITIAL_STATE: AuthActionState = {};

export function LoginForm({
  locale,
  demoMode,
}: {
  locale: Locale;
  demoMode: boolean;
}) {
  const [tab, setTab] = React.useState<TabId>("staff");

  // Controlled fields so inline Zod validation and demo quick-fill work cleanly
  const [email, setEmail] = React.useState("");
  const [password, setPassword] = React.useState("");
  const [opPhone, setOpPhone] = React.useState("");
  const [opPin, setOpPin] = React.useState("");
  const [farmerPhone, setFarmerPhone] = React.useState("");
  const [farmerId, setFarmerId] = React.useState("");
  const [farmerOtp, setFarmerOtp] = React.useState("");

  const [clientErrors, setClientErrors] = React.useState<Record<string, string>>({});
  const [otpPending, startOtpTransition] = React.useTransition();
  const [demoOtp, setDemoOtp] = React.useState<{ label: string; code: string } | null>(null);
  const [otpError, setOtpError] = React.useState<string | null>(null);
  const [candidates, setCandidates] = React.useState<
    { id: string; name: string; village_id: string }[]
  >([]);

  const [staffState, staffAction, staffPending] = React.useActionState(
    staffLoginAction,
    INITIAL_STATE,
  );
  const [opState, opAction, opPending] = React.useActionState(
    operatorLoginAction,
    INITIAL_STATE,
  );
  const [farmerState, farmerAction, farmerPending] = React.useActionState(
    farmerLoginAction,
    INITIAL_STATE,
  );

  function switchTab(next: TabId) {
    setTab(next);
    setClientErrors({});
    setOtpError(null);
  }

  function validateStaff(nextEmail: string, nextPassword: string) {
    const res = parseWithLocale(
      staffLoginSchema,
      { email: nextEmail, password: nextPassword },
      locale,
    );
    setClientErrors(res.success ? {} : res.fieldErrors);
  }

  function validateOperator(nextPhone: string, nextPin: string) {
    const res = parseWithLocale(
      operatorLoginSchema,
      { phone: nextPhone, pin: nextPin },
      locale,
    );
    setClientErrors(res.success ? {} : res.fieldErrors);
  }

  function validateFarmer(nextPhone: string, nextOtp: string) {
    const res = parseWithLocale(
      farmerLoginSchema,
      { phone: nextPhone, otp: nextOtp, farmerId: farmerId || undefined },
      locale,
    );
    setClientErrors(res.success ? {} : res.fieldErrors);
  }

  function handleRequestOtp() {
    setOtpError(null);
    setDemoOtp(null);
    startOtpTransition(async () => {
      const res = await requestFarmerOtpAction(farmerPhone, farmerId || undefined);
      if (res.ok && res.demoOtp) {
        setDemoOtp(res.demoOtp);
        setCandidates([]);
        setFarmerOtp(res.demoOtp.code);
      } else {
        setCandidates(res.candidates ?? []);
        setOtpError(res.formError ?? t(locale, "auth.otpFailed"));
      }
    });
  }

  const activeServerState =
    tab === "staff" ? staffState : tab === "operator" ? opState : farmerState;
  const fieldErr = (name: string) =>
    clientErrors[name] ?? activeServerState.fieldErrors?.[name];

  return (
    <div className="flex min-h-screen flex-col items-center justify-center bg-[var(--dharti-surface-muted)] px-4 py-8">
      <div className="mb-4 flex w-full max-w-md items-center justify-between">
        <div className="flex items-center gap-2">
          <span className="flex h-9 w-9 items-center justify-center rounded-md bg-[var(--dharti-primary)] text-base font-bold text-white">
            D
          </span>
          <div>
            <p className="text-base font-semibold leading-tight text-[var(--dharti-primary)]">
              {t(locale, "app.name")}
            </p>
            <p className="text-xs text-[var(--dharti-text-muted)]">
              {t(locale, "app.tagline")}
            </p>
          </div>
        </div>
        <LanguageToggle locale={locale} />
      </div>

      <Card className="w-full max-w-md">
        <CardHeader>
          <div className="flex items-center justify-between gap-2">
            <CardTitle>{t(locale, "auth.title")}</CardTitle>
            {demoMode && (
              <span className="rounded-full bg-[var(--dharti-accent-soft)] px-2.5 py-0.5 text-xs font-medium text-[var(--dharti-accent)]">
                {t(locale, "app.demoBadge")}
              </span>
            )}
          </div>
          <CardDescription>{t(locale, "auth.subtitle")}</CardDescription>
        </CardHeader>

        <CardContent className="space-y-4">
          {/* Role sign-in tabs */}
          <div
            role="tablist"
            aria-label={t(locale, "auth.title")}
            className="grid grid-cols-3 gap-1 rounded-lg bg-[var(--dharti-surface-muted)] p-1"
          >
            {(
              [
                { id: "staff", Icon: ShieldCheck },
                { id: "operator", Icon: KeyRound },
                { id: "farmer", Icon: Phone },
              ] as const
            ).map(({ id, Icon }) => (
              <button
                key={id}
                type="button"
                role="tab"
                aria-selected={tab === id}
                onClick={() => switchTab(id)}
                className={cn(
                  "flex min-h-11 items-center justify-center gap-1.5 rounded-md px-2 text-sm font-medium transition-colors cursor-pointer",
                  tab === id
                    ? "bg-[var(--dharti-surface)] text-[var(--dharti-primary)] shadow-xs"
                    : "text-[var(--dharti-text-muted)] hover:text-[var(--dharti-text)]",
                )}
              >
                <Icon className="h-4 w-4 shrink-0" aria-hidden="true" />
                <span>{t(locale, `auth.tabs.${id}`)}</span>
              </button>
            ))}
          </div>

          {activeServerState.formError && (
            <div
              role="alert"
              className="rounded-md border border-[var(--dharti-status-overdue-bg)] bg-[var(--dharti-status-overdue-bg)] px-3 py-2 text-sm text-[var(--dharti-status-overdue-fg)]"
            >
              {activeServerState.formError}
            </div>
          )}

          {/* Tab 1: Staff (Owner / Store manager / Mechanic) */}
          {tab === "staff" && (
            <form action={staffAction} className="space-y-4" noValidate>
              <p className="text-xs text-[var(--dharti-text-muted)]">
                {t(locale, "auth.staffHint")}
              </p>
              <div className="space-y-1.5">
                <Label htmlFor="staff-email">{t(locale, "auth.email")}</Label>
                <Input
                  id="staff-email"
                  name="email"
                  type="email"
                  autoComplete="email"
                  value={email}
                  onChange={(e) => {
                    setEmail(e.target.value);
                    if (Object.keys(clientErrors).length > 0) {
                      validateStaff(e.target.value, password);
                    }
                  }}
                  onBlur={() => validateStaff(email, password)}
                  placeholder={t(locale, "auth.emailPlaceholder")}
                  aria-invalid={Boolean(fieldErr("email"))}
                />
                {fieldErr("email") && (
                  <p className="text-xs text-[var(--dharti-status-overdue-fg)]">
                    {fieldErr("email")}
                  </p>
                )}
              </div>

              <div className="space-y-1.5">
                <Label htmlFor="staff-password">{t(locale, "auth.password")}</Label>
                <Input
                  id="staff-password"
                  name="password"
                  type="password"
                  autoComplete="current-password"
                  value={password}
                  onChange={(e) => {
                    setPassword(e.target.value);
                    if (Object.keys(clientErrors).length > 0) {
                      validateStaff(email, e.target.value);
                    }
                  }}
                  onBlur={() => validateStaff(email, password)}
                  placeholder={t(locale, "auth.passwordPlaceholder")}
                  aria-invalid={Boolean(fieldErr("password"))}
                />
                {fieldErr("password") && (
                  <p className="text-xs text-[var(--dharti-status-overdue-fg)]">
                    {fieldErr("password")}
                  </p>
                )}
              </div>

              <Button type="submit" className="w-full" disabled={staffPending}>
                {staffPending ? t(locale, "auth.signingIn") : t(locale, "auth.signIn")}
              </Button>
            </form>
          )}

          {/* Tab 2: Operator (Phone + PIN) */}
          {tab === "operator" && (
            <form action={opAction} className="space-y-4" noValidate>
              <div className="space-y-1.5">
                <Label htmlFor="op-phone">{t(locale, "auth.phone")}</Label>
                <Input
                  id="op-phone"
                  name="phone"
                  type="tel"
                  inputMode="numeric"
                  autoComplete="tel"
                  value={opPhone}
                  onChange={(e) => {
                    setOpPhone(e.target.value);
                    if (Object.keys(clientErrors).length > 0) {
                      validateOperator(e.target.value, opPin);
                    }
                  }}
                  onBlur={() => validateOperator(opPhone, opPin)}
                  placeholder={t(locale, "auth.phonePlaceholder")}
                  aria-invalid={Boolean(fieldErr("phone"))}
                />
                {fieldErr("phone") && (
                  <p className="text-xs text-[var(--dharti-status-overdue-fg)]">
                    {fieldErr("phone")}
                  </p>
                )}
              </div>

              <div className="space-y-1.5">
                <Label htmlFor="op-pin">{t(locale, "auth.pin")}</Label>
                <Input
                  id="op-pin"
                  name="pin"
                  type="password"
                  inputMode="numeric"
                  value={opPin}
                  onChange={(e) => {
                    setOpPin(e.target.value);
                    if (Object.keys(clientErrors).length > 0) {
                      validateOperator(opPhone, e.target.value);
                    }
                  }}
                  onBlur={() => validateOperator(opPhone, opPin)}
                  placeholder={t(locale, "auth.pinPlaceholder")}
                  aria-invalid={Boolean(fieldErr("pin"))}
                />
                {fieldErr("pin") && (
                  <p className="text-xs text-[var(--dharti-status-overdue-fg)]">
                    {fieldErr("pin")}
                  </p>
                )}
              </div>

              <Button type="submit" className="w-full" disabled={opPending}>
                {opPending ? t(locale, "auth.signingIn") : t(locale, "auth.signIn")}
              </Button>
            </form>
          )}

          {/* Tab 3: Farmer (Phone + clearly labelled Demo OTP) */}
          {tab === "farmer" && (
            <form action={farmerAction} className="space-y-4" noValidate>
              <div className="space-y-1.5">
                <Label htmlFor="farmer-phone">{t(locale, "auth.phone")}</Label>
                <div className="flex gap-2">
                  <Input
                    id="farmer-phone"
                    name="phone"
                    type="tel"
                    inputMode="numeric"
                    value={farmerPhone}
                    onChange={(e) => {
                      setFarmerPhone(e.target.value);
                      setFarmerId("");
                      setCandidates([]);
                    }}
                    placeholder={t(locale, "auth.phonePlaceholder")}
                    aria-invalid={Boolean(fieldErr("phone"))}
                  />
                  <Button
                    type="button"
                    variant="secondary"
                    onClick={handleRequestOtp}
                    disabled={otpPending}
                    className="shrink-0"
                  >
                    {demoOtp ? t(locale, "auth.resendOtp") : t(locale, "auth.sendOtp")}
                  </Button>
                </div>
                {fieldErr("phone") && (
                  <p className="text-xs text-[var(--dharti-status-overdue-fg)]">
                    {fieldErr("phone")}
                  </p>
                )}
              </div>

              {candidates.length > 1 && (
                <div className="space-y-2 rounded-md border border-[var(--dharti-divider)] bg-[var(--dharti-surface-muted)] p-3">
                  <p className="text-xs font-medium text-[var(--dharti-text)]">
                    {t(locale, "auth.selectFamilyMember")}
                  </p>
                  <div className="flex flex-wrap gap-2">
                    {candidates.map((c) => (
                      <Button
                        key={c.id}
                        type="button"
                        size="sm"
                        variant={farmerId === c.id ? "primary" : "outline"}
                        onClick={() => setFarmerId(c.id)}
                      >
                        <UserCheck className="h-3.5 w-3.5" aria-hidden="true" />
                        {c.name} ({c.village_id})
                      </Button>
                    ))}
                  </div>
                </div>
              )}

              <input type="hidden" name="farmerId" value={farmerId} />

              {otpError && (
                <p role="alert" className="text-xs text-[var(--dharti-status-overdue-fg)]">
                  {otpError}
                </p>
              )}

              {demoOtp && (
                <div
                  role="status"
                  className="rounded-md border border-[var(--dharti-accent)] bg-[var(--dharti-accent-soft)] p-3"
                >
                  <p className="text-xs font-semibold text-[var(--dharti-accent)]">
                    {t(locale, "auth.demoOtpNotice")}
                  </p>
                  <p className="mt-1 font-mono text-xl font-bold tracking-widest text-[var(--dharti-text)]">
                    {demoOtp.code}
                  </p>
                  <p className="mt-0.5 text-xs text-[var(--dharti-text-muted)]">
                    {t(locale, "auth.demoOtpExpires")}
                  </p>
                </div>
              )}

              <div className="space-y-1.5">
                <Label htmlFor="farmer-otp">{t(locale, "auth.otp")}</Label>
                <Input
                  id="farmer-otp"
                  name="otp"
                  type="text"
                  inputMode="numeric"
                  maxLength={6}
                  value={farmerOtp}
                  onChange={(e) => {
                    setFarmerOtp(e.target.value);
                    if (Object.keys(clientErrors).length > 0) {
                      validateFarmer(farmerPhone, e.target.value);
                    }
                  }}
                  onBlur={() => validateFarmer(farmerPhone, farmerOtp)}
                  placeholder={t(locale, "auth.otpPlaceholder")}
                  aria-invalid={Boolean(fieldErr("otp"))}
                />
                {fieldErr("otp") && (
                  <p className="text-xs text-[var(--dharti-status-overdue-fg)]">
                    {fieldErr("otp")}
                  </p>
                )}
              </div>

              <Button type="submit" className="w-full" disabled={farmerPending}>
                {farmerPending ? t(locale, "auth.signingIn") : t(locale, "auth.signIn")}
              </Button>
            </form>
          )}
        </CardContent>
      </Card>

      {/* Seeded demo accounts helper (listed on login page in demo mode per README) */}
      {demoMode && (
        <Card className="mt-4 w-full max-w-md">
          <CardHeader className="pb-2">
            <CardTitle className="text-sm">{t(locale, "auth.demoAccountsTitle")}</CardTitle>
            <CardDescription className="text-xs">
              {t(locale, "auth.demoAccountsNote")}
            </CardDescription>
          </CardHeader>
          <CardContent className="space-y-2 text-xs">
            {[
              { role: "owner", id: "owner@dharti.test", target: "staff" as const },
              { role: "store_manager", id: "store_manager@dharti.test", target: "staff" as const },
              { role: "mechanic", id: "mechanic@dharti.test", target: "staff" as const },
              { role: "operator", id: "9000000100", target: "operator" as const },
              { role: "farmer", id: "9000000000", target: "farmer" as const },
            ].map((acct) => (
              <div
                key={acct.role}
                className="flex items-center justify-between gap-2 rounded-md border border-[var(--dharti-divider)] bg-[var(--dharti-surface-muted)] px-3 py-2"
              >
                <div className="min-w-0">
                  <span className="font-medium text-[var(--dharti-text)]">
                    {t(locale, `roles.${acct.role}`)}
                  </span>
                  <span className="ml-2 font-mono text-[var(--dharti-text-muted)]">
                    {acct.id}
                  </span>
                </div>
                <Button
                  type="button"
                  size="sm"
                  variant="outline"
                  onClick={() => {
                    switchTab(acct.target);
                    if (acct.target === "staff") {
                      setEmail(acct.id);
                    } else if (acct.target === "operator") {
                      setOpPhone(acct.id);
                    } else {
                      setFarmerPhone(acct.id);
                    }
                  }}
                >
                  {t(locale, "auth.fill")}
                </Button>
              </div>
            ))}
          </CardContent>
        </Card>
      )}
    </div>
  );
}
