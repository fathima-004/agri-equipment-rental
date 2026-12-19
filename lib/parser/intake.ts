import { Prisma } from "@prisma/client";

const aliases = [
  ["Rotavator", /रोटावेटर|rot[ao]vat[eo]r/],
  ["Seed drill", /सीड\s*ड्रिल|seed\s*drill/],
  ["Harvester", /हार्वेस्टर|harvester|combine/],
  ["Sprayer", /स्प्रेयर|sprayer|spray pump/],
  ["Tractor", /ट्रैक्टर|tractor/],
  ["Pump", /पंप|pump/],
  ["Straw reaper", /स्ट्रॉ रीपर|straw reaper/],
] as const;
const days = [["आज", "aaj", "today"], ["कल", "kal", "tomorrow"], ["परसों", "परसो", "parso", "parson"]];
const hindiVillages: Record<string, string> = {
  Rampur: "रामपुर", Sanwer: "सांवेर", Depalpur: "देपालपुर", Mhow: "महू",
};
type Village = { id: string; acres_per_bigha: Prisma.Decimal };

export function parseIntake(message: string, clock: Date, villages: Village[]) {
  const text = message.toLowerCase().replace(/[०-९]/g, digit => String(digit.charCodeAt(0) - 2406))
    .replace(/[।,?!]/g, " ");
  const words = text.split(/\s+/);
  const machine = aliases.find(([, pattern]) => pattern.test(text))?.[0] ?? null;
  const offset = days.findIndex(options => options.some(day => words.includes(day)));
  const date = offset < 0 ? null :
    new Date(clock.getTime() + 330 * 60000 + offset * 86400000).toISOString().slice(0, 10);
  const compact = text.replace(/\s/g, "");
  const matches = villages.filter(v => v.id !== "Depot" &&
    (compact.includes(v.id.toLowerCase().replace(/\s/g, "")) ||
      (hindiVillages[v.id] && compact.includes(hindiVillages[v.id]))));
  const village = matches.length === 1 ? matches[0] : null;
  const area = text.match(/(?<![-.\d])(\d+(?:\.\d+)?)\s*(बीघा|bigha|एकड़|एकड|acres?)/);
  const bigha = area && ["बीघा", "bigha"].includes(area[2]);
  const factor = bigha ? village?.acres_per_bigha : 1;
  const acres = area && factor ? new Prisma.Decimal(area[1]).mul(factor).toDecimalPlaces(2) : null;
  const valid = acres && acres.gt(0) && acres.lte(200);
  const duration = text.match(/(\d+|एक|दो|तीन|do)\s*(?:दिन|din|days?)/)?.[1];
  const numbers: Record<string, number> = { एक: 1, दो: 2, तीन: 3, do: 2 };
  const dues = /बाकी|बकाया|baaki|baki|dues?|balance/.test(text);
  const intents: string[] = [];
  if (machine || area || /booking|बुकिंग/.test(text)) intents.push("booking");
  if (dues) intents.push("dues");
  return {
    intents, machine, date, village: village?.id ?? null,
    area: area ? { value: area[1], unit: bigha ? "BIGHA" : "ACRE" } : null,
    acres: valid ? acres.toFixed(2) : null,
    days: duration ? numbers[duration] ?? Number(duration) : null,
    requiresVerification: dues, requiresConfirmation: true,
    confidence: {
      machine: machine ? "high" : "review", date: date ? "high" : "review",
      village: village ? "high" : "review", acres: valid ? "high" : "review",
    },
  };
}
