import { Prisma } from "@prisma/client";
import { z } from "zod";
import { db } from "../db";
import { now } from "../clock";
import { lockBooking, day, type Tx } from "./billing";
import { reserve } from "./booking";

async function move(tx: Tx, id: string, start: Date, replacement?: string[], resume = false) {
  const booking = await lockBooking(tx, id);
  const old = await tx.resource_reservation.findMany({ where: { booking_id: id } });
  if (!old.length || booking.state !== (resume ? "ACTIVE" : "CONFIRMED") ||
      old.some(row => row.state !== (resume ? "RELEASED" : "CONFIRMED"))) throw new Error("move_unavailable");
  const previous = old.map(row => row.resource_id);
  const resources = replacement ?? previous;
  const affected = [...new Set([...resources, ...previous])];
  const types = await tx.$queryRaw<{id: string; model: string}[]>`
    SELECT id, model FROM resource WHERE id IN (${Prisma.join(affected)}) ORDER BY id FOR UPDATE`;
  const models = (ids: string[]) => types.filter(r => ids.includes(r.id)).map(r => r.model).sort();
  if (JSON.stringify(models(previous)) !== JSON.stringify(models(resources))) throw new Error("resource_type_mismatch");
  // Defer only within this transaction: the old slot remains visible until both gaps pass.
  await tx.$executeRaw`SET CONSTRAINTS resource_overlap DEFERRED`;
  await tx.resource_reservation.deleteMany({ where: { booking_id: id } });
  for (const resource_id of previous) {
    const rows = await tx.resource_reservation.findMany({ where: { resource_id, state: { not: "RELEASED" } },
      orderBy: { starts_at: "asc" }, include: { booking: true } });
    let origin = "Depot";
    for (const row of rows) {
      const destination = row.booking.village_id;
      const trip = await tx.travel_time.findUniqueOrThrow({ where: { origin_destination: { origin, destination } } });
      if (trip.minutes !== row.travel_before) {
        await tx.resource_reservation.update({ where: { booking_id_resource_id: { booking_id: row.booking_id, resource_id } },
          data: { travel_before: trip.minutes } });
      }
      origin = destination;
    }
  }
  const end = new Date(+start + (+old[0].ends_at - +old[0].starts_at));
  return reserve(tx, id, { resources, start, end }, resume ? "ACTIVE" : "CONFIRMED");
}

export function moveBooking(id: string, start: Date, replacement?: string[], resume = false) {
  return db.$transaction(tx => move(tx, id, start, replacement, resume));
}

export function rainDay(village_id: string, date: string) {
  const start = new Date(z.iso.date().parse(date) + "T00:00:00+05:30");
  return db.$transaction(async tx => {
    const scheduled_at = await now(tx);
    const rows = await tx.booking.findMany({
      where: { village_id, state: "CONFIRMED", estimated_start: { gte: start, lt: new Date(+start + day) } },
      orderBy: [{ deadline: "asc" }, { requested_at: "asc" }, { token: "asc" }],
    });
    let cursor = +start + day;
    for (const row of rows) {
      const next = new Date(Math.max(cursor, +row.estimated_start! + day));
      const updated = await move(tx, row.id, next);
      cursor = +updated.estimated_end!;
      await tx.outbox.create({ data: {
        id: "rain-" + date + "-" + row.id, kind: "RAIN", booking_id: row.id, scheduled_at,
        body: { message: "बारिश के कारण नया समय " + next.toLocaleString("hi-IN", { timeZone: "Asia/Kolkata" }) },
      } });
    }
    return rows.length;
  }, { timeout: 30000 });
}

export async function breakdown(tx: Tx, jobId: string, remaining: Prisma.Decimal, photo: string, location: string) {
  const job = await tx.job.findUniqueOrThrow({ where: { id: jobId } });
  const machine = await tx.resource.update({ where: { id: job.machine_id }, data: { quarantined: true } });
  const opened_at = await now(tx);
  const part_id = machine.model === "Harvester" ? "harvester-belt" : null;
  const stock = part_id && await tx.spare_part.updateMany({ where: { id: part_id, stock: { gt: 0 } },
    data: { stock: { decrement: 1 } } });
  await tx.repair_order.create({ data: {
    job_id: jobId, remaining_acres: remaining, opened_at, photo, location, part_id,
    purchase_required: !!stock && stock.count === 0,
  } });
  const waiting = await tx.resource_reservation.findMany({ where: {
    resource_id: machine.id, state: "CONFIRMED", ends_at: { gt: opened_at },
  } });
  await tx.outbox.create({ data: { id: "repair-" + jobId, booking_id: job.booking_id,
    scheduled_at: opened_at, kind: "MECHANIC", body: { photo, location, machine: machine.id } } });
  for (const row of waiting) {
    await tx.outbox.create({ data: { id: JSON.stringify([jobId, row.booking_id]), kind: "BREAKDOWN",
      booking_id: row.booking_id, scheduled_at: opened_at,
      body: { message: "मशीन खराब है। कृपया नया समय तय करने के लिए संपर्क करें।" } } });
  }
}

export function dieselFlags() {
  return db.$queryRaw<{ machine_id: string; samples: number; ratio: number }[]>`
    WITH usage AS (
      SELECT j.id, machine_id, model, count(*) AS fills, sum(litres) AS litres, meter_end-meter_start AS hours
      FROM diesel_fill f JOIN job j ON j.id=f.job_id JOIN resource r ON r.id=j.machine_id
      WHERE meter_end > meter_start GROUP BY j.id, model
    ), rates AS (
      SELECT machine_id, model, sum(fills)::int AS samples, sum(litres)/sum(hours) AS rate
      FROM usage GROUP BY machine_id, model HAVING sum(fills)>=5
    ), fleet AS (
      SELECT model, percentile_cont(0.5) WITHIN GROUP (ORDER BY rate) AS median FROM rates GROUP BY model
    )
    SELECT machine_id, samples, rate/median AS ratio FROM rates JOIN fleet USING(model) WHERE rate>1.5*median`;
}
