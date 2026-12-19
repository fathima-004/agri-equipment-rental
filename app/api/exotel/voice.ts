import { randomUUID } from "node:crypto";
import { execFile } from "node:child_process";
import { Prisma } from "@prisma/client";
import { db } from "../../../lib/db";
import { now } from "../../../lib/clock";
import { parseIntake } from "../../../lib/parser/intake";

type Transcribe = (url: string) => Promise<string>;
const active = new Set<string>();
let queue = Promise.resolve();

// Only fetch Exotel-hosted audio. Never follow a callback-controlled redirect.
export function recordingUrl(input: string | null) {
  if (!input) return null;
  try {
    const url = new URL(input);
    return url.origin === "https://recordings.exotel.com" && !url.username && !url.password &&
      /^\/exotelrecordings\/[\w.-]+\/[\w.-]+\.(mp3|wav)$/i.test(url.pathname) ? url.href : null;
  } catch { return null; }
}

async function transcribe(url: string) {
  let audio: Buffer | undefined;
  for (const delay of [0, 3000, 10000, 30000]) {
    if (delay) await new Promise(resolve => setTimeout(resolve, delay));
    const response = await fetch(url, { redirect: "error", signal: AbortSignal.timeout(15000) }).catch(() => null);
    if (!response?.ok || !response.body) {
      await response?.body?.cancel();
      continue;
    }
    const chunks: Buffer[] = [];
    let size = 0;
    const reader = response.body.getReader();
    for (;;) {
      const { value, done } = await reader.read();
      if (done) break;
      size += value.length;
      if (size > 8 * 1024 * 1024) {
        await reader.cancel();
        throw new Error("Recording too large");
      }
      chunks.push(Buffer.from(value));
    }
    if (size) { audio = Buffer.concat(chunks); break; }
  }
  if (!audio) throw new Error("Recording unavailable");
  return recognize(audio);
}

export function recognize(audio: Buffer): Promise<string> {
  const python = process.env.SPEECH_PYTHON ?? "build/exotel/speech/Scripts/python.exe";
  return new Promise((resolve, reject) => {
    const child = execFile(python, ["app/api/exotel/transcribe.py"], {
      timeout: 120000, windowsHide: true, maxBuffer: 65536,
      env: { ...process.env, PYTHONUTF8: "1" },
    }, (err, stdout) => err ? reject(err) : resolve(stdout.trim()));
    child.stdin?.on("error", reject);
    child.stdin?.end(audio);
  });
}

// Store the caller first. A failed or interrupted job remains visible for manual review.
// Keep signed recording URLs out of the inbox and serialize model loads on this PC.
export async function acceptCall(event_id: string, phone: string, source: string | null, speech: Transcribe = transcribe) {
  const provider = "exotel-voice";
  const event = await db.intake_event.upsert({
    where: { provider_event_id: { provider, event_id } },
    create: { id: randomUUID(), provider, event_id, phone, received_at: await now(),
      channel: "call", message: "" }, update: {},
  });
  if (event.phone !== phone || event.draft || active.has(event.id)) return;
  const url = recordingUrl(source);
  if (!url || active.size >= 20) {
    console.warn("Voice call needs manual review. Check RecordingUrl and queue capacity.");
    return;
  }
  active.add(event.id);
  queue = queue.then(async () => {
    const message = (await speech(url)).trim();
    if (!message || message.length > 2000) throw new Error("Review recording");
    const draft = parseIntake(message, event.received_at, await db.village.findMany());
    await db.intake_event.updateMany({
      where: { id: event.id, draft: { equals: Prisma.DbNull }, resolved_at: null },
      data: { message, draft },
    });
  }).catch(() => console.warn("Voice transcription failed. Review call in Exotel."))
    .finally(() => { active.delete(event.id); });
}
