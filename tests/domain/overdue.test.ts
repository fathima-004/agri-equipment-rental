import { test, after } from "node:test";
import assert from "node:assert/strict";
import { db } from "../../lib/db";
import { now } from "../../lib/clock";
import { requestBooking, confirmBooking } from "../../lib/domain/booking";
import { handover, receive } from "../../lib/domain/rental";
import { processOverdue } from "../../lib/domain/overdue";

after(() => db.$disconnect());

test("overdue stages fire once, warn future hires and close recovery on receipt", async t => {
  const start = await now();
  const at = (hours: number) => new Date(+start + hours * 3600000);
  const set = (season_time: Date) => db.app_clock.update({ where: { id: 1 }, data: { season_time } });
  t.after(async () => { await set(start); });
  const asset = "sprayer-8";
  const create = async (from: number, until: number) => {
    const row = await requestBooking({ farmer_id: "farmer-4", equipment: "Sprayer",
      village_id: "Depot", deadline: at(until), terms: { mode: "DAY", rate: 30000, deposit: 100000 } });
    await confirmBooking(row.id, { resources: [asset], start: at(from), end: at(until) });
    return row.id;
  };
  const booking_id = await create(0, 48);
  const waiting = await create(230, 260);
  await handover(booking_id, asset, 1);
  for (const [hours, kind] of [[24,"RETURN_24H"], [46,"RETURN_2H"], [72,"FOLLOW_UP"],
    [120,"MANAGER_ALERT"], [216,"RECOVERY"]] as const) {
    await set(at(hours - 1));
    await processOverdue();
    assert.equal(await db.outbox.count({ where: { booking_id, kind } }), 0);
    await set(at(hours));
    await Promise.all([processOverdue(), processOverdue()]);
    assert.equal(await db.outbox.count({ where: { booking_id, kind } }), 1);
  }
  assert.equal(await db.outbox.count({ where: { booking_id: waiting, kind: "TOOL_DELAY" } }), 1);
  const recovery = () => db.recovery_case.findUniqueOrThrow({ where: { booking_id } });
  assert.equal((await recovery()).closed_at, null);
  await receive(booking_id, asset);
  await processOverdue();
  assert.deepEqual((await recovery()).closed_at, at(216));
});
