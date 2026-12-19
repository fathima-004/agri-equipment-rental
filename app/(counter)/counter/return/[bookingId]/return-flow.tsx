"use client";

import { useState, useTransition } from "react";
import Link from "next/link";
import { ArrowRight, CheckCircle2, Clock } from "lucide-react";
import { receiveToolNowAction } from "@/app/(counter)/counter/actions";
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
import { formatIST, type Locale, t } from "@/lib/i18n";

export interface ReturnFlowProps {
  locale: Locale;
  bookingId: string;
  token: number;
  farmerName: string;
  assetId: string;
  assetModel: string;
  dueAtIso: string;
  initialReceivedAtIso: string | null;
  template: CaptureTemplate;
  initialSteps: Record<string, CapturedStepRecord>;
}

export function ReturnFlow({
  locale,
  bookingId,
  token,
  farmerName,
  assetId,
  assetModel,
  dueAtIso,
  initialReceivedAtIso,
  template,
  initialSteps,
}: ReturnFlowProps) {
  const [isPending, startTransition] = useTransition();
  const [assetMatched, setAssetMatched] = useState(Boolean(initialReceivedAtIso));
  const [componentsMatched, setComponentsMatched] = useState<Record<string, boolean>>(() => {
    if (!initialReceivedAtIso) return {};
    return Object.fromEntries(template.components.map((c) => [c, true]));
  });
  const [receivedAtIso, setReceivedAtIso] = useState<string | null>(initialReceivedAtIso);
  const [receiveError, setReceiveError] = useState<string | null>(null);
  const [completedStepIds, setCompletedStepIds] = useState<string[]>(Object.keys(initialSteps));

  const allQrVerified =
    assetMatched && template.components.every((c) => Boolean(componentsMatched[c]));

  const allRequiredStepsDone = template.steps
    .filter((s) => s.required)
    .every((s) => completedStepIds.includes(s.id));

  function handleReceiveNow() {
    setReceiveError(null);
    if (!allQrVerified) {
      setReceiveError(t(locale, "counter.completeQrFirst"));
      return;
    }
    startTransition(async () => {
      const res = await receiveToolNowAction({ bookingId, assetId });
      if (!res.ok) {
        setReceiveError(res.error ?? t(locale, "errors.unknown"));
        return;
      }
      setReceivedAtIso(
        (res.data?.receivedAt as string | undefined) ?? new Date().toISOString(),
      );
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
          <div className="text-dharti-text-muted">{t(locale, "counter.colDue")}</div>
          <div className="font-medium text-dharti-text">
            {formatIST(new Date(dueAtIso), locale)}
          </div>
        </div>
      </div>

      {/* Step 1: Scan QR + Stop clock immediately */}
      <Card>
        <CardHeader>
          <CardTitle>{t(locale, "counter.returnStepQr")}</CardTitle>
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

          {receiveError && (
            <p role="alert" className="rounded-md bg-red-50 px-3 py-2 text-xs text-red-700">
              {receiveError}
            </p>
          )}

          {receivedAtIso ? (
            <div className="flex items-center gap-2 rounded-md bg-dharti-accent-soft px-3 py-2.5 text-sm font-medium text-dharti-accent">
              <CheckCircle2 className="h-4 w-4 shrink-0" aria-hidden="true" />
              <span>
                {t(locale, "counter.receivedAtLabel", {
                  time: formatIST(new Date(receivedAtIso), locale),
                })}
              </span>
            </div>
          ) : (
            <Button
              type="button"
              variant="secondary"
              size="lg"
              className="w-full"
              disabled={isPending || !allQrVerified}
              onClick={handleReceiveNow}
            >
              <Clock className="h-4 w-4" aria-hidden="true" />
              {t(locale, "counter.receiveNowButton")}
            </Button>
          )}
        </CardContent>
      </Card>

      {/* Step 2: Return Guided Capture (pinned to checkout template_version) */}
      <Card>
        <CardHeader>
          <CardTitle>{t(locale, "counter.returnStepCapture")}</CardTitle>
        </CardHeader>
        <CardContent>
          <GuidedCapture
            locale={locale}
            bookingId={bookingId}
            assetId={assetId}
            assetModel={assetModel}
            phase="return"
            template={template}
            initialSteps={initialSteps}
            onStepsChange={setCompletedStepIds}
          />
        </CardContent>
      </Card>

      {/* Step 3: Proceed to ORCH F5 inspection & settlement */}
      <Card>
        <CardHeader>
          <CardTitle>{t(locale, "counter.returnStepInspect")}</CardTitle>
        </CardHeader>
        <CardContent className="space-y-3">
          {!allRequiredStepsDone && (
            <p className="text-xs text-dharti-text-muted">
              {t(locale, "counter.completeAllSteps")}
            </p>
          )}
          {receivedAtIso ? (
            <Link
              href={`/counter/inspect/${bookingId}`}
              className="inline-flex min-h-[44px] w-full items-center justify-center gap-2 rounded-md bg-dharti-primary px-4 py-2 text-sm font-medium text-white hover:bg-dharti-primary-hover"
            >
              <span>{t(locale, "counter.openInspection")}</span>
              <ArrowRight className="h-4 w-4" aria-hidden="true" />
            </Link>
          ) : (
            <Button type="button" variant="outline" size="lg" className="w-full" disabled>
              {t(locale, "counter.openInspection")}
            </Button>
          )}
        </CardContent>
      </Card>
    </div>
  );
}
