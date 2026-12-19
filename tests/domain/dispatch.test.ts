import { test, after } from "node:test";
import assert from "node:assert/strict";
import { db } from "../../lib/db";
import { now } from "../../lib/clock";
import { requestBooking, confirmBooking } from "../../lib/domain/booking";
import { moveBooking, rainDay } from "../../lib/domain/dispatch";
import { startJob, finishJob, issueJobOtp } from "../../lib/domain/job";
import { day } from "../../lib/domain/billing";
import { closeRepair, completeService } from "../../lib/domain/maintenance";

after(() => db.$disconnect());
async function harvest(start: Date, machine: string, operator: string) {
  const end = new Date(+start + 3600000);
  const row = await requestBooking({ farmer_id: "farmer-2", field_id: "field-farmer-2", village_id: "Sanwer",
    equipment: "Harvester", deadline: end, terms: { rate: 200000, mode: "ACRE", deposit: 0 } });
  return confirmBooking(row.id, { start, end, resources: [machine, operator] });
}

test("rain day keeps order and conflicting moves leave the old slot intact", async () => {
  const start = new Date(+(await now()) + 12 * day);
  const first = await harvest(start, "harvester-1", "operator-4");
  const second = await harvest(new Date(+start + 3600000), "harvester-1", "operator-4");
  await assert.rejects(moveBooking(second.id, start));
  assert.equal(await rainDay("Sanwer", start.toISOString().slice(0, 10)), 2);
  const moved = await db.booking.findMany({ where: { id: { in: [first.id, second.id] } }, orderBy: { estimated_start: "asc" } });
  assert.deepEqual(moved.map(r => r.id), [first.id, second.id]);
  assert.equal(+moved[0].estimated_start!, +start + day);
  assert.ok(moved[0].estimated_end! <= moved[1].estimated_start!);
});

test("service block, breakdown, remaining acres and one split bill", async () => {
  const start = await now();
  const row = await harvest(start, "harvester-1", "operator-5");
  await db.resource.update({ where: { id: "harvester-1" }, data: { next_service_at: 1240 } });
  await assert.rejects(startJob(row.id, "harvester-1", "operator-5", 1240, "photo", "too-late"), /service_due/);
  const serviced = await completeService("harvester-1", 250);
  assert.equal(serviced.next_service_at?.toNumber(), 1490);
  const first = await startJob(row.id, "harvester-1", "operator-5", 1240, "photo", "first");
  process.env.DEMO_MODE = "true";
  await finishJob(first.id, { end: 1241, acres: 3, photo: "belt", partial: true, location: "Sanwer", otp: (await issueJobOtp(first.id)).code });
  assert.equal((await db.repair_order.findUniqueOrThrow({ where: { job_id: first.id } })).remaining_acres.toNumber(), 2);
  await moveBooking(row.id, start, ["harvester-2", "operator-5"], true);
  const second = await startJob(row.id, "harvester-2", "operator-5", 1240, "photo", "second");
  const bill = await finishJob(second.id, { end: 1241, acres: 2, photo: "photo", otp: (await issueJobOtp(second.id)).code });
  assert.equal(bill?.total, 1000000n);
  const lines = await db.invoice_line.findMany({ where: { booking_id: row.id }, orderBy: { amount: "desc" } });
  assert.deepEqual(lines.map(line => line.amount), [600000n, 400000n]);
  assert.equal(await db.booking.count({ where: { harvest_id: row.id } }), 1);
  assert.equal((await completeService("harvester-1", 250)).quarantined, true);
  assert.ok((await closeRepair(first.id)).closed_at);
  assert.equal((await db.resource.findUniqueOrThrow({ where: { id: "harvester-1" } })).quarantined, false);
});
