import { now } from "../clock";
import { db } from "../db";
import { day, lockBooking } from "./billing";

const stages = [
  { hours: -24, kind: "RETURN_24H" },
  { hours: -2, kind: "RETURN_2H" },
  { hours: 24, kind: "FOLLOW_UP" },
  { hours: 72, kind: "MANAGER_ALERT" },
  { hours: 168, kind: "RECOVERY" },
];

export async function processOverdue() {
  const time = await now();
  const active = await db.rental.findMany({
    where: { received_at: null, due_at: { lte: new Date(+time + day) } },
    select: { booking_id: true },
  });
  for (const { booking_id } of active) {
    await db.$transaction(async tx => {
      // Receipt takes the same lock. Recheck custody after waiting for a concurrent return.
      await lockBooking(tx, booking_id);
      const rental = await tx.rental.findUniqueOrThrow({ where: { booking_id } });
      if (rental.received_at) return;
      const { asset_id, due_at, handed_at } = rental;
      const due = stages.map(({ hours, kind }) => ({
        id: JSON.stringify([kind, booking_id]), booking_id, kind,
        scheduled_at: new Date(+due_at + hours * 3600000),
        body: { asset_id, due: due_at.toISOString() },
      })).filter(row => row.scheduled_at >= handed_at && row.scheduled_at <= time);
      await tx.outbox.createMany({ data: due, skipDuplicates: true });
      if (+time >= +due_at + 7 * day) {
        await tx.recovery_case.createMany({ data: [{ booking_id, opened_at: time }], skipDuplicates: true });
      }
      if (time <= due_at) return;
      const affected = await tx.resource_reservation.findMany({ where: {
        resource_id: asset_id, booking_id: { not: booking_id }, state: { in: ["HELD", "CONFIRMED"] },
        ends_at: { gt: time },
      } });
      await tx.outbox.createMany({ data: affected.map(row => ({
        id: JSON.stringify(["TOOL_DELAY", booking_id, row.booking_id]),
        booking_id: row.booking_id, kind: "TOOL_DELAY", scheduled_at: time,
        body: { asset_id, message: "उपकरण की वापसी में देरी है। कृपया नया समय तय करें।" },
      })), skipDuplicates: true });
    });
  }
}
