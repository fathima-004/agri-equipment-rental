import { after, test } from "node:test";
import assert from "node:assert/strict";
import { db } from "../../lib/db";
import { now } from "../../lib/clock";
import { day } from "../../lib/domain/billing";
import { recordPayment } from "../../lib/domain/activity";
import { requestBooking, confirmBooking } from "../../lib/domain/booking";
import { handover, receive, settle } from "../../lib/domain/rental";
import { addEmi, afterMandi, changeClaim, complain, createClaim, forecast,
  readInvoice, remindersDue, resolveComplaint } from "../../lib/domain/money";

const owner = { role: "owner", id: "owner" } as const;
const store = { role: "store", id: "store" } as const;
const farmer = { role: "farmer", id: "farmer-3" } as const;
after(() => db.$disconnect());

test("invoice isolation, dispute, pay after mandi, partial payments, retry and cancellation", async () => {
  const start = await now();
  const deadline = new Date(+start + day);
  const create = async (asset: string) => {
    const row = await requestBooking({ farmer_id: farmer.id, equipment: "Pump", village_id: "Depot",
      terms: { mode: "DAY", rate: 30000, deposit: 100000 }, deadline });
    await confirmBooking(row.id, { resources: [asset], start, end: deadline });
    await handover(row.id, asset, 1);
    await receive(row.id, asset);
    await settle(row.id, owner.id, { decision: "CLEAN" });
    return row.id;
  };
  const booking_id = await create("pump-1");
  const second = await create("pump-2");
  assert.throws(() => readInvoice(store, booking_id));
  await assert.rejects(readInvoice({ role: "farmer", id: "farmer-4" }, booking_id));
  assert.equal((await readInvoice(farmer, booking_id)).total, 30000n);
  await afterMandi(owner, booking_id, "Wheat", new Date(+start + 4 * day));
  assert.equal(await db.outbox.count({ where: { booking_id, kind: "REMINDER" } }), 3);
  const complaint = await complain(farmer, { booking_id, category: "BILL", detail: "Review dates" });
  await db.app_clock.update({ where: { id: 1 }, data: { season_time: deadline } });
  assert.ok(!(await remindersDue()).some(r => r.booking_id === booking_id));
  assert.throws(() => resolveComplaint(store, complaint.id, "ok"));
  await resolveComplaint(owner, complaint.id, "Dates checked");
  assert.ok((await remindersDue()).some(r => r.booking_id === booking_id));
  const payment = { id: "upi-1", farmer_id: farmer.id, amount: 35000n, method: "UPI" } as const;
  const [a,b] = await Promise.all([recordPayment(payment), recordPayment(payment)]);
  assert.equal(a.receipt, b.receipt);
  assert.equal(a.allocation.length, 2);
  assert.equal((await readInvoice(farmer, second)).paid, 30000n);
  await assert.rejects(recordPayment({ ...payment, id: "over" }), /overpayment/);
  assert.equal((await readInvoice(farmer, booking_id)).paid, 5000n);
  await recordPayment({ ...payment, id: "cash", method: "CASH", amount: 25000n });
  assert.equal(await db.outbox.count({ where: { booking_id, kind: "REMINDER" } }), 0);
  await db.app_clock.update({ where: { id: 1 }, data: { season_time: start } });
});

test("only owners administer EMI and subsidy, claim enters cash once at payment", async () => {
  assert.throws(() => createClaim(store, "harvester-1", 10000n));
  const claim = await createClaim(owner, "harvester-1", 10000n);
  assert.equal(claim.amount, 4000n);
  await assert.rejects(changeClaim(owner, claim.id, "PAID"));
  for (const state of ["SUBMITTED","REJECTED","RESUBMITTED","VERIFIED","APPROVED"]) {
    await changeClaim(owner, claim.id, state);
  }
  assert.equal(await db.journal_entry.count({ where: { description: "Subsidy" } }), 0);
  await changeClaim(owner, claim.id, "PAID");
  await assert.rejects(changeClaim(owner, claim.id, "PAID"));
  assert.equal(await db.journal_entry.count({ where: { description: "Subsidy" } }), 1);
  const time = await now();
  await assert.rejects(addEmi(store, "Loan", time, 1000n));
  await addEmi(owner, "Loan", time, 1000n);
  await addEmi(owner, "Loan", new Date(+time + day * 31), 5000n);
  assert.equal((await forecast(owner)).out, 1000n);
});
