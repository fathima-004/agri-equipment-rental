"use client";

import { useState, useTransition } from "react";
import { useRouter } from "next/navigation";
import { CheckCircle2, ShieldCheck } from "lucide-react";
import {
  completeHandoverAction,
  verifyFarmerKycAction,
} from "@/app/(counter)/counter/actions";
import { GuidedCapture } from "@/components/counter/guided-capture";
import { QrScanner } from "@/components/counter/qr-scanner";
import {
  type CaptureTemplate,
  type CapturedStepRecord,
  buildAssetQr,
  buildComponentQr,
  verifyScannedAsset,
  verifyScannedComponent,
} from "@/components/counter/templates";
import { Button } from "@/components/ui/button";
import { Card, CardContent, CardHeader, CardTitle } from "@/components/ui/card";
import { Input } from "@/components/ui/input";
import { formatRupeesFromPaise, type Locale, t } from "@/lib/i18n";

export interface CheckoutFlowProps {
  locale: Locale;
  bookingId: string;
  token: number;
  farmerId: string;
  farmerName: string;
  farmerKycVerified: boolean;
  farmerIdType: string | null;
  farmerIdLastFour: string | null;
  assetId: string;
  assetModel: string;
  depositPaise: string;
  ratePaise: string;
  template: CaptureTemplate;
  initialSteps: Record<string, CapturedStepRecord>;
}

const KYC_TYPES = ["VOTER", "RATION", "AADHAAR", "KCC", "DRIVING_LICENCE", "PAN"] as const;

export function CheckoutFlow({
  locale,
  bookingId,
  token,
  farmerId,
  farmerName,
  farmerKycVerified,
  farmerIdType,
  farmerIdLastFour,
  assetId,
  assetModel,
  depositPaise,
  ratePaise,
  template,
  initialSteps,
}: CheckoutFlowProps) {
  const router = useRouter();
  const [isPending, startTransition] = useTransition();

  // Step 1: QR verification (asset + paired components)
  const [assetMatched, setAssetMatched] = useState(false);
  const [componentsMatched, setComponentsMatched] = useState<Record<string, boolean>>({});

  // Step 2: First-visit KYC
  const [kycDone, setKycDone] = useState(farmerKycVerified);
  const [idType, setIdType] = useState<string>(farmerIdType ?? "VOTER");
  const [idLastFour, setIdLastFour] = useState(farmerIdLastFour ?? "");
  const [consent, setConsent] = useState(false);
  const [kycError, setKycError] = useState<string | null>(null);

  // Step 3: Guided capture completion
  const [completedStepIds, setCompletedStepIds] = useState<string[]>(Object.keys(initialSteps));

  // Step 4: Handover
  const [acknowledged, setAcknowledged] = useState(false);
  const [handoverError, setHandoverError] = useState<string | null>(null);
  const [handoverSuccess, setHandoverSuccess] = useState(false);

  const allQrVerified =
    assetMatched && template.components.every((c) => Boolean(componentsMatched[c]));

  const allRequiredStepsDone = template.steps
    .filter((s) => s.required)
    .every((s) => completedStepIds.includes(s.id));

  function handleSaveKyc(e: React.FormEvent) {
    e.preventDefault();
    setKycError(null);
    startTransition(async () => {
      const res = await verifyFarmerKycAction({
        farmerId,
        idType,
        idLastFour,
        consent,
      });
      if (!res.ok) {
        setKycError(res.error ?? t(locale, "errors.unknown"));
        return;
      }
      setKycDone(true);
    });
  }

  function handleHandover() {
    setHandoverError(null);
    if (!allQrVerified) {
      setHandoverError(t(locale, "counter.completeQrFirst"));
      return;
    }
    if (!kycDone) {
      setHandoverError(t(locale, "counter.completeKycFirst"));
      return;
    }
    if (!allRequiredStepsDone) {
      setHandoverError(t(locale, "counter.completeAllSteps"));
      return;
    }
    startTransition(async () => {
      const res = await completeHandoverAction({
        bookingId,
        assetId,
        templateVersion: template.version,
        acknowledged,
      });
      if (!res.ok) {
        setHandoverError(res.error ?? t(locale, "errors.unknown"));
        return;
      }
      setHandoverSuccess(true);
      router.push("/counter");
      router.refresh();
    });
  }

  return (
    <div className="mx-auto max-w-2xl space-y-5">
      {/* Summary bar */}
      <div className="rounded-lg border border-dharti-divider bg-white p-4 flex flex-wrap items-center justify-between gap-3">
        <div>
          <span className="font-mono text-xs font-semibold text-dharti-primary">#{token}</span>
          <h2 className="text-base font-semibold text-dharti-text">{farmerName}</h2>
          <p className="text-xs text-dharti-text-muted">
            {assetModel} · <span className="font-mono">{assetId}</span>
          </p>
        </div>
        <div className="text-right text-xs">
          <div className="text-dharti-text-muted">{t(locale, "counter.depositLabel")}</div>
          <div className="text-base font-semibold tabular-nums text-dharti-text">
            {formatRupeesFromPaise(BigInt(depositPaise))}
          </div>
          <div className="text-dharti-text-muted">
            {t(locale, "counter.dailyRateLabel")}: {formatRupeesFromPaise(BigInt(ratePaise))}
          </div>
        </div>
      </div>

      {/* Step 1: QR scan unit + components */}
      <Card>
        <CardHeader>
          <CardTitle>{t(locale, "counter.stepQr")}</CardTitle>
        </CardHeader>
        <CardContent className="space-y-3">
          <QrScanner
            locale={locale}
            label={`${t(locale, "counter.expectedAsset")}: ${assetModel}`}
            expectedPayload={buildAssetQr(assetId)}
            matched={assetMatched}
            onScan={(raw) => {
              const res = verifyScannedAsset(raw, assetId);
              if (res.ok) setAssetMatched(true);
              return res;
            }}
          />
          {template.components.map((comp) => (
            <QrScanner
              key={comp}
              locale={locale}
              label={`${t(locale, "counter.expectedComponent")}: ${comp}`}
              expectedPayload={buildComponentQr(assetId, comp)}
              matched={Boolean(componentsMatched[comp])}
              onScan={(raw) => {
                const res = verifyScannedComponent(raw, assetId, comp);
                if (res.ok) {
                  setComponentsMatched((prev) => ({ ...prev, [comp]: true }));
                }
                return res;
              }}
            />
          ))}
        </CardContent>
      </Card>

      {/* Step 2: First-visit KYC */}
      <Card>
        <CardHeader>
          <CardTitle>{t(locale, "counter.stepKyc")}</CardTitle>
        </CardHeader>
        <CardContent>
          {kycDone ? (
            <div className="flex items-center gap-2 rounded-md bg-dharti-accent-soft px-3 py-2.5 text-sm font-medium text-dharti-accent">
              <ShieldCheck className="h-4 w-4 shrink-0" aria-hidden="true" />
              <span>
                {t(locale, "counter.kycAlreadyVerified")} ({idType} · ****{idLastFour})
              </span>
            </div>
          ) : (
            <form onSubmit={handleSaveKyc} className="space-y-3">
              <p className="text-xs text-dharti-text-muted">{t(locale, "counter.kycNotice")}</p>
              <div className="grid grid-cols-1 gap-3 sm:grid-cols-2">
                <label className="block space-y-1 text-sm">
                  <span className="font-medium text-dharti-text">
                    {t(locale, "counter.kycIdType")}
                  </span>
                  <select
                    value={idType}
                    onChange={(e) => setIdType(e.target.value)}
                    className="h-11 w-full rounded-md border border-dharti-divider bg-white px-3 text-base text-dharti-text"
                  >
                    {KYC_TYPES.map((code) => (
                      <option key={code} value={code}>
                        {t(locale, `counter.kycTypes.${code}`)}
                      </option>
                    ))}
                  </select>
                </label>
                <label className="block space-y-1 text-sm">
                  <span className="font-medium text-dharti-text">
                    {t(locale, "counter.kycLastFour")}
                  </span>
                  <Input
                    inputMode="numeric"
                    maxLength={4}
                    pattern="\d{4}"
                    value={idLastFour}
                    onChange={(e) => setIdLastFour(e.target.value.replace(/\D/g, "").slice(0, 4))}
                    placeholder="1234"
                    required
                  />
                </label>
              </div>
              <label className="flex items-start gap-2.5 text-sm text-dharti-text cursor-pointer">
                <input
                  type="checkbox"
                  checked={consent}
                  onChange={(e) => setConsent(e.target.checked)}
                  className="mt-1 h-4 w-4 accent-dharti-primary"
                  required
                />
                <span>{t(locale, "counter.kycConsent")}</span>
              </label>
              {kycError && (
                <p role="alert" className="rounded-md bg-red-50 px-3 py-2 text-xs text-red-700">
                  {kycError}
                </p>
              )}
              <Button type="submit" variant="secondary" disabled={isPending}>
                {t(locale, "counter.kycSave")}
              </Button>
            </form>
          )}
        </CardContent>
      </Card>

      {/* Step 3: Guided Capture */}
      <Card>
        <CardHeader>
          <CardTitle>{t(locale, "counter.stepCapture")}</CardTitle>
        </CardHeader>
        <CardContent>
          <GuidedCapture
            locale={locale}
            bookingId={bookingId}
            assetId={assetId}
            assetModel={assetModel}
            phase="checkout"
            template={template}
            initialSteps={initialSteps}
            onStepsChange={setCompletedStepIds}
          />
        </CardContent>
      </Card>

      {/* Step 4: Deposit & Handover */}
      <Card>
        <CardHeader>
          <CardTitle>{t(locale, "counter.stepHandover")}</CardTitle>
        </CardHeader>
        <CardContent className="space-y-4">
          <label className="flex items-start gap-2.5 text-sm text-dharti-text cursor-pointer">
            <input
              type="checkbox"
              checked={acknowledged}
              onChange={(e) => setAcknowledged(e.target.checked)}
              className="mt-1 h-4 w-4 accent-dharti-primary"
            />
            <span>{t(locale, "counter.ackCheckbox")}</span>
          </label>

          {handoverError && (
            <p role="alert" className="rounded-md bg-red-50 px-3 py-2 text-xs text-red-700">
              {handoverError}
            </p>
          )}

          {handoverSuccess && (
            <div className="flex items-center gap-2 rounded-md bg-dharti-accent-soft px-3 py-2.5 text-sm font-medium text-dharti-accent">
              <CheckCircle2 className="h-4 w-4" aria-hidden="true" />
              {t(locale, "counter.handoverDone")}
            </div>
          )}

          <Button
            type="button"
            variant="primary"
            size="lg"
            className="w-full"
            disabled={isPending || !acknowledged}
            onClick={handleHandover}
          >
            {t(locale, "counter.handoverButton")}
          </Button>
        </CardContent>
      </Card>
    </div>
  );
}
