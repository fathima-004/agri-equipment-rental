import { NextResponse } from "next/server";
import { saveStepCaptureAction } from "@/app/(counter)/counter/actions";
import { requireRole } from "@/lib/auth/session";

const MAX_UPLOAD_BYTES = 21 * 1024 * 1024; // 15 MB clip + 5 MB keyframe + multipart overhead

/**
 * Route Handler for guided-capture clip + keyframe uploads.
 * Enforces role authentication and Content-Length cap BEFORE buffering multipart
 * form data, bypassing Next.js Server Actions' default 1 MiB bodySizeLimit.
 */
export async function POST(request: Request) {
  try {
    await requireRole("store_manager", "owner");
  } catch (err) {
    const msg = err instanceof Error ? err.message : "";
    const status = msg === "unauthorized" ? 401 : 403;
    return NextResponse.json({ ok: false, error: msg || "forbidden" }, { status });
  }

  const contentLength = Number(request.headers.get("content-length") ?? "0");
  if (Number.isFinite(contentLength) && contentLength > MAX_UPLOAD_BYTES) {
    return NextResponse.json({ ok: false, error: "file_too_large" }, { status: 413 });
  }

  try {
    const formData = await request.formData();
    const result = await saveStepCaptureAction(formData);
    return NextResponse.json(result, { status: result.ok ? 200 : 400 });
  } catch {
    return NextResponse.json({ ok: false, error: "Upload failed." }, { status: 400 });
  }
}
