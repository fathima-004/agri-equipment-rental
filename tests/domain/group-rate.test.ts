import { test, after } from "node:test";
import assert from "node:assert/strict";
import { db } from "../../lib/db";
import { now } from "../../lib/clock";
import { createGroup, requestBooking, confirmBooking } from "../../lib/domain/booking";

after(() => db.$disconnect());
test("child keeps the rate agreed at confirmation", async t => {
  const group = await createGroup({ rate: 80000, mode: "ACRE" });
  const start = new Date((await now()).getTime() + 86400000);
  const end = new Date(start.getTime() + 3600000);
  const child = await requestBooking({ farmer_id: "farmer-1", group_id: group.id,
    equipment: "Seed drill", field_id: "field-farmer-1", village_id: "Rampur", deadline: end,
    terms: { mode: "ACRE", rate: 90000, deposit: 0 } });
  t.after(async () => {
    await db.resource_reservation.deleteMany({ where: { booking_id: child.id } });
    await db.booking.delete({ where: { id: child.id } });
    await db.group_agreement.delete({ where: { id: group.id } });
  });
  await confirmBooking(child.id, { resources: ["seed-drill-1"], start, end });
  await db.group_agreement.update({ where: { id: group.id }, data: { rate: 95000 } });
  const saved = await db.booking.findUniqueOrThrow({ where: { id: child.id } });
  assert.deepEqual(saved.terms, { mode: "ACRE", rate: 80000, deposit: 0 });
});
