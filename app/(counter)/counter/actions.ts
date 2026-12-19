"use server";

import { mkdir, readFile, writeFile } from "node:fs/promises";
import path from "node:path";
import { revalidatePath } from "next/cache";
import { z } from "zod";
import { requireRole } from "@/lib/auth/session";
import { now as seasonNow } from "@/lib/clock";
import { db } from "@/lib/db";
import { handover, receive, resolveOffer } from "@/lib/domain/rental";
import { t } from "@/lib/i18n";
import { getLocale } from "@/lib/i18n/server";
import { mapDomainError, parseWithLocale } from "@/lib/i18n/zod-error-map";
import {
  type CaptureManifest,
  type CapturePhase,
  type OldMarkBox,
  getCaptureTemplate,
  inferTemplateFamily,
} from "@/components/counter/templates";

const EVIDENCE_ROOT = path.resolve(process.cwd(), "uploads", "evidence");
const SAFE_ID = /^[A-Za-z0-9_-]{1,80}$/;

const MAX_CLIP_BYTES = 15 * 1024 * 1024;
const MAX_KEYFRAME_BYTES = 5 * 1024 * 1024;

const ALLOWED_VIDEO_TYPES = new Set([
  "video/webm",
  "video/mp4",
  "video/quicktime",
  "image/png",
  "image/jpeg",
  "image/webp",
]);

const ALLOWED_IMAGE_TYPES = new Set(["image/png", "image/jpeg", "image/webp"]);

function safeSegment(value: string, label: string): string {
  if (!SAFE_ID.test(value)) {
    throw new Error(`invalid_${label}`);
  }
  return value;
}

function extFromMime(mime: string): string {
  const base = mime.split(";")[0]?.trim().toLowerCase() ?? "";
  switch (base) {
    case "video/webm":
      return "webm";
    case "video/mp4":
      return "mp4";
    case "video/quicktime":
      return "mov";
    case "image/png":
      return "png";
    case "image/jpeg":
      return "jpg";
    case "image/webp":
      return "webp";
    default:
      return "bin";
  }
}

export async function readCaptureManifest(
  bookingId: string,
  phase: CapturePhase,
): Promise<CaptureManifest | null> {
  try {
    const safeBooking = safeSegment(bookingId, "booking");
    const manifestPath = path.join(EVIDENCE_ROOT, safeBooking, phase, "manifest.json");
    const raw = await readFile(manifestPath, "utf8");
    return JSON.parse(raw) as CaptureManifest;
  } catch {
    return null;
  }
}

const kycSchema = z.object({
  farmerId: z.string().regex(SAFE_ID),
  idType: z.enum(["VOTER", "RATION", "AADHAAR", "KCC", "DRIVING_LICENCE", "PAN"]),
  idLastFour: z.string().trim().regex(/^\d{4}$/),
  consent: z.literal(true),
});

export interface ActionResult {
  ok: boolean;
  error?: string;
  fieldErrors?: Record<string, string>;
  data?: Record<string, unknown>;
}

/** First-visit farmer KYC: stores ONLY id_type, last 4 digits, verifier, and consent timestamp. */
export async function verifyFarmerKycAction(input: {
  farmerId: string;
  idType: string;
  idLastFour: string;
  consent: boolean;
}): Promise<ActionResult> {
  const locale = await getLocale();
  try {
    const session = await requireRole("store_manager", "owner");
    const parsed = parseWithLocale(kycSchema, input, locale);
    if (!parsed.success) {
      return { ok: false, error: parsed.formError, fieldErrors: parsed.fieldErrors };
    }
    const now = new Date();
    await db.farmer.update({
      where: { id: parsed.data.farmerId },
      data: {
        id_type: parsed.data.idType,
        id_last_four: parsed.data.idLastFour,
        id_verified_by: session.userId,
        id_verified_at: now,
        consent_at: now,
      },
    });
    revalidatePath("/counter");
    return { ok: true };
  } catch (err) {
    return { ok: false, error: mapDomainError(err, locale) };
  }
}

const oldMarkSchema = z.object({
  x: z.number().min(0).max(1),
  y: z.number().min(0).max(1),
  w: z.number().min(0.01).max(1),
  h: z.number().min(0.01).max(1),
});

const stepMetaSchema = z.object({
  bookingId: z.string().regex(SAFE_ID),
  assetId: z.string().regex(SAFE_ID),
  assetModel: z.string().min(1).max(120),
  phase: z.enum(["checkout", "return"]),
  templateVersion: z.coerce.number().int().min(1).max(99),
  stepId: z.string().regex(SAFE_ID),
  durationSec: z.coerce.number().min(0).max(60),
  isFixture: z.boolean(),
  oldMarks: z.array(oldMarkSchema).max(20),
});

/** Save a single guided-capture step clip + PNG keyframe + old-mark boxes outside public/. */
export async function saveStepCaptureAction(formData: FormData): Promise<ActionResult> {
  const locale = await getLocale();
  try {
    const session = await requireRole("store_manager", "owner");

    let parsedOldMarks: OldMarkBox[] = [];
    const oldMarksRaw = formData.get("oldMarks");
    if (typeof oldMarksRaw === "string" && oldMarksRaw.trim().length > 0) {
      parsedOldMarks = JSON.parse(oldMarksRaw) as OldMarkBox[];
    }

    const metaResult = parseWithLocale(
      stepMetaSchema,
      {
        bookingId: String(formData.get("bookingId") ?? ""),
        assetId: String(formData.get("assetId") ?? ""),
        assetModel: String(formData.get("assetModel") ?? "Sprayer"),
        phase: String(formData.get("phase") ?? "checkout"),
        templateVersion: formData.get("templateVersion") ?? 1,
        stepId: String(formData.get("stepId") ?? ""),
        durationSec: formData.get("durationSec") ?? 0,
        isFixture: formData.get("isFixture") === "true",
        oldMarks: parsedOldMarks,
      },
      locale,
    );
    if (!metaResult.success) {
      return { ok: false, error: metaResult.formError, fieldErrors: metaResult.fieldErrors };
    }
    const meta = metaResult.data;

    const clipEntry = formData.get("clip");
    const keyframeEntry = formData.get("keyframe");

    const clipFile = clipEntry instanceof File && clipEntry.size > 0 ? clipEntry : null;
    const keyframeFile = keyframeEntry instanceof File && keyframeEntry.size > 0 ? keyframeEntry : null;

    if (!clipFile && !keyframeFile) {
      return { ok: false, error: t(locale, "errors.required") };
    }

    if (clipFile) {
      const baseMime = clipFile.type.split(";")[0]?.trim().toLowerCase() ?? "";
      if (!ALLOWED_VIDEO_TYPES.has(baseMime)) {
        return { ok: false, error: t(locale, "errors.invalid_file_type") };
      }
      if (clipFile.size > MAX_CLIP_BYTES) {
        return { ok: false, error: t(locale, "errors.file_too_large") };
      }
    }

    if (keyframeFile) {
      const baseMime = keyframeFile.type.split(";")[0]?.trim().toLowerCase() ?? "";
      if (!ALLOWED_IMAGE_TYPES.has(baseMime)) {
        return { ok: false, error: t(locale, "errors.invalid_file_type") };
      }
      if (keyframeFile.size > MAX_KEYFRAME_BYTES) {
        return { ok: false, error: t(locale, "errors.file_too_large") };
      }
    }

    const phaseDir = path.join(EVIDENCE_ROOT, meta.bookingId, meta.phase);
    await mkdir(phaseDir, { recursive: true });

    let clipRelPath: string | null = null;
    let keyframeRelPath: string | null = null;

    if (clipFile) {
      const ext = extFromMime(clipFile.type);
      const filename = `${meta.stepId}.${ext}`;
      const absPath = path.join(phaseDir, filename);
      await writeFile(absPath, Buffer.from(await clipFile.arrayBuffer()));
      clipRelPath = path.relative(process.cwd(), absPath);
    }

    if (keyframeFile) {
      const ext = extFromMime(keyframeFile.type);
      const filename = `${meta.stepId}_keyframe.${ext}`;
      const absPath = path.join(phaseDir, filename);
      await writeFile(absPath, Buffer.from(await keyframeFile.arrayBuffer()));
      keyframeRelPath = path.relative(process.cwd(), absPath);
    }

    const existing = await readCaptureManifest(meta.bookingId, meta.phase);
    const nowIso = new Date().toISOString();
    const manifest: CaptureManifest =
      existing && existing.assetId === meta.assetId
        ? existing
        : {
            bookingId: meta.bookingId,
            assetId: meta.assetId,
            phase: meta.phase,
            templateFamily: inferTemplateFamily(meta.assetModel),
            templateVersion: meta.templateVersion,
            capturedBy: session.userId,
            updatedAt: nowIso,
            steps: {},
          };

    manifest.updatedAt = nowIso;
    manifest.capturedBy = session.userId;
    manifest.steps[meta.stepId] = {
      stepId: meta.stepId,
      clipPath: clipRelPath,
      keyframePath: keyframeRelPath,
      mimeType: clipFile?.type ?? keyframeFile?.type ?? "application/octet-stream",
      durationSec: Math.round(meta.durationSec * 10) / 10,
      isFixture: meta.isFixture,
      oldMarks: meta.oldMarks,
      capturedAt: nowIso,
    };

    await writeFile(
      path.join(phaseDir, "manifest.json"),
      JSON.stringify(manifest, null, 2),
      "utf8",
    );

    return {
      ok: true,
      data: {
        stepId: meta.stepId,
        clipPath: clipRelPath,
        keyframePath: keyframeRelPath,
        isFixture: meta.isFixture,
      },
    };
  } catch (err) {
    return { ok: false, error: mapDomainError(err, locale) };
  }
}

const handoverSchema = z.object({
  bookingId: z.string().regex(SAFE_ID),
  assetId: z.string().regex(SAFE_ID),
  templateVersion: z.coerce.number().int().min(1).max(99),
  acknowledged: z.literal(true),
});

/** Hand over the verified tool unit and start the rental clock via lib/domain/rental.ts. */
export async function completeHandoverAction(input: {
  bookingId: string;
  assetId: string;
  templateVersion: number;
  acknowledged: boolean;
}): Promise<ActionResult> {
  const locale = await getLocale();
  try {
    await requireRole("store_manager", "owner");
    const parsed = parseWithLocale(handoverSchema, input, locale);
    if (!parsed.success) {
      return { ok: false, error: parsed.formError, fieldErrors: parsed.fieldErrors };
    }

    const booking = await db.booking.findUnique({
      where: { id: parsed.data.bookingId },
      include: {
        farmer: true,
        resource_reservation: {
          where: { resource_id: parsed.data.assetId },
          include: { resource: true },
        },
      },
    });
    if (!booking) {
      return { ok: false, error: t(locale, "errors.invalid_resources") };
    }
    if (!booking.farmer.id_type || !booking.farmer.id_last_four || !booking.farmer.consent_at) {
      return { ok: false, error: t(locale, "errors.kyc_complete") };
    }

    const reservedAsset = booking.resource_reservation[0]?.resource;
    if (!reservedAsset) {
      return { ok: false, error: t(locale, "errors.invalid_resources") };
    }
    const manifest = await readCaptureManifest(parsed.data.bookingId, "checkout");
    const template = getCaptureTemplate(reservedAsset.model, parsed.data.templateVersion);
    const missingRequiredStep = template.steps
      .filter((s) => s.required)
      .some((s) => !manifest || manifest.assetId !== parsed.data.assetId || !manifest.steps[s.id]);
    if (missingRequiredStep) {
      return { ok: false, error: t(locale, "counter.completeAllSteps") };
    }

    const rental = await handover(
      parsed.data.bookingId,
      parsed.data.assetId,
      parsed.data.templateVersion,
    );
    revalidatePath("/counter");
    revalidatePath(`/counter/checkout/${parsed.data.bookingId}`);
    return { ok: true, data: { bookingId: rental.booking_id } };
  } catch (err) {
    return { ok: false, error: mapDomainError(err, locale) };
  }
}

const receiveSchema = z.object({
  bookingId: z.string().regex(SAFE_ID),
  assetId: z.string().regex(SAFE_ID),
});

/** Receive the returned tool unit immediately so the rental clock stops at receipt. */
export async function receiveToolNowAction(input: {
  bookingId: string;
  assetId: string;
}): Promise<ActionResult> {
  const locale = await getLocale();
  try {
    await requireRole("store_manager", "owner");
    const parsed = parseWithLocale(receiveSchema, input, locale);
    if (!parsed.success) {
      return { ok: false, error: parsed.formError, fieldErrors: parsed.fieldErrors };
    }
    const rental = await receive(parsed.data.bookingId, parsed.data.assetId);
    revalidatePath("/counter");
    revalidatePath(`/counter/return/${parsed.data.bookingId}`);
    return {
      ok: true,
      data: {
        receivedAt: rental.received_at?.toISOString() ?? new Date().toISOString(),
      },
    };
  } catch (err) {
    return { ok: false, error: mapDomainError(err, locale) };
  }
}

const offerSchema = z.object({
  bookingId: z.string().regex(SAFE_ID),
  offerId: z.coerce.number().int().positive(),
  decision: z.enum(["ACCEPT", "SKIP"]),
  days: z.coerce.number().int().min(1).max(14).optional(),
});

/** Confirm or skip an open waitlist tool offer via lib/domain/rental.ts. */
export async function resolveWaitlistOfferAction(input: {
  bookingId: string;
  offerId: number;
  decision: "ACCEPT" | "SKIP";
  days?: number;
}): Promise<ActionResult> {
  const locale = await getLocale();
  try {
    await requireRole("store_manager", "owner");
    const parsed = parseWithLocale(offerSchema, input, locale);
    if (!parsed.success) {
      return { ok: false, error: parsed.formError, fieldErrors: parsed.fieldErrors };
    }
    if (parsed.data.decision === "SKIP") {
      await resolveOffer(parsed.data.bookingId, "SKIP", parsed.data.offerId);
    } else {
      const base = await seasonNow();
      const requestedEnd = new Date(
        base.getTime() + (parsed.data.days ?? 1) * 24 * 60 * 60 * 1000,
      );
      const offer = await db.tool_offer.findUnique({ where: { id: parsed.data.offerId } });
      let due = requestedEnd;
      if (offer) {
        const nextConflict = await db.resource_reservation.findFirst({
          where: {
            resource_id: offer.asset_id,
            state: { in: ["ACTIVE", "HELD", "CONFIRMED"] },
            blocked_to: { gt: base },
            blocked_from: { gt: base, lt: requestedEnd },
          },
          orderBy: { blocked_from: "asc" },
        });
        if (nextConflict && nextConflict.blocked_from > base) {
          due = nextConflict.blocked_from;
        }
      }
      await resolveOffer(parsed.data.bookingId, due, parsed.data.offerId);
    }
    revalidatePath("/counter");
    return { ok: true };
  } catch (err) {
    return { ok: false, error: mapDomainError(err, locale) };
  }
}
