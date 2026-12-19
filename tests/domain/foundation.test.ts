// Run after seeding a dedicated test database with prisma/seed/base.ts.
import { test, after } from "node:test";
import assert from "node:assert/strict";
import { randomUUID } from "node:crypto";
import { db } from "../../lib/db";
import { now } from "../../lib/clock";

after(() => db.$disconnect());

test("clock, booking, reservation and dispatch guards", async () => {
  const rollback = new Error("rollback test data");
  await assert.rejects(db.$transaction(async tx => {
    const instant = new Date("2026-08-01T10:00:00+05:30");
    await tx.app_clock.update({ where: { id: 1 }, data: { season_time: instant } });
    assert.deepEqual(await now(tx), instant);
    const first = randomUUID();
    const second = randomUUID();
    const terms = { mode: "HOUR", rate: 100000, deposit: 0 };
    await tx.booking.createMany({
      data: [first, second].map(id => ({
        id, terms, farmer_id: "farmer-1", field_id: "field-farmer-1",
        village_id: "Rampur", requested_at: instant, deadline: instant,
      })),
    });

    async function fails(write: () => Promise<unknown>, error: RegExp) {
      await tx.$executeRaw`SAVEPOINT guard_test`;
      await assert.rejects(write(), error);
      await tx.$executeRaw`ROLLBACK TO guard_test`;
    }
    await fails(() => tx.$executeRaw`UPDATE booking SET state='PAID' WHERE id=${first}`, /invalid_transition/);
    await tx.$executeRaw`UPDATE booking SET state='CONFIRMED' WHERE id=${first}`;
    await fails(() => tx.$executeRaw`UPDATE booking SET terms='{}' WHERE id=${first}`, /frozen_terms/);
    await tx.$executeRaw`UPDATE resource SET engine_hours=next_service_at WHERE id='tractor-1'`;
    await fails(() => tx.$executeRaw`
      INSERT INTO job(id, booking_id, machine_id, meter_start)
      VALUES (${first}, ${first}, 'tractor-1', 1500)`, /service_due/);

    const reserve = (id: string, start: Date) => tx.$executeRaw`
      INSERT INTO resource_reservation
        (booking_id, resource_id, starts_at, ends_at, travel_before, travel_after, state)
      VALUES (${id}, 'tractor-2', ${start}, ${start}::timestamptz + interval '1 hour', 15, 15, 'HELD')`;
    await reserve(first, instant);
    await fails(() => reserve(second, new Date(instant.getTime() + 89 * 60000)), /resource_overlap/);
    await reserve(second, new Date(instant.getTime() + 90 * 60000));
    throw rollback;
  }), error => error === rollback);
});

test("journal allows intermediate imbalance and rejects it at commit", async () => {
  let reachedCommit = false;
  await assert.rejects(db.$transaction(async tx => {
    const id = randomUUID();
    await tx.journal_entry.create({ data: { id, posted_at: await now(tx), description: "test" } });
    await tx.ledger_line.create({ data: { entry_id: id, debit: 100n, account: "cash" } });
    await tx.ledger_line.create({ data: { entry_id: id, credit: 100n, account: "hire" } });
    await tx.$executeRaw`SET CONSTRAINTS ALL IMMEDIATE`;
    await tx.$executeRaw`SET CONSTRAINTS ALL DEFERRED`;
    await tx.ledger_line.create({ data: { entry_id: id, debit: 1n, account: "cash" } });
    reachedCommit = true;
  }), /unbalanced_entry/);
  assert.ok(reachedCommit);
});
