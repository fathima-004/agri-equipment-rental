import { randomUUID, timingSafeEqual } from "node:crypto";
import { Prisma } from "@prisma/client";
import { z } from "zod";
import { db } from "../../../../lib/db";
import { now } from "../../../../lib/clock";
import { parseIntake } from "../../../../lib/parser/intake";

const identifier = z.string().trim().min(1).max(120);
const eventSchema = z.object({
  provider: identifier, event_id: identifier,
  channel: z.enum(["missed_call", "call", "whatsapp", "transcript", "walk_in"]),
  phone: z.string().regex(/^[6-9]\d{9}$/),
  message: z.string().trim().max(2000).default(""),
}).strict();

export async function POST(request: Request) {
  const token = process.env.INTAKE_TOKEN;
  if (!token) return Response.json({ error: "intake_disabled" }, { status: 503 });
  const expected = Buffer.from("Bearer " + token);
  const supplied = Buffer.from(request.headers.get("authorization") ?? "");
  if (expected.length !== supplied.length || !timingSafeEqual(expected, supplied)) {
    return Response.json({ error: "unauthorized" }, { status: 401 });
  }
  const parsed = eventSchema.safeParse(await request.json().catch(() => null));
  if (!parsed.success) return Response.json({ error: "invalid_event" }, { status: 400 });
  const { provider, event_id } = parsed.data;
  // Commit the original first. A replay resumes processing if the first worker failed.
  await db.intake_event.createMany({
    data: [{ ...parsed.data, id: randomUUID(), received_at: await now() }],
    skipDuplicates: true,
  });
  const event = await db.intake_event.findUniqueOrThrow({
    where: { provider_event_id: { provider, event_id } },
  });
  if (event.channel === "missed_call") {
    await db.callback_ticket.createMany({
      data: [{ intake_id: event.id, owner: "store_manager",
        due_at: new Date(event.received_at.getTime() + 30 * 60000) }],
      skipDuplicates: true,
    });
  } else if (!event.draft) {
    const draft = parseIntake(event.message, event.received_at, await db.village.findMany());
    await db.intake_event.updateMany({
      where: { id: event.id, draft: { equals: Prisma.DbNull } }, data: { draft },
    });
  }
  return Response.json({ id: event.id });
}
