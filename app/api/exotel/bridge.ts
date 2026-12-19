import { createServer } from "node:http";
import { timingSafeEqual } from "node:crypto";
import { z } from "zod";
import { POST as intake } from "../intake/events/route";
import { acceptCall } from "./voice";

const call = z.object({
  CallSid: z.string().trim().regex(/^[A-Za-z0-9._:-]{1,120}$/),
  From: z.string().transform(value => value.replace(/[\s()-]/g, "").replace(/^(?:\+?91|0091|0)(?=[6-9]\d{9}$)/, ""))
    .pipe(z.string().regex(/^[6-9]\d{9}$/)),
});

// Isolate the tunnel from the Next.js router. The URL key authorizes missed calls only.
export function exotelServer(key: string, voiceKey?: string, voice = acceptCall) {
  if (!/^[a-f0-9]{48}$/.test(key)) throw new Error("Missing Exotel URL key");
  const path = Buffer.from("/api/webhooks/exotel/" + key);
  if (voiceKey && (!/^[a-f0-9]{48}$/.test(voiceKey) || voiceKey === key)) throw new Error("Invalid voice key");
  const voicePath = voiceKey && Buffer.from("/api/webhooks/exotel/voice/" + voiceKey);
  return createServer({ requestTimeout: 10000, headersTimeout: 8000 }, async (req, res) => {
    res.setHeader("Cache-Control", "no-store");
    const reply = (code: number) => res.writeHead(code).end(code === 200 ? "OK" : "");
    try {
      const url = new URL(req.url ?? "/", "http://localhost");
      const supplied = Buffer.from(url.pathname);
      const isVoice = voicePath && supplied.length === voicePath.length && timingSafeEqual(supplied, voicePath);
      if (!isVoice && (supplied.length !== path.length || !timingSafeEqual(supplied, path))) return reply(404);
      if (req.method !== "GET" && req.method !== "POST") return reply(405);
      const chunks: Buffer[] = [];
      let size = 0;
      for await (const chunk of req) {
        size += chunk.length;
        if (size > 32768) return reply(413);
        chunks.push(chunk);
      }
      const body = Buffer.concat(chunks).toString("utf8").trim();
      const fields = new URLSearchParams(url.search);
      if (body.startsWith("{")) {
        const data = JSON.parse(body);
        for (const [name, value] of Object.entries(data)) {
          if (typeof value === "string" || typeof value === "number") fields.set(name, String(value));
        }
      } else {
        for (const [name, value] of new URLSearchParams(body)) fields.set(name, value);
      }
      const parsed = call.safeParse({
        CallSid: fields.get("CallSid"),
        From: fields.get("From") || fields.get("CallFrom"),
      });
      if (!parsed.success) return reply(400);
      if (isVoice) {
        await voice(parsed.data.CallSid, parsed.data.From, fields.get("RecordingUrl"));
        return reply(200);
      }
      const response = await intake(new Request("http://localhost/api/intake/events", {
        method: "POST", headers: { authorization: "Bearer " + process.env.INTAKE_TOKEN },
        body: JSON.stringify({ provider: "exotel", event_id: parsed.data.CallSid,
          channel: "missed_call", phone: parsed.data.From }),
      }));
      return reply(response.ok ? 200 : 503);
    } catch (error) {
      return reply(error instanceof SyntaxError ? 400 : 503);
    }
  });
}
