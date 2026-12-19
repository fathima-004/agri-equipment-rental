import { z } from "zod";
import { db } from "../db";
import { now } from "../clock";
import { reserve } from "./booking";
import { invoice, lockBooking, post, refundAmount, terms, toolDays, type Tx } from "./billing";

export async function handover(booking_id: string, asset_id: string, version: number) {
  return db.$transaction(async tx => {
    const booking = await lockBooking(tx, booking_id);
    const prior = await tx.rental.findUnique({ where: { booking_id } });
    if (prior && prior.asset_id === asset_id) return prior;
    const price = terms.parse(booking.terms);
    const handed_at = await now(tx);
    const slot = await tx.resource_reservation.findFirstOrThrow({ where: {
      booking_id, resource_id: asset_id, state: "CONFIRMED", resource: { kind: "TOOL", quarantined: false },
      ends_at: { gt: handed_at }, starts_at: { lte: handed_at },
    } });
    if (price.mode !== "DAY") throw new Error("invalid_tool_rate");
    const deposit = BigInt(price.deposit);
    const rental = await tx.rental.create({ data: {
      booking_id, asset_id, handed_at, deposit, due_at: slot.ends_at,
      template_version: z.int().positive().parse(version),
    } });
    await tx.booking.update({ where: { id: booking_id, state: "CONFIRMED" }, data: { state: "ACTIVE" } });
    await tx.resource_reservation.updateMany({ where: { booking_id }, data: { state: "ACTIVE" } });
    await post(tx, booking_id, "Deposit", deposit, "cash", "deposit_liability");
    return rental;
  });
}

export async function receive(booking_id: string, asset_id: string) {
  return db.$transaction(async tx => {
    await lockBooking(tx, booking_id);
    const rental = await tx.rental.findUniqueOrThrow({ where: { booking_id, asset_id } });
    if (rental.received_at) return rental;
    await tx.booking.update({ where: { id: booking_id }, data: { state: "COMPLETED" } });
    const received_at = await now(tx);
    await tx.recovery_case.updateMany({ where: { booking_id, closed_at: null }, data: { closed_at: received_at } });
    return tx.rental.update({ where: { booking_id }, data: { received_at } });
  });
}

export async function offerNext(tx: Tx, asset: string, justMissed?: string) {
  const time = await now(tx);
  const candidates = await tx.$queryRaw<{ id: string }[]>`
    SELECT b.id FROM booking b JOIN resource r ON r.model=b.equipment
    WHERE r.id=${asset} AND NOT r.quarantined AND b.state='REQUESTED'
      AND b.deadline >= ${time} AND b.id IS DISTINCT FROM ${justMissed ?? null}::text
      AND NOT EXISTS (SELECT FROM tool_offer WHERE booking_id=b.id AND status='OPEN')
      AND NOT EXISTS (SELECT FROM resource_reservation WHERE resource_id=r.id
        AND state IN ('ACTIVE','HELD','CONFIRMED') AND blocked_to > ${time}
        AND blocked_from < ${time}::timestamptz + interval '2 hours')
    ORDER BY b.token LIMIT 1 FOR UPDATE OF b SKIP LOCKED`;
  if (!candidates.length) return;
  const booking_id = candidates[0].id;
  await tx.booking.update({ where: { id: booking_id }, data: { state: "HELD" } });
  return tx.tool_offer.create({ data: {
    booking_id, asset_id: asset, offered_at: time, offer_expires_at: new Date(+time + 7200000),
  } });
}

export async function resolveOffer(booking_id: string, action: "SKIP" | "EXPIRE" | Date, offerId?: number) {
  return db.$transaction(async tx => {
    await lockBooking(tx, booking_id);
    const offer = await tx.tool_offer.findFirst({ where: { id: offerId, booking_id, status: "OPEN" } });
    // A retry from an earlier round must never resolve the replacement offer.
    if (!offer) return;
    const start = await now(tx);
    const expired = start >= offer.offer_expires_at;
    if (!expired && action === "EXPIRE") throw new Error("offer_still_open");
    const status = expired ? "EXPIRED" : action === "SKIP" ? "SKIPPED" : "ACCEPTED";
    await tx.tool_offer.update({ where: { id: offer.id }, data: { status } });
    if (status === "ACCEPTED" && action instanceof Date) {
      return reserve(tx, booking_id, { resources: [offer.asset_id], start, end: action }, "HELD");
    }
    const misses = await tx.tool_offer.count({
      where: { booking_id, status: { in: ["SKIPPED", "EXPIRED"] } },
    });
    await tx.booking.update({
      where: { id: booking_id, state: "HELD" },
      data: { state: misses >= 2 ? "CANCELLED" : "REQUESTED" },
    });
    return offerNext(tx, offer.asset_id, booking_id);
  });
}

export async function expireOffers() {
  const due = await db.tool_offer.findMany({ where: { status: "OPEN", offer_expires_at: { lte: await now() } } });
  for (const offer of due) await resolveOffer(offer.booking_id, "EXPIRE", offer.id);
}

const inspection = z.discriminatedUnion("decision", [
  z.object({ decision: z.literal("DAMAGED"), repair: z.int().nonnegative(), value: z.int().nonnegative() }),
  z.object({ decision: z.enum(["CLEAN", "UNRESOLVED"]) }),
]);
export function settle(booking_id: string, staff: string, input: z.input<typeof inspection>) {
  const review = inspection.parse(input);
  const reviewer = z.string().trim().min(1).parse(staff);
  return db.$transaction(async tx => {
    const booking = await lockBooking(tx, booking_id);
    const rental = await tx.rental.findUniqueOrThrow({ where: { booking_id } });
    if (rental.decision) return tx.invoice.findUniqueOrThrow({ where: { booking_id } });
    if (!rental.received_at) throw new Error("return_required");
    const damage = review.decision === "DAMAGED" ? BigInt(Math.min(review.repair, review.value)) : 0n;
    const withheld = damage > rental.deposit ? rental.deposit : damage;
    const refund = refundAmount(rental.deposit).parse(rental.deposit - withheld);
    const { hire, late } = toolDays(rental.handed_at, rental.due_at, rental.received_at);
    const rate = BigInt(terms.parse(booking.terms).rate);
    await tx.rental.update({ where: { booking_id }, data: { damage, refund, reviewer, decision: review.decision } });
    await post(tx, booking_id, "Damage", withheld, "deposit_liability", "damage_recovery");
    await post(tx, booking_id, "Refund", refund, "deposit_liability", "cash");
    const lines = [{ label: "Hire days: " + hire, amount: BigInt(hire) * rate }];
    if (late) lines.push({ label: "Late days: " + late, amount: BigInt(late) * rate });
    if (damage > withheld) lines.push({ label: "Damage", amount: damage - withheld });
    await tx.resource_reservation.updateMany({ where: { booking_id }, data: { state: "RELEASED" } });
    const asset = await tx.resource.update({ where: { id: rental.asset_id },
      data: { quarantined: review.decision !== "CLEAN" } });
    if (!asset.quarantined) await offerNext(tx, asset.id);
    return invoice(tx, booking_id, lines);
  });
}
