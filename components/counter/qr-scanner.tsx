"use client";

import { useEffect, useId, useRef, useState } from "react";
import { Camera, CheckCircle2, QrCode, ShieldAlert, X } from "lucide-react";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { type Locale, t } from "@/lib/i18n";

export interface QrScannerProps {
  locale: Locale;
  label: string;
  expectedPayload: string;
  matched: boolean;
  onScan: (rawPayload: string) => { ok: boolean; scanned: string; expected: string };
}

export function QrScanner({
  locale,
  label,
  expectedPayload,
  matched,
  onScan,
}: QrScannerProps) {
  const regionId = useId().replace(/:/g, "");
  const [cameraActive, setCameraActive] = useState(false);
  const [cameraError, setCameraError] = useState<string | null>(null);
  const [manualValue, setManualValue] = useState("");
  const [mismatch, setMismatch] = useState<{ scanned: string; expected: string } | null>(null);
  const scannerRef = useRef<{ stop: () => Promise<void>; clear: () => void } | null>(null);

  async function stopScanner() {
    const inst = scannerRef.current;
    scannerRef.current = null;
    if (inst) {
      try {
        await inst.stop();
      } catch {
        // Scanner may already be stopped.
      }
      try {
        inst.clear();
      } catch {
        // Ignore clear errors after unmount.
      }
    }
    setCameraActive(false);
  }

  useEffect(() => {
    return () => {
      void stopScanner();
    };
  }, []);

  function handlePayload(raw: string) {
    const trimmed = raw.trim();
    if (!trimmed) return;
    const result = onScan(trimmed);
    if (result.ok) {
      setMismatch(null);
      setManualValue(trimmed);
      void stopScanner();
    } else {
      setMismatch({ scanned: result.scanned, expected: result.expected });
    }
  }

  async function startCamera() {
    setCameraError(null);
    setCameraActive(true);
    try {
      const { Html5Qrcode } = await import("html5-qrcode");
      const scanner = new Html5Qrcode(regionId);
      scannerRef.current = scanner;
      await scanner.start(
        { facingMode: "environment" },
        { fps: 10, qrbox: { width: 220, height: 220 } },
        (decodedText) => {
          handlePayload(decodedText);
        },
        () => {
          // Ignore per-frame decode misses.
        },
      );
    } catch {
      await stopScanner();
      setCameraError(t(locale, "counter.cameraDenied"));
    }
  }

  return (
    <div className="rounded-lg border border-dharti-divider bg-white p-3 space-y-3">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <div className="min-w-0">
          <div className="flex items-center gap-2 text-sm font-semibold text-dharti-text">
            <QrCode className="h-4 w-4 shrink-0 text-dharti-primary" aria-hidden="true" />
            <span>{label}</span>
          </div>
          <p className="mt-0.5 font-mono text-xs text-dharti-text-muted break-all">
            {expectedPayload}
          </p>
        </div>
        {matched ? (
          <span className="inline-flex items-center gap-1.5 rounded-full bg-dharti-accent-soft px-2.5 py-1 text-xs font-medium text-dharti-accent">
            <CheckCircle2 className="h-3.5 w-3.5" aria-hidden="true" />
            {t(locale, "counter.scanMatched")}
          </span>
        ) : (
          <Button
            type="button"
            variant={cameraActive ? "outline" : "secondary"}
            size="sm"
            onClick={cameraActive ? () => void stopScanner() : () => void startCamera()}
          >
            {cameraActive ? (
              <>
                <X className="h-4 w-4" aria-hidden="true" />
                {t(locale, "counter.stopCamera")}
              </>
            ) : (
              <>
                <Camera className="h-4 w-4" aria-hidden="true" />
                {t(locale, "counter.startCamera")}
              </>
            )}
          </Button>
        )}
      </div>

      {cameraActive && (
        <div
          id={regionId}
          className="overflow-hidden rounded-md border border-dharti-divider bg-black/90 min-h-[220px]"
        />
      )}

      {cameraError && (
        <p className="rounded-md bg-amber-50 px-3 py-2 text-xs text-amber-800">{cameraError}</p>
      )}

      {mismatch && (
        <div
          role="alert"
          className="flex items-start gap-2 rounded-md border border-red-200 bg-red-50 p-3 text-xs text-red-800"
        >
          <ShieldAlert className="h-4 w-4 shrink-0 mt-0.5 text-red-600" aria-hidden="true" />
          <div>
            <p className="font-semibold">{t(locale, "counter.scanMismatch")}</p>
            <p className="mt-0.5">
              {t(locale, "counter.scanMismatchDetail", {
                scanned: mismatch.scanned,
                expected: mismatch.expected,
              })}
            </p>
          </div>
        </div>
      )}

      {!matched && (
        <div className="flex flex-col gap-2 sm:flex-row">
          <div className="flex-1">
            <label className="sr-only" htmlFor={`${regionId}-manual`}>
              {t(locale, "counter.manualQrLabel")}
            </label>
            <Input
              id={`${regionId}-manual`}
              value={manualValue}
              onChange={(e) => setManualValue(e.target.value)}
              onKeyDown={(e) => {
                if (e.key === "Enter") {
                  e.preventDefault();
                  handlePayload(manualValue);
                }
              }}
              placeholder={expectedPayload}
              aria-label={t(locale, "counter.manualQrLabel")}
            />
          </div>
          <Button
            type="button"
            variant="outline"
            onClick={() => handlePayload(manualValue)}
            disabled={!manualValue.trim()}
          >
            {t(locale, "counter.verifyQr")}
          </Button>
        </div>
      )}
    </div>
  );
}
