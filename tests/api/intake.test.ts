import { randomUUID } from "node:crypto";
import { test, after } from "node:test";
import assert from "node:assert/strict";
import { POST } from "../../app/api/intake/events/route";
import { db } from "../../lib/db";

after(() => db.$disconnect());
test("intake authenticates, deduplicates missed calls and stores drafts", async t => {
  const provider = randomUUID();
  const token = randomUUID();
  const original = process.env.INTAKE_TOKEN;
  process.env.INTAKE_TOKEN = token;
  t.after(async () => {
    if (original === undefined) delete process.env.INTAKE_TOKEN;
    else process.env.INTAKE_TOKEN = original;
    await db.callback_ticket.deleteMany({ where: { intake_event: { provider } } });
    await db.intake_event.deleteMany({ where: { provider } });
  });
  const send = (channel: string, key: string = token) => POST(new Request("http://localhost/api/intake/events", {
    method: "POST", headers: { authorization: "Bearer " + key },
    body: JSON.stringify({ provider, event_id: channel, phone: "9000000000", channel, message: "tractor kal" }),
  }));
  assert.equal((await send("call", "bad")).status, 401);
  assert.equal((await send("bad")).status, 400);
  const responses = await Promise.all([send("missed_call"), send("missed_call")]);
  assert.deepEqual(await responses[0].json(), await responses[1].json());
  assert.equal(await db.callback_ticket.count({ where: { intake_event: { provider } } }), 1);
  await send("whatsapp");
  const events = await db.intake_event.findMany({ where: { provider } });
  assert.equal(events.length, 2);
  assert.ok(events.find(e => e.channel === "whatsapp")?.draft);
});
