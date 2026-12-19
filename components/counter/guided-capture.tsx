"use client";

import { useEffect, useRef, useState } from "react";
import {
  AlertTriangle,
  Camera,
  CheckCircle2,
  Film,
  Loader2,
  RotateCcw,
  Square,
  Trash2,
  Upload,
} from "lucide-react";
import {
  type CapturePhase,
  type CaptureTemplate,
  type CapturedStepRecord,
  type OldMarkBox,
} from "@/components/counter/templates";
import { Button } from "@/components/ui/button";
import { cn } from "@/components/ui/cn";
import { type Locale, t } from "@/lib/i18n";

export interface GuidedCaptureProps {
  locale: Locale;
  bookingId: string;
  assetId: string;
  assetModel: string;
  phase: CapturePhase;
  template: CaptureTemplate;
  initialSteps?: Record<string, CapturedStepRecord>;
  onStepsChange?: (completedIds: string[]) => void;
}

interface LocalPreview {
  keyframeUrl: string | null;
  clipBlob: Blob | null;
  keyframeBlob: Blob | null;
  durationSec: number;
  isFixture: boolean;
  oldMarks: OldMarkBox[];
  saved: boolean;
}

export function GuidedCapture({
  locale,
  bookingId,
  assetId,
  assetModel,
  phase,
  template,
  initialSteps = {},
  onStepsChange,
}: GuidedCaptureProps) {
  const [activeIndex, setActiveIndex] = useState(0);
  const [savedMap, setSavedMap] = useState<Record<string, CapturedStepRecord>>(initialSteps);
  const [previews, setPreviews] = useState<Record<string, LocalPreview>>({});
  const [cameraOn, setCameraOn] = useState(false);
  const [recording, setRecording] = useState(false);
  const [elapsedSec, setElapsedSec] = useState(0);
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [dragStart, setDragStart] = useState<{ x: number; y: number } | null>(null);

  const videoRef = useRef<HTMLVideoElement | null>(null);
  const streamRef = useRef<MediaStream | null>(null);
  const recorderRef = useRef<MediaRecorder | null>(null);
  const chunksRef = useRef<Blob[]>([]);
  const timerRef = useRef<ReturnType<typeof setInterval> | null>(null);
  const startedAtRef = useRef<number>(0);
  const fixtureInputRef = useRef<HTMLInputElement | null>(null);
  const saveQueueRef = useRef<Promise<void>>(Promise.resolve());

  const step = template.steps[activeIndex];
  const currentPreview = previews[step.id];
  const isStepSaved = Boolean(savedMap[step.id] || currentPreview?.saved);

  useEffect(() => {
    onStepsChange?.(Object.keys(savedMap));
  }, [savedMap, onStepsChange]);

  function stopCamera() {
    if (timerRef.current) {
      clearInterval(timerRef.current);
      timerRef.current = null;
    }
    if (recorderRef.current && recorderRef.current.state !== "inactive") {
      try {
        recorderRef.current.stop();
      } catch {
        // Ignore stop errors.
      }
    }
    streamRef.current?.getTracks().forEach((track) => track.stop());
    streamRef.current = null;
    setCameraOn(false);
    setRecording(false);
  }

  useEffect(() => {
    return () => {
      stopCamera();
    };
  }, []);

  async function openCamera() {
    setError(null);
    try {
      const stream = await navigator.mediaDevices.getUserMedia({
        video: { facingMode: "environment", width: { ideal: 640 }, height: { ideal: 480 } },
        audio: false,
      });
      streamRef.current = stream;
      setCameraOn(true);
      requestAnimationFrame(() => {
        if (videoRef.current) {
          videoRef.current.srcObject = stream;
          void videoRef.current.play();
        }
      });
    } catch {
      setError(t(locale, "counter.cameraDenied"));
    }
  }

  function extractKeyframeFromVideo(videoEl: HTMLVideoElement): Promise<Blob | null> {
    return new Promise((resolve) => {
      const w = videoEl.videoWidth || 640;
      const h = videoEl.videoHeight || 480;
      const canvas = document.createElement("canvas");
      canvas.width = w;
      canvas.height = h;
      const ctx = canvas.getContext("2d");
      if (!ctx) {
        resolve(null);
        return;
      }
      ctx.drawImage(videoEl, 0, 0, w, h);
      canvas.toBlob((blob) => resolve(blob), "image/png");
    });
  }

  function persistStep(
    stepId: string,
    clipBlob: Blob | null,
    keyframeBlob: Blob | null,
    durationSec: number,
    isFixture: boolean,
    oldMarks: OldMarkBox[],
  ): Promise<void> {
    const run = async () => {
      setSaving(true);
      setError(null);
      try {
        const fd = new FormData();
        fd.set("bookingId", bookingId);
        fd.set("assetId", assetId);
        fd.set("assetModel", assetModel);
        fd.set("phase", phase);
        fd.set("templateVersion", String(template.version));
        fd.set("stepId", stepId);
        fd.set("durationSec", String(durationSec));
        fd.set("isFixture", String(isFixture));
        fd.set("oldMarks", JSON.stringify(oldMarks));
        if (clipBlob) {
          const ext = clipBlob.type.includes("mp4") ? "mp4" : "webm";
          fd.set("clip", new File([clipBlob], `${stepId}.${ext}`, { type: clipBlob.type || "video/webm" }));
        }
        if (keyframeBlob) {
          fd.set(
            "keyframe",
            new File([keyframeBlob], `${stepId}.png`, { type: keyframeBlob.type || "image/png" }),
          );
        }

        const response = await fetch("/counter/evidence", { method: "POST", body: fd });
        const res = (await response.json()) as {
          ok: boolean;
          error?: string;
          data?: Record<string, unknown>;
        };
        if (!response.ok || !res.ok) {
          setError(res.error ?? t(locale, "errors.unknown"));
          return;
        }

        const nowIso = new Date().toISOString();
        setSavedMap((prev) => ({
          ...prev,
          [stepId]: {
            stepId,
            clipPath: (res.data?.clipPath as string | null) ?? null,
            keyframePath: (res.data?.keyframePath as string | null) ?? null,
            mimeType: clipBlob?.type ?? keyframeBlob?.type ?? "video/webm",
            durationSec,
            isFixture,
            oldMarks,
            capturedAt: nowIso,
          },
        }));
        setPreviews((prev) => ({
          ...prev,
          [stepId]: {
            ...(prev[stepId] ?? {
              keyframeUrl: null,
              clipBlob,
              keyframeBlob,
              durationSec,
              isFixture,
              oldMarks,
            }),
            oldMarks,
            saved: true,
          },
        }));
      } finally {
        setSaving(false);
      }
    };

    const next = saveQueueRef.current.then(run, run);
    saveQueueRef.current = next;
    return next;
  }

  function startRecording() {
    if (!streamRef.current || !videoRef.current) return;
    setError(null);
    chunksRef.current = [];

    const candidates = ["video/webm;codecs=vp8", "video/webm", "video/mp4"];
    const supported =
      typeof MediaRecorder.isTypeSupported === "function"
        ? candidates.find((c) => MediaRecorder.isTypeSupported(c))
        : undefined;

    const recorder = supported
      ? new MediaRecorder(streamRef.current, { mimeType: supported })
      : new MediaRecorder(streamRef.current);
    const activeMime = recorder.mimeType || supported || "video/webm";
    recorderRef.current = recorder;
    startedAtRef.current = Date.now();
    setElapsedSec(0);
    setRecording(true);

    recorder.ondataavailable = (ev) => {
      if (ev.data.size > 0) chunksRef.current.push(ev.data);
    };

    recorder.onstop = async () => {
      if (timerRef.current) {
        clearInterval(timerRef.current);
        timerRef.current = null;
      }
      setRecording(false);
      const durationSec = (Date.now() - startedAtRef.current) / 1000;
      if (durationSec < step.minSeconds) {
        setError(
          t(locale, "counter.clipTooShort", {
            seconds: durationSec.toFixed(1),
            min: step.minSeconds,
          }),
        );
        return;
      }

      const clipBlob = new Blob(chunksRef.current, { type: activeMime });
      const keyframeBlob = videoRef.current
        ? await extractKeyframeFromVideo(videoRef.current)
        : null;
      const keyframeUrl = keyframeBlob ? URL.createObjectURL(keyframeBlob) : null;

      setPreviews((prev) => ({
        ...prev,
        [step.id]: {
          keyframeUrl,
          clipBlob,
          keyframeBlob,
          durationSec,
          isFixture: false,
          oldMarks: [],
          saved: false,
        },
      }));
      await persistStep(step.id, clipBlob, keyframeBlob, durationSec, false, []);
    };

    recorder.start(250);
    timerRef.current = setInterval(() => {
      const secs = Math.floor((Date.now() - startedAtRef.current) / 1000);
      setElapsedSec(secs);
      if (secs >= step.maxSeconds && recorder.state === "recording") {
        recorder.stop();
      }
    }, 250);
  }

  function stopRecording() {
    if (recorderRef.current && recorderRef.current.state === "recording") {
      recorderRef.current.stop();
    }
  }

  async function handleFixtureUpload(file: File | undefined) {
    if (!file) return;
    setError(null);
    const isImage = file.type.startsWith("image/");
    let keyframeBlob: Blob | null = null;
    let durationSec = 4;

    if (isImage) {
      keyframeBlob = file;
    } else if (file.type.startsWith("video/")) {
      const url = URL.createObjectURL(file);
      try {
        const vid = document.createElement("video");
        vid.muted = true;
        vid.playsInline = true;
        vid.src = url;
        await new Promise<void>((resolve) => {
          vid.onloadeddata = () => resolve();
          vid.onerror = () => resolve();
        });
        durationSec = Number.isFinite(vid.duration) && vid.duration > 0 ? vid.duration : 4;
        keyframeBlob = await extractKeyframeFromVideo(vid);
      } finally {
        URL.revokeObjectURL(url);
      }
    }

    const keyframeUrl = keyframeBlob ? URL.createObjectURL(keyframeBlob) : null;
    setPreviews((prev) => ({
      ...prev,
      [step.id]: {
        keyframeUrl,
        clipBlob: isImage ? null : file,
        keyframeBlob,
        durationSec,
        isFixture: true,
        oldMarks: [],
        saved: false,
      },
    }));
    await persistStep(step.id, isImage ? null : file, keyframeBlob, durationSec, true, []);
  }

  function handleOverlayPointerDown(e: React.PointerEvent<HTMLDivElement>) {
    if (saving || phase !== "checkout" || !currentPreview?.keyframeUrl) return;
    const rect = e.currentTarget.getBoundingClientRect();
    const x = Math.min(1, Math.max(0, (e.clientX - rect.left) / rect.width));
    const y = Math.min(1, Math.max(0, (e.clientY - rect.top) / rect.height));
    setDragStart({ x, y });
  }

  function handleOverlayPointerUp(e: React.PointerEvent<HTMLDivElement>) {
    if (saving || !dragStart || phase !== "checkout" || !currentPreview) return;
    const rect = e.currentTarget.getBoundingClientRect();
    const endX = Math.min(1, Math.max(0, (e.clientX - rect.left) / rect.width));
    const endY = Math.min(1, Math.max(0, (e.clientY - rect.top) / rect.height));
    const x = Math.min(dragStart.x, endX);
    const y = Math.min(dragStart.y, endY);
    const w = Math.abs(endX - dragStart.x);
    const h = Math.abs(endY - dragStart.y);
    setDragStart(null);
    if (w < 0.03 || h < 0.03) return;

    const nextMarks: OldMarkBox[] = [...currentPreview.oldMarks, { x, y, w, h }];
    setPreviews((prev) => ({
      ...prev,
      [step.id]: { ...currentPreview, oldMarks: nextMarks, saved: false },
    }));
    void persistStep(
      step.id,
      currentPreview.clipBlob,
      currentPreview.keyframeBlob,
      currentPreview.durationSec,
      currentPreview.isFixture,
      nextMarks,
    );
  }

  function clearOldMarks() {
    if (saving || !currentPreview) return;
    setPreviews((prev) => ({
      ...prev,
      [step.id]: { ...currentPreview, oldMarks: [], saved: false },
    }));
    void persistStep(
      step.id,
      currentPreview.clipBlob,
      currentPreview.keyframeBlob,
      currentPreview.durationSec,
      currentPreview.isFixture,
      [],
    );
  }

  return (
    <div className="space-y-4">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <span className="inline-flex items-center gap-1.5 rounded-full bg-dharti-primary-soft px-2.5 py-1 text-xs font-medium text-dharti-primary">
          <Film className="h-3.5 w-3.5" aria-hidden="true" />
          {t(locale, "counter.templateLabel", { version: template.version })}
        </span>
        <span className="text-xs font-medium text-dharti-text-muted">
          {t(locale, "counter.stepCounter", {
            current: activeIndex + 1,
            total: template.steps.length,
          })}
        </span>
      </div>

      {/* Step selector strip */}
      <div className="flex gap-2 overflow-x-auto pb-1">
        {template.steps.map((item, idx) => {
          const done = Boolean(savedMap[item.id]);
          const active = idx === activeIndex;
          return (
            <button
              key={item.id}
              type="button"
              onClick={() => setActiveIndex(idx)}
              className={cn(
                "flex min-h-[40px] shrink-0 items-center gap-1.5 rounded-md border px-3 py-1.5 text-xs font-medium transition-colors",
                active
                  ? "border-dharti-primary bg-dharti-primary text-white"
                  : done
                    ? "border-dharti-accent/40 bg-dharti-accent-soft text-dharti-accent"
                    : "border-dharti-divider bg-white text-dharti-text hover:bg-dharti-surface-muted",
              )}
            >
              {done && <CheckCircle2 className="h-3.5 w-3.5" aria-hidden="true" />}
              <span>
                {idx + 1}. {t(locale, item.labelKey)}
              </span>
            </button>
          );
        })}
      </div>

      {/* Active step card */}
      <div className="rounded-lg border border-dharti-divider bg-white p-4 space-y-3">
        <div className="flex flex-wrap items-start justify-between gap-2">
          <div>
            <h3 className="text-base font-semibold text-dharti-text">
              {t(locale, step.labelKey)}
            </h3>
            <p className="mt-1 text-sm text-dharti-text-muted">{t(locale, step.hintKey)}</p>
          </div>
          <div className="flex items-center gap-1.5">
            <span className="rounded bg-dharti-surface-muted px-2 py-0.5 text-xs font-medium text-dharti-text-muted">
              {t(locale, "counter.durationGuide")}
            </span>
            {step.required && (
              <span className="rounded bg-dharti-primary-soft px-2 py-0.5 text-xs font-medium text-dharti-primary">
                {t(locale, "counter.requiredStep")}
              </span>
            )}
          </div>
        </div>

        {step.functionalCheck && (
          <div className="flex items-start gap-2 rounded-md border border-amber-200 bg-amber-50 p-2.5 text-xs text-amber-900">
            <AlertTriangle className="h-4 w-4 shrink-0 mt-0.5 text-amber-600" aria-hidden="true" />
            <span>{t(locale, "counter.sprayTestNote")}</span>
          </div>
        )}

        {/* Camera viewfinder */}
        {cameraOn && (
          <div className="relative overflow-hidden rounded-md border border-dharti-divider bg-black">
            <video
              ref={videoRef}
              muted
              playsInline
              className="aspect-[4/3] w-full object-cover"
            />
            {recording && (
              <div className="absolute right-2 top-2 inline-flex items-center gap-1.5 rounded-full bg-red-600 px-2.5 py-1 text-xs font-semibold text-white">
                <span className="h-2 w-2 rounded-full bg-white animate-pulse" />
                {elapsedSec}s / {step.maxSeconds}s
              </div>
            )}
          </div>
        )}

        {/* Keyframe preview + checkout old-mark box annotation */}
        {currentPreview?.keyframeUrl && (
          <div className="space-y-2">
            <div className="flex flex-wrap items-center justify-between gap-2">
              {currentPreview.isFixture && (
                <span className="inline-flex items-center gap-1 rounded-full bg-amber-100 px-2.5 py-0.5 text-xs font-medium text-amber-900">
                  {t(locale, "counter.fixtureBadge")}
                </span>
              )}
              {phase === "checkout" && currentPreview.oldMarks.length > 0 && (
                <Button type="button" variant="ghost" size="sm" onClick={clearOldMarks}>
                  <Trash2 className="h-3.5 w-3.5" aria-hidden="true" />
                  {t(locale, "counter.clearOldMarks", { count: currentPreview.oldMarks.length })}
                </Button>
              )}
            </div>

            <div className="flex justify-center rounded-md border border-dharti-divider bg-black/5">
              <div
                onPointerDown={handleOverlayPointerDown}
                onPointerUp={handleOverlayPointerUp}
                className={cn(
                  "relative inline-block overflow-hidden select-none",
                  phase === "checkout" && "cursor-crosshair touch-none",
                )}
              >
                {/* eslint-disable-next-line @next/next/no-img-element */}
                <img
                  src={currentPreview.keyframeUrl}
                  alt={t(locale, step.labelKey)}
                  className="block max-h-64 max-w-full w-auto h-auto"
                  draggable={false}
                />
                {currentPreview.oldMarks.map((box, idx) => (
                  <div
                    key={idx}
                    style={{
                      left: `${box.x * 100}%`,
                      top: `${box.y * 100}%`,
                      width: `${box.w * 100}%`,
                      height: `${box.h * 100}%`,
                    }}
                    className="pointer-events-none absolute border-2 border-amber-500 bg-amber-400/20"
                  />
                ))}
              </div>
            </div>

            {phase === "checkout" && (
              <p className="text-xs text-dharti-text-muted">
                {t(locale, "counter.oldMarksHint")}
              </p>
            )}
          </div>
        )}

        {error && (
          <p role="alert" className="rounded-md bg-red-50 px-3 py-2 text-xs text-red-700">
            {error}
          </p>
        )}

        {saving && (
          <div className="flex items-center gap-2 text-xs text-dharti-text-muted">
            <Loader2 className="h-4 w-4 animate-spin text-dharti-primary" aria-hidden="true" />
            {t(locale, "counter.savingClip")}
          </div>
        )}

        {isStepSaved && !saving && (
          <div className="flex items-center gap-1.5 text-xs font-medium text-dharti-accent">
            <CheckCircle2 className="h-4 w-4" aria-hidden="true" />
            {t(locale, "counter.clipSaved")}
            {savedMap[step.id]?.isFixture ? ` · ${t(locale, "counter.fixtureBadge")}` : ""}
          </div>
        )}

        {/* Controls */}
        <div className="flex flex-wrap items-center gap-2 pt-1">
          {!cameraOn ? (
            <Button type="button" variant="secondary" onClick={() => void openCamera()}>
              <Camera className="h-4 w-4" aria-hidden="true" />
              {isStepSaved ? t(locale, "counter.retake") : t(locale, "counter.startCamera")}
            </Button>
          ) : recording ? (
            <Button type="button" variant="destructive" onClick={stopRecording}>
              <Square className="h-4 w-4" aria-hidden="true" />
              {t(locale, "counter.recordStop", { seconds: elapsedSec })}
            </Button>
          ) : (
            <>
              <Button type="button" variant="primary" onClick={startRecording}>
                <Film className="h-4 w-4" aria-hidden="true" />
                {t(locale, "counter.recordStart")}
              </Button>
              <Button type="button" variant="ghost" onClick={stopCamera}>
                <RotateCcw className="h-4 w-4" aria-hidden="true" />
                {t(locale, "counter.stopCamera")}
              </Button>
            </>
          )}

          <input
            ref={fixtureInputRef}
            type="file"
            accept="video/webm,video/mp4,image/png,image/jpeg,image/webp"
            className="hidden"
            onChange={(e) => {
              const f = e.target.files?.[0];
              e.target.value = "";
              void handleFixtureUpload(f);
            }}
          />
          <Button
            type="button"
            variant="outline"
            disabled={saving}
            onClick={() => fixtureInputRef.current?.click()}
          >
            <Upload className="h-4 w-4" aria-hidden="true" />
            {t(locale, "counter.uploadFixture")}
          </Button>
        </div>
      </div>
    </div>
  );
}
