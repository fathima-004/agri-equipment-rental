import { test } from "node:test";
import assert from "node:assert/strict";
import { Prisma } from "@prisma/client";
import { parseIntake } from "../../lib/parser/intake";

const clock = new Date("2026-06-30T19:30:00Z");
const villages = [{ id: "Rampur", acres_per_bigha: new Prisma.Decimal("0.55") }];
const cases = [
  ["रामपुर १२ बीघा रोटावेटर कल", "Rotavator", "6.60", "2026-07-02"],
  ["12 bigha rotavator kal", "Rotavator", null, "2026-07-02"],
  ["आज २ एकड़ सीड ड्रिल", "Seed drill", "2.00", "2026-07-01"],
  ["परसों हार्वेस्टर", "Harvester", null, "2026-07-03"],
  ["sprayer today", "Sprayer", null, "2026-07-01"],
  ["5.5 acres tractor tomorrow", "Tractor", "5.50", "2026-07-02"],
  ["ट्रैक्टर आज", "Tractor", null, "2026-07-01"],
  ["rAm pur 10 bigha seed drill", "Seed drill", "5.50", null],
  ["pump parso", "Pump", null, "2026-07-03"],
  ["पंप कल", "Pump", null, "2026-07-02"],
  ["combine 201 acres", "Harvester", null, null],
  ["straw reaper aaj", "Straw reaper", null, "2026-07-01"],
  ["सीड ड्रिल १.५ एकड़", "Seed drill", "1.50", null],
  ["स्प्रेयर चाहिए", "Sprayer", null, null],
] as const;

for (const [phrase, machine, acres, date] of cases) {
  test(phrase, () => {
    const draft = parseIntake(phrase, clock, villages);
    assert.deepEqual([draft.machine, draft.acres, draft.date], [machine, acres, date]);
    assert.deepEqual(draft.intents, ["booking"]);
  });
}
test("multiple intents need human confirmation and verification", () => {
  const draft = parseIntake("कल दो दिन के लिए स्प्रेयर चाहिए, और मेरा कितना बाकी है?", clock, villages);
  assert.deepEqual(draft.intents, ["booking", "dues"]);
  assert.equal(draft.days, 2);
  assert.ok(draft.requiresVerification && draft.requiresConfirmation);
});
