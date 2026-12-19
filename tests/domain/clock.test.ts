import { test, after } from "node:test";
import assert from "node:assert/strict";
import { db } from "../../lib/db";
import { advanceClock, now } from "../../lib/clock";

after(() => db.$disconnect());

test("no owner context denies clock access, one concurrent jump succeeds and is recorded", async () => {
  const before = await now();
  const to = new Date(+before + 60000);
  await assert.rejects(advanceClock(to));
  assert.deepEqual(await now(), before);
  const jump = (target: Date) => db.$queryRaw`SELECT advance_clock(${target}::timestamptz)`;
  const results = await Promise.allSettled([jump(to), jump(to)]);
  assert.equal(results.filter(row => row.status === "fulfilled").length, 1);
  await assert.rejects(jump(before), /clock_must_advance/);
  assert.equal(await db.clock_history.count({ where: { from_time: before, to_time: to } }), 1);
  await db.app_clock.update({ where: { id: 1 }, data: { season_time: before } });
});
