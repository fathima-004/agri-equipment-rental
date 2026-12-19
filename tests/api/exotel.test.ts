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

test("voice webhook stores one reviewable draft, handles retries and isolates recording downloads", async t => {
  const { acceptCall, recordingUrl, recognize } = await import("../../app/api/exotel/voice");
  const { readFile } = await import("node:fs/promises");
  const sample = process.env.EXOTEL_TEST_AUDIO;
  const key = randomBytes(24).toString("hex");
  const voiceKey = randomBytes(24).toString("hex");
  const CallSid = randomUUID();
  const where = { provider: "exotel-voice", event_id: CallSid };
  const source = "https://recordings.exotel.com/exotelrecordings/test/call.mp3";
  assert.equal(recordingUrl("https://recordings.exotel.com@localhost/exotelrecordings/test/call.mp3"), null);
  assert.equal(recordingUrl(source.replace("https:", "http:")), null);
  let runs = 0;
  const server = exotelServer(key, voiceKey, (id, phone, url) => acceptCall(id, phone, url, async () => {
    runs++;
    return sample ? recognize(await readFile(sample)) : "कल दो एकड़ ट्रैक्टर चाहिए। कितना बाकी है?";
  })).listen(0, "127.0.0.1");
  await once(server, "listening");
  t.after(async () => {
    server.close();
    await db.intake_event.deleteMany({ where });
  });
  const address = server.address();
  assert.ok(address && typeof address !== "string");
  const url = "http://127.0.0.1:" + address.port + "/api/webhooks/exotel/voice/";
  const form = new URLSearchParams({ CallSid, From: "09000000000" });
  assert.equal((await fetch(url + key + "?" + form)).status, 404);
  assert.equal((await fetch(url + voiceKey + "?" + form)).status, 200);
  assert.equal(runs, 0);
  form.set("RecordingUrl", source);
  for (let i = 0; i < 2; i++) {
    assert.equal((await fetch(url + voiceKey, { method: "POST", body: form })).status, 200);
  }
  const deadline = Date.now() + (sample ? 125000 : 3000);
  for (;;) {
    const event = await db.intake_event.findFirstOrThrow({ where, include: { callback_ticket: true } });
    if (event.draft || Date.now() > deadline) {
      assert.equal(event.channel, "call");
      assert.equal(event.callback_ticket, null);
      assert.equal(runs, 1);
      const draft = event.draft as Record<string, unknown>;
      if (sample) console.log(event.message, draft);
      assert.deepEqual(draft?.intents, ["booking", "dues"]);
      assert.equal(draft.machine, "Tractor");
      assert.equal(draft.acres, "2.00");
      assert.ok(draft.date && draft.requiresVerification && draft.requiresConfirmation);
      break;
    }
    await new Promise(resolve => setTimeout(resolve, sample ? 500 : 25));
  }
});
