import { test, after } from "node:test";
import assert from "node:assert/strict";
import { db } from "../../lib/db";
import { dieselFlags } from "../../lib/domain/dispatch";

after(() => db.$disconnect());
const runSeason = process.argv.includes("--season") || process.env.TEST_SEASON === "1";
test("season receipts reconcile to immutable journals after replay", { skip: !runSeason }, async () => {
  assert.equal(await db.booking.count({ where: { harvest_id: null } }), 300);
  assert.equal(await db.booking.count({ where: { harvest_id: { not: null } } }), 20);
  assert.ok((await dieselFlags()).some(row => row.machine_id === "tractor-2" && row.samples >= 5));
  assert.equal(await db.invoice.count(), 300);
  assert.equal(await db.payment.count(), 240);
  assert.equal(await db.diesel_fill.count(), 200);
  assert.equal(await db.rental.count({ where: { decision: "DAMAGED" } }), 3);
  const payments = await db.payment.aggregate({ _sum: { amount: true } });
  const bills = await db.invoice.aggregate({ _sum: { paid: true } });
  const ledger = await db.ledger_line.aggregate({ where: { account: "receivable" }, _sum: { credit: true } });
  assert.equal(payments._sum.amount, bills._sum.paid);
  assert.equal(payments._sum.amount, ledger._sum.credit);
});
