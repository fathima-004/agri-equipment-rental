import { test, after } from "node:test";
import assert from "node:assert/strict";
import { randomBytes, randomUUID } from "node:crypto";
import { once } from "node:events";
import { db } from "../../lib/db";
import { exotelServer } from "../../app/api/exotel/bridge";

after(() => db.$disconnect());

test("Exotel GET, form and JSON retries create a single callback and expose only the keyed path", async t => {
  const previous = process.env.INTAKE_TOKEN;
  process.env.INTAKE_TOKEN = randomUUID();
  const key = randomBytes(24).toString("hex");
  const server = exotelServer(key).listen(0, "127.0.0.1");
  await once(server, "listening");
  const CallSid = randomUUID();
  const where = { provider: "exotel", event_id: CallSid };
  t.after(async () => {
    server.close();
    if (previous === undefined) delete process.env.INTAKE_TOKEN;
    else process.env.INTAKE_TOKEN = previous;
    await db.callback_ticket.deleteMany({ where: { intake_event: where } });
    await db.intake_event.deleteMany({ where });
  });
  const address = server.address();
  assert.ok(address && typeof address !== "string");
  const origin = "http://127.0.0.1:" + address.port;
  const url = origin + "/api/webhooks/exotel/" + key;
  const form = new URLSearchParams({ CallSid, From: "+91 90000 00000" });
  assert.equal((await fetch(origin + "/money")).status, 404);
  assert.equal((await fetch(url + "wrong?" + form)).status, 404);
  assert.equal((await fetch(url)).status, 400);
  assert.equal((await fetch(url, { method: "POST", body: form })).status, 200);
  assert.equal((await fetch(url + "?" + form)).status, 200);
  const body = JSON.stringify({ CallSid, CallFrom: "09000000000", channel: "call" });
  assert.equal((await fetch(url, { method: "POST", body })).status, 200);
  const event = await db.intake_event.findFirstOrThrow({ where, include: { callback_ticket: true } });
  assert.equal(event.channel, "missed_call");
  assert.equal(event.phone, "9000000000");
  assert.equal(event.callback_ticket?.owner, "store_manager");
});
