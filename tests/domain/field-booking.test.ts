import { test, after } from "node:test";
import assert from "node:assert/strict";
import { Prisma } from "@prisma/client";
import { db } from "../../lib/db";
import { now } from "../../lib/clock";
import { createGroup, requestBooking, confirmBooking } from "../../lib/domain/booking";
import { jobCharge } from "../../lib/domain/billing";

after(() => db.$disconnect());

test("field work requires a field and refuses daily pricing even after group repricing", async () => {
  const start = await now();
  const deadline = new Date(+start + 3600000);
  const data = { farmer_id: "farmer-1", village_id: "Rampur", equipment: "Tractor", deadline,
    terms: { mode: "HOUR", rate: 100000, deposit: 0 } } as const;
  await assert.rejects(requestBooking(data), /field_required/);
  await assert.rejects(requestBooking({ ...data, field_id: "field-farmer-1",
    terms: { ...data.terms, mode: "DAY" } }), /invalid_field_rate/);
  assert.throws(() => jobCharge("DAY", 1, new Prisma.Decimal(1), new Prisma.Decimal(5)), /invalid_field_rate/);
  const group = await createGroup(data.terms);
  const request = await requestBooking({ ...data, group_id: group.id, field_id: "field-farmer-1" });
  await db.group_agreement.update({ where: { id: group.id }, data: { mode: "DAY" } });
  await assert.rejects(confirmBooking(request.id, { start, end: deadline, resources: ["tractor-1"] }), /invalid_field_rate/);
  assert.equal((await db.booking.findUniqueOrThrow({ where: { id: request.id } })).state, "REQUESTED");
});
