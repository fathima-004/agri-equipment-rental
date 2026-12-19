// Run after base.ts on a dedicated demo database with tsx prisma/seed/season.ts.
import { db } from "../../lib/db";
import { day } from "../../lib/domain/billing";
import { requestBooking, confirmBooking } from "../../lib/domain/booking";
import { startJob, finishJob, issueJobOtp } from "../../lib/domain/job";
import { handover, receive, settle } from "../../lib/domain/rental";
import { recordFuel, recordPayment } from "../../lib/domain/activity";

async function clock(season_time: Date) {
  await db.app_clock.update({ where: { id: 1 }, data: { season_time } });
}

async function seedDay(index: number) {
  const id = "season-" + index;
  const existing = await db.booking.findUnique({ where: { id } });
  const farmer_id = "farmer-" + (1 + index % 40);
  const field = await db.field.findUniqueOrThrow({ where: { id: "field-" + farmer_id } });
  const tool = index % 3 === 0;
  const harvester = !tool && index >= 270;
  const machine = harvester ? "harvester-" + (1 + index % 2) : "tractor-" + (1 + index % 8);
  const operator = "operator-" + (1 + index % 10);
  const asset = "sprayer-" + (1 + (index / 3) % 12);
  const start = new Date(+new Date("2026-06-01T08:00:00+05:30") + index * day);
  const hours = 2 + index % 4;
  const end = new Date(+start + (tool ? day : hours * 3600000));
  if (!existing || !["BILLED", "PAID"].includes(existing.state)) {
    await clock(start);
    if (!existing) {
      await requestBooking({
        farmer_id, field_id: tool ? undefined : field.id, village_id: tool ? "Depot" : field.village_id,
        equipment: tool ? "Sprayer" : harvester ? "Harvester" : "Tractor", deadline: end,
        terms: tool ? { mode: "DAY", rate: 30000, deposit: 100000 } :
          { mode: harvester ? "ACRE" : "HOUR", rate: harvester ? 200000 : 100000, deposit: 0 },
      }, id);
    }
    if (!existing || existing.state === "REQUESTED") {
      await confirmBooking(id, { resources: tool ? [asset] : [machine, operator], start, end });
    }
    if (tool) {
      await handover(id, asset, 1);
      await clock(end);
      await receive(id, asset);
      await settle(id, "Demo counter", index >= 291 ?
        { decision: "DAMAGED", repair: 25000, value: 64000 } : { decision: "CLEAN" });
    } else {
      const opening = (await db.resource.findUniqueOrThrow({ where: { id: machine } })).engine_hours.toNumber();
      await startJob(id, machine, operator, opening, "demo/open/" + id, id);
      await recordFuel({ id, job_id: id, litres: hours * (machine === "tractor-2" ? 9 : 5),
        price: 9300, meter: opening, receipt: "demo/fuel/" + id });
      await clock(end);
      const { code } = await issueJobOtp(id);
      await finishJob(id, { end: opening + hours, acres: 5, otp: code, photo: "demo/close/" + id });
    }
  }
  if (index % 5 !== 0) {
    const bill = await db.invoice.findUniqueOrThrow({ where: { booking_id: id } });
    if (bill.paid === 0n) {
      await clock(end);
      await recordPayment({ id, booking_id: id, farmer_id, method: "CASH",
        amount: index % 7 === 0 ? bill.total / 2n : bill.total });
    }
  }
}

async function seed() {
  process.env.DEMO_MODE = "true";
  await db.$transaction(async lock => {
    await lock.$queryRaw`SELECT 1 FROM pg_advisory_xact_lock(21004)`;
    if (await db.booking.count({ where: { NOT: { id: { startsWith: "season-" } } } })) {
      throw new Error("Use a dedicated demo database containing only base fixtures");
    }
    for (let index = 0; index < 300; index++) await seedDay(index);
    console.log({ bookings: await db.booking.count(), bills: await db.invoice.count(),
      payments: await db.payment.count(), fills: await db.diesel_fill.count() });
  }, { timeout: 300000 });
}
seed().finally(() => db.$disconnect());
