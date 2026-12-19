import { randomUUID } from "node:crypto";
import { Prisma, type booking } from "@prisma/client";
import { z } from "zod";
import { db } from "../db";
import { now } from "../clock";

const id = z.string().trim().min(1).max(120);
const paise = z.int().nonnegative();
const pricing = z.object({ mode: z.enum(["HOUR", "DAY", "ACRE"]), rate: paise });
const request = z.object({
  farmer_id: id, field_id: id.optional(), group_id: id.optional(),
  village_id: id, equipment: id, deadline: z.date(),
  terms: pricing.extend({ deposit: paise }),
});
const slot = z.object({
  resources: z.array(id).min(1).max(20).refine(ids => new Set(ids).size === ids.length),
  start: z.date(), end: z.date(),
}).refine(value => value.end > value.start);

export function createGroup(input: z.input<typeof pricing>) {
  return db.group_agreement.create({ data: { id: randomUUID(), ...pricing.parse(input) } });
}

export async function requestBooking(input: z.input<typeof request>, bookingId: string = randomUUID()) {
  const data = request.parse(input);
  const requested_at = await now();
  if (data.deadline < requested_at) throw new Error("past_deadline");
  const fieldWork = await db.resource.findFirst({
    where: { model: data.equipment, kind: { in: ["MACHINE", "ATTACHMENT"] } }, select: { id: true },
  });
  if (fieldWork && !data.field_id) throw new Error("field_required");
  if (fieldWork && data.terms.mode === "DAY") throw new Error("invalid_field_rate");
  if (data.field_id) {
    await db.field.findFirstOrThrow({ where: {
      id: data.field_id, farmer_id: data.farmer_id, village_id: data.village_id,
    } });
  }
  return db.booking.create({ data: { ...data, requested_at, id: bookingId } });
}

const queueChange = z.object({
  estimated_start: z.date(),
  estimated_end: z.date(),
  override: z.object({ reason: id, approvedBy: id }).optional(),
}).refine(value => value.estimated_end > value.estimated_start);

export async function setQueueWindow(bookingId: string, input: z.input<typeof queueChange>) {
  const { estimated_start, estimated_end, override } = queueChange.parse(input);
  if (estimated_start < await now()) throw new Error("past_booking");
  return db.booking.update({
    where: { id: bookingId, state: "REQUESTED" },
    data: {
      estimated_start, estimated_end,
      override_reason: override?.reason, approved_by: override?.approvedBy,
    },
  });
}

export function publicQueue(equipment: string) {
  type PublicRow = Pick<booking, "token" | "estimated_start" | "estimated_end" | "override_reason" | "approved_by">;
  return db.$queryRaw<PublicRow[]>`
    SELECT token, estimated_start, estimated_end, override_reason, approved_by
    FROM booking WHERE equipment = ${id.parse(equipment)} AND state IN ('REQUESTED','HELD')
    ORDER BY (override_reason IS NOT NULL) DESC, deadline, requested_at, token`;
}

async function travel(tx: Prisma.TransactionClient, origin: string, destination: string) {
  const trip = await tx.travel_time.findUniqueOrThrow({
    where: { origin_destination: { origin, destination } },
  });
  return trip.minutes;
}

export async function confirmBooking(bookingId: string, input: z.input<typeof slot>) {
  return db.$transaction(tx => reserve(tx, bookingId, input));
}

export async function reserve(tx: Prisma.TransactionClient, bookingId: string, input: z.input<typeof slot>,
  from: "REQUESTED" | "HELD" | "CONFIRMED" | "ACTIVE" = "REQUESTED") {
    const { resources, start, end } = slot.parse(input);
    if (start < await now(tx)) throw new Error("past_booking");
    const booking = await tx.booking.update({
      where: { id: bookingId, state: from },
      data: { state: from === "ACTIVE" ? "ACTIVE" : "CONFIRMED", estimated_start: start, estimated_end: end },
    });
    if (booking.harvest_id && (booking.terms as Prisma.JsonObject).quoteRequired) throw new Error("quote_required");
    // Serialize changes even on an empty timeline, locking shared resources in ID order.
    const locked = await tx.$queryRaw<{ id: string; model: string }[]>`
      SELECT id, model FROM resource WHERE id IN (${Prisma.join(resources)}) AND NOT quarantined ORDER BY id FOR UPDATE`;
    if (locked.length !== resources.length || !locked.some(r => r.model === booking.equipment)) {
      throw new Error("invalid_resources");
    }
    for (const resource of locked) {
      if (await tx.tool_offer.count({ where: { asset_id: resource.id, status: "OPEN", booking_id: { not: bookingId } } })) {
        throw new Error("asset_offered");
      }
      const where = { resource_id: resource.id, state: { in: ["HELD", "CONFIRMED", "ACTIVE"] } };
      const include = { booking: { select: { village_id: true } } };
      const previous = await tx.resource_reservation.findFirst({
        where: { ...where, starts_at: { lt: start } }, include, orderBy: { starts_at: "desc" },
      });
      const next = await tx.resource_reservation.findFirst({
        where: { ...where, starts_at: { gte: start } }, include, orderBy: { starts_at: "asc" },
      });
      const inbound = await travel(tx, previous?.booking.village_id ?? "Depot", booking.village_id);
      // Each leg belongs to its destination. The exclusion rule sees both changed gaps.
      if (next) {
        const minutes = await travel(tx, booking.village_id, next.booking.village_id);
        await tx.resource_reservation.update({
          where: { booking_id_resource_id: { booking_id: next.booking_id, resource_id: resource.id } },
          data: { travel_before: minutes },
        });
      }
      await tx.$executeRaw`
        INSERT INTO resource_reservation
          (booking_id, resource_id, starts_at, ends_at, travel_before, travel_after, state)
        VALUES (${bookingId}, ${resource.id}, ${start}, ${end}, ${inbound}, 0, 'CONFIRMED')`;
    }
    return booking;
}
