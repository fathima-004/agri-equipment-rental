import { randomUUID } from "node:crypto";
import { after, test } from "node:test";
import assert from "node:assert/strict";
import { db } from "../../lib/db";
import { now } from "../../lib/clock";
import { requestBooking, confirmBooking, publicQueue, setQueueWindow } from "../../lib/domain/booking";

after(() => db.$disconnect());

test("queue uses deadline, request order and visible approved exceptions", async t => {
  const equipment = randomUUID();
  t.after(async () => { await db.booking.deleteMany({ where: { equipment } }); });
  const base = (await now()).getTime();
  const create = (days: number) => requestBooking({
    farmer_id: "farmer-1", equipment, village_id: "Rampur",
    deadline: new Date(base + days * 86400000),
    terms: { mode: "DAY", rate: 30000, deposit: 100000 },
  });
  const later = await create(3);
  const earlier = await create(2);
  const tied = await create(2);
  assert.deepEqual((await publicQueue(equipment)).map(row => row.token),
    [earlier.token, tied.token, later.token]);
  const window = { estimated_start: new Date(base + 60000), estimated_end: new Date(base + 3600000) };
  await assert.rejects(setQueueWindow(later.id, { ...window, override: { reason: "", approvedBy: "owner" } }));
  await setQueueWindow(later.id, { ...window, override: { reason: "Crop risk", approvedBy: "owner" } });
  assert.deepEqual((await publicQueue(equipment))[0], {
    ...window, token: later.token, override_reason: "Crop risk", approved_by: "owner",
  });
});

test("one sprayer, one winner, failed request stays queued", async t => {
  const resource = randomUUID();
  const start = new Date((await now()).getTime() + 86400000);
  const end = new Date(start.getTime() + 3600000);
  await db.resource.create({ data: { id: resource, kind: "TOOL", model: "Sprayer" } });
  const ids: string[] = [];
  t.after(async () => {
    await db.resource_reservation.deleteMany({ where: { resource_id: resource } });
    await db.booking.deleteMany({ where: { id: { in: ids } } });
    await db.resource.delete({ where: { id: resource } });
  });
  for (const farmer_id of ["farmer-1", "farmer-2"]) {
    const booking = await requestBooking({ farmer_id, village_id: "Depot", equipment: "Sprayer",
      deadline: end, terms: { mode: "DAY", rate: 30000, deposit: 100000 } });
    ids.push(booking.id);
  }
  const results = await Promise.allSettled(ids.map(id => confirmBooking(id, { resources: [resource], start, end })));
  assert.equal(results.filter(r => r.status === "fulfilled").length, 1);
  const waiting = await db.booking.findFirstOrThrow({ where: { id: { in: ids }, state: "REQUESTED" } });
  const row = (await publicQueue("Sprayer")).find(item => item.token === waiting.token);
  assert.ok(row && !("farmer_id" in row));
});

test("both neighbours checked, exact travel accepted and failed insertion rolled back", async t => {
  const resource = randomUUID();
  await db.resource.create({ data: { id: resource, kind: "MACHINE", model: "Tractor", next_service_at: 1500 } });
  const ids: string[] = [];
  t.after(async () => {
    await db.resource_reservation.deleteMany({ where: { resource_id: resource } });
    await db.booking.deleteMany({ where: { id: { in: ids } } });
    await db.resource.delete({ where: { id: resource } });
  });
  const base = (await now()).getTime() + 86400000;
  const at = (minutes: number) => new Date(base + minutes * 60000);
  async function reserve(village_id: string, start: number, end: number) {
    const farmer_id = village_id === "Rampur" ? "farmer-1" : "farmer-2";
    const booking = await requestBooking({ farmer_id, field_id: "field-" + farmer_id, village_id, equipment: "Tractor",
      deadline: at(300), terms: { mode: "HOUR", rate: 100000, deposit: 0 } });
    ids.push(booking.id);
    return confirmBooking(booking.id, { resources: [resource], start: at(start), end: at(end) });
  }
  await reserve("Rampur", 0, 60);
  const last = await reserve("Rampur", 150, 210);
  const inbound = async () => (await db.resource_reservation.findFirstOrThrow({
    where: { booking_id: last.id },
  })).travel_before;
  await assert.rejects(reserve("Sanwer", 74, 135), /resource_overlap/);
  await assert.rejects(reserve("Sanwer", 75, 136), /resource_overlap/);
  assert.equal(await inbound(), 0);
  await reserve("Sanwer", 75, 135);
  assert.equal(await inbound(), 15);
});
