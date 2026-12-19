import { NextResponse } from "next/server";
import { saveStepCaptureAction } from "@/app/(counter)/counter/actions";

/**
 * Route Handler for guided-capture clip + keyframe uploads.
 * Bypasses Next.js Server Actions' default 1 MiB bodySizeLimit so 3-8 s clips
 * up to 15 MB + 5 MB PNG keyframes upload reliably while reusing the exact
 * role-gated, Zod-validated persistence logic in saveStepCaptureAction.
 */
export async function POST(request: Request) {
  try {
    const formData = await request.formData();
    const result = await saveStepCaptureAction(formData);
    return NextResponse.json(result, { status: result.ok ? 200 : 400 });
  } catch {
    return NextResponse.json({ ok: false, error: "Upload failed." }, { status: 400 });
  }
}
