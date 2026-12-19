// Run on a disposable, freshly seeded database. These tests post immutable journals.
import { test, after } from "node:test";
import assert from "node:assert/strict";
import { db } from "../../lib/db";
import { now } from "../../lib/clock";
import { requestBooking, confirmBooking } from "../../lib/domain/booking";
import { handover, receive, settle, expireOffers, resolveOffer } from "../../lib/domain/rental";
import { startJob, finishJob, issueJobOtp } from "../../lib/domain/job";
import { createStaff } from "../../lib/domain/users";
import { randomUUID } from "node:crypto";
import { day, lastFour, refundAmount, toolDays } from "../../lib/domain/billing";
import { returnToolToService } from "../../lib/domain/maintenance";

const setTime = (season_time: Date) => db.app_clock.update({ where: { id: 1 }, data: { season_time } });
after(() => db.$disconnect());

test("grace period, ID and refund limits", () => {
  const start = new Date(0);
  const due = new Date(day);
  assert.equal(toolDays(start, due, new Date(day + 7200000)).late, 0);
  assert.equal(toolDays(start, due, new Date(day + 7800000)).late, 1);
  assert.throws(() => lastFour.parse("123456789012"));
  assert.throws(() => refundAmount(100n).parse(101n));
});

test("duplicate scans, late return, deposit liability and offer expiry", async () => {
  const start = await now();
  const at = (days: number) => new Date(+start + days * day);
  const request = () => requestBooking({ farmer_id: "farmer-1", equipment: "Sprayer",
    village_id: "Depot", deadline: at(10), terms: { rate: 30000, deposit: 100000, mode: "DAY" } });
  const { id } = await request();
  await confirmBooking(id, { resources: ["sprayer-1"], start, end: at(2) });
  await Promise.all([handover(id, "sprayer-1", 1), handover(id, "sprayer-1", 1)]);
  assert.equal(await db.journal_entry.count({ where: { booking_id: id } }), 1);
  await assert.rejects(db.rental.update({ where: { booking_id: id }, data: { refund: 100001 } }));
  await assert.rejects(db.farmer.update({ where: { id: "farmer-1" }, data: { id_last_four: "123456789012" } }));
  await setTime(at(5));
  await receive(id, "sprayer-1");
  await setTime(at(6));
  const review = { decision: "DAMAGED", repair: 25000, value: 64000 } as const;
  assert.equal((await settle(id, "staff", review)).total, 150000n);
  await settle(id, "staff", review);
  assert.equal((await db.rental.findUniqueOrThrow({ where: { booking_id: id } })).refund, 75000n);
  const balance = await db.ledger_line.aggregate({ where: { journal_entry: { booking_id: id },
    account: "deposit_liability" }, _sum: { debit: true, credit: true } });
  assert.equal(balance._sum.debit, balance._sum.credit);
  const clean = await request();
  await confirmBooking(clean.id, { resources: ["sprayer-2"], start: at(6), end: at(7) });
  await handover(clean.id, "sprayer-2", 1);
  const first = await request();
  const second = await request();
  await setTime(at(7));
  await receive(clean.id, "sprayer-2");
  await settle(clean.id, "staff", { decision: "CLEAN" });
  await setTime(new Date(+at(7) + 7200000));
  const history = (booking_id: string) => db.tool_offer.findMany({ where: { booking_id }, orderBy: { id: "asc" } });
  const position = (id: string) => db.booking.findUniqueOrThrow({ where: { id }, select: { state: true, token: true } });
  await Promise.all([expireOffers(), expireOffers()]);
  const [expired] = await history(first.id);
  assert.equal(expired.status, "EXPIRED");
  assert.deepEqual(await position(first.id), { state: "REQUESTED", token: first.token });
  const [next] = await history(second.id);
  assert.equal(next.status, "OPEN");
  await resolveOffer(second.id, "SKIP", next.id);
  assert.deepEqual(await position(second.id), { state: "REQUESTED", token: second.token });

  await resolveOffer(first.id, "SKIP", expired.id);
  const retry = await history(first.id);
  assert.deepEqual(retry.map(row => row.status), ["EXPIRED", "OPEN"]);
  await resolveOffer(first.id, "SKIP", retry[1].id);
  assert.deepEqual(await position(first.id), { state: "CANCELLED", token: first.token });
  assert.deepEqual((await history(first.id)).map(row => row.status), ["EXPIRED", "SKIPPED"]);
  const accepted = (await history(second.id))[1];
  await resolveOffer(second.id, at(9), accepted.id);
  assert.deepEqual(await position(second.id), { state: "CONFIRMED", token: second.token });
  assert.deepEqual((await history(second.id)).map(row => row.status), ["SKIPPED", "ACCEPTED"]);
  const waiting = await request();
  const offer = await returnToolToService("sprayer-1");
  assert.equal(offer?.booking_id, waiting.id);
  await assert.rejects(returnToolToService("sprayer-1"), /quarantined_tool_required/);
  await setTime(start);
});

test("one approved hour off a five-hour job bills 4000 rupees once", async () => {
  const start = await now();
  const end = new Date(+start + 18000000);
  const booking = await requestBooking({ farmer_id: "farmer-1", field_id: "field-farmer-1",
    village_id: "Rampur", equipment: "Tractor", deadline: end, terms: { mode: "HOUR", rate: 100000, deposit: 0 } });
  await confirmBooking(booking.id, { start, end, resources: ["tractor-1", "operator-1"] });
  const job = await startJob(booking.id, "tractor-1", "operator-1", 1240, "open.jpg", booking.id);
  process.env.DEMO_MODE = "true";
  const manager = await createStaff({ role: "store_manager", email: randomUUID() + "@dharti.test", password: randomUUID() });
  const mechanic = await createStaff({ role: "mechanic", email: randomUUID() + "@dharti.test", password: randomUUID() });
  const input = { end: 1245, acres: 5, pauseMinutes: 60, reason: "Mud", approvedBy: manager.id,
    otp: (await issueJobOtp(job.id)).code, photo: "end.jpg" };
  await assert.rejects(finishJob(job.id, { ...input, approvedBy: undefined }));
  await assert.rejects(finishJob(job.id, { ...input, approvedBy: mechanic.id }), /pause_approval_required/);
  for (let i = 0; i < 3; i++) {
    await assert.rejects(finishJob(job.id, { ...input, otp: "000000" }), /invalid_job_otp/);
  }
  await assert.rejects(finishJob(job.id, input), /job_otp_required/);
  input.otp = (await issueJobOtp(job.id)).code;
  await assert.rejects(finishJob(job.id, { ...input, end: 1239 }));
  await assert.rejects(finishJob(job.id, { ...input, acres: 6 }));
  await assert.rejects(db.job.update({ where: { id: job.id }, data: { meter_end: 1239 } }));
  await assert.rejects(db.job.update({ where: { id: job.id }, data: { acres_done: 6 } }));
  await setTime(end);
  assert.equal((await finishJob(job.id, input))?.total, 400000n);
  const saved = await db.job.findUniqueOrThrow({ where: { id: job.id } });
  assert.deepEqual(saved.verified_at, end);
  assert.equal(saved.pause_approved_by, manager.id);
  assert.equal(await db.job_challenge.count({ where: { job_id: job.id } }), 0);
  assert.equal((await finishJob(job.id, input))?.total, 400000n);
  await setTime(start);
});
