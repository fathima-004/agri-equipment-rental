export type CapturePhase = "checkout" | "return";

export type ComponentKind = "BATTERY" | "CHARGER" | "STARTER";

export interface CaptureStep {
  id: string;
  labelKey: string;
  hintKey: string;
  minSeconds: number;
  maxSeconds: number;
  required: boolean;
  /** True when the step tests function (e.g. spray test) rather than surface diff. */
  functionalCheck?: boolean;
}

export interface CaptureTemplate {
  version: number;
  family: "sprayer" | "pump";
  components: ComponentKind[];
  steps: CaptureStep[];
}

export interface OldMarkBox {
  /** Normalized coordinates (0..1) relative to keyframe width/height. */
  x: number;
  y: number;
  w: number;
  h: number;
}

export interface CapturedStepRecord {
  stepId: string;
  clipPath: string | null;
  keyframePath: string | null;
  mimeType: string;
  durationSec: number;
  isFixture: boolean;
  oldMarks: OldMarkBox[];
  capturedAt: string;
}

export interface CaptureManifest {
  bookingId: string;
  assetId: string;
  phase: CapturePhase;
  templateFamily: "sprayer" | "pump";
  templateVersion: number;
  capturedBy: string;
  updatedAt: string;
  steps: Record<string, CapturedStepRecord>;
}

const SPRAYER_V1: CaptureTemplate = {
  version: 1,
  family: "sprayer",
  components: ["BATTERY", "CHARGER"],
  steps: [
    {
      id: "front_back",
      labelKey: "counter.steps.front_back",
      hintKey: "counter.steps.front_back_hint",
      minSeconds: 3,
      maxSeconds: 8,
      required: true,
    },
    {
      id: "tank_seams",
      labelKey: "counter.steps.tank_seams",
      hintKey: "counter.steps.tank_seams_hint",
      minSeconds: 3,
      maxSeconds: 8,
      required: true,
    },
    {
      id: "battery_charger",
      labelKey: "counter.steps.battery_charger",
      hintKey: "counter.steps.battery_charger_hint",
      minSeconds: 3,
      maxSeconds: 8,
      required: true,
    },
    {
      id: "hose_nozzle",
      labelKey: "counter.steps.hose_nozzle",
      hintKey: "counter.steps.hose_nozzle_hint",
      minSeconds: 3,
      maxSeconds: 8,
      required: true,
    },
    {
      id: "spray_test",
      labelKey: "counter.steps.spray_test",
      hintKey: "counter.steps.spray_test_hint",
      minSeconds: 3,
      maxSeconds: 8,
      required: true,
      functionalCheck: true,
    },
  ],
};

const PUMP_V1: CaptureTemplate = {
  version: 1,
  family: "pump",
  components: ["STARTER"],
  steps: [
    {
      id: "body_frame",
      labelKey: "counter.steps.body_frame",
      hintKey: "counter.steps.body_frame_hint",
      minSeconds: 3,
      maxSeconds: 8,
      required: true,
    },
    {
      id: "inlet_outlet",
      labelKey: "counter.steps.inlet_outlet",
      hintKey: "counter.steps.inlet_outlet_hint",
      minSeconds: 3,
      maxSeconds: 8,
      required: true,
    },
    {
      id: "power_cord",
      labelKey: "counter.steps.power_cord",
      hintKey: "counter.steps.power_cord_hint",
      minSeconds: 3,
      maxSeconds: 8,
      required: true,
    },
    {
      id: "dry_run_check",
      labelKey: "counter.steps.dry_run_check",
      hintKey: "counter.steps.dry_run_check_hint",
      minSeconds: 3,
      maxSeconds: 8,
      required: true,
      functionalCheck: true,
    },
  ],
};

export const CAPTURE_TEMPLATES: Record<"sprayer" | "pump", Record<number, CaptureTemplate>> = {
  sprayer: { 1: SPRAYER_V1 },
  pump: { 1: PUMP_V1 },
};

export function inferTemplateFamily(model: string): "sprayer" | "pump" {
  const lower = model.toLowerCase();
  if (lower.includes("pump")) return "pump";
  return "sprayer";
}

/** Return a pinned template version (return capture uses the exact checkout template_version). */
export function getCaptureTemplate(model: string, version = 1): CaptureTemplate {
  const family = inferTemplateFamily(model);
  return CAPTURE_TEMPLATES[family][version] ?? CAPTURE_TEMPLATES[family][1];
}

export function buildAssetQr(assetId: string): string {
  return `DHARTI:ASSET:${assetId}`;
}

export function buildComponentQr(assetId: string, component: ComponentKind): string {
  return `DHARTI:COMP:${assetId}:${component}`;
}

export type ParsedQr =
  | { kind: "asset"; assetId: string; raw: string }
  | { kind: "component"; assetId: string; component: string; raw: string }
  | { kind: "unknown"; raw: string };

export function parseQrPayload(input: string): ParsedQr {
  const raw = input.trim();
  const assetMatch = /^DHARTI:ASSET:([A-Za-z0-9_-]+)$/.exec(raw);
  if (assetMatch) {
    return { kind: "asset", assetId: assetMatch[1], raw };
  }
  const compMatch = /^DHARTI:COMP:([A-Za-z0-9_-]+):([A-Za-z0-9_-]+)$/.exec(raw);
  if (compMatch) {
    return { kind: "component", assetId: compMatch[1], component: compMatch[2].toUpperCase(), raw };
  }
  return { kind: "unknown", raw };
}

export function verifyScannedAsset(raw: string, expectedAssetId: string): {
  ok: boolean;
  scanned: string;
  expected: string;
} {
  const parsed = parseQrPayload(raw);
  const expected = buildAssetQr(expectedAssetId);
  const ok =
    (parsed.kind === "asset" && parsed.assetId === expectedAssetId) ||
    raw.trim() === expectedAssetId;
  return { ok, scanned: raw.trim(), expected };
}

export function verifyScannedComponent(
  raw: string,
  expectedAssetId: string,
  expectedComponent: ComponentKind,
): {
  ok: boolean;
  scanned: string;
  expected: string;
} {
  const parsed = parseQrPayload(raw);
  const expected = buildComponentQr(expectedAssetId, expectedComponent);
  const ok =
    parsed.kind === "component" &&
    parsed.assetId === expectedAssetId &&
    parsed.component === expectedComponent;
  return { ok, scanned: raw.trim(), expected };
}
