import { db } from "../../lib/db";
import { createStaff } from "../../lib/domain/users";

const villages = ["Depot", "Rampur", "Sanwer", "Depalpur", "Mhow"];
const fleet = [
  ["MACHINE", "Tractor", 8],
  ["MACHINE", "Harvester", 2],
  ["ATTACHMENT", "Seed drill", 5],
  ["ATTACHMENT", "Rotavator", 4],
  ["ATTACHMENT", "Straw reaper", 2],
  ["TOOL", "Sprayer", 12],
  ["TOOL", "Pump", 2],
  ["OPERATOR", "Operator", 10],
] as const;

async function seed() {
  await db.$transaction(async (tx) => {
    await tx.app_clock.createMany({
      data: [{ id: 1, season_time: new Date("2026-06-01T08:00:00+05:30") }],
      skipDuplicates: true,
    });
    await tx.village.createMany({
      data: villages.map(id => ({
        id, district: "Indore", acres_per_bigha: "0.55", factor_source: "Synthetic demo factor",
      })),
      skipDuplicates: true,
    });
    await tx.travel_time.createMany({
      data: villages.flatMap((origin, i) => villages.map((destination, j) => ({
        origin, destination, minutes: Math.abs(i - j) * 15,
      }))),
      skipDuplicates: true,
    });
    await tx.resource.createMany({
      data: fleet.flatMap(([kind, model, count]) => Array.from({ length: count }, (_, i) => ({
        id: model.toLowerCase().replace(" ", "-") + "-" + (i + 1),
        model, kind,
        hourly_pay: kind === "OPERATOR" ? 15000 : 0,
        engine_hours: kind === "MACHINE" ? 1240 : 0,
        next_service_at: kind === "MACHINE" ? 1500 : null,
      }))),
      skipDuplicates: true,
    });
    const farmers = Array.from({ length: 40 }, (_, i) => ({
      id: "farmer-" + (i + 1),
      name: "Demo farmer " + (i + 1),
      village_id: villages[1 + i % (villages.length - 1)],
      phone: String(9000000000 + i),
    }));
    await tx.farmer.createMany({ data: farmers, skipDuplicates: true });
    await tx.field.createMany({
      data: farmers.map(({ id, village_id }) => ({
        id: "field-" + id, farmer_id: id, village_id, original_area: 5,
        unit: "ACRE", factor: 1, factor_source: "Entered in acres", acres: 5,
      })),
      skipDuplicates: true,
    });
  });
  const password = process.env.DEMO_STAFF_PASSWORD;
  if (!password) return;
  const pin = process.env.DEMO_OPERATOR_PIN;
  if (!pin || !/^\d{4,6}$/.test(pin)) throw new Error("demo_pin_required");
  for (const role of ["owner", "store_manager", "mechanic", "operator"] as const) {
    const email = role + "@dharti.test";
    if (await db.staff_user.findUnique({ where: { email } })) continue;
    if (role === "operator") {
      await createStaff({ role, email, password, phone: "9000000100", pin, resourceId: "operator-1" });
    } else {
      await createStaff({ role, email, password });
    }
  }
}

seed().finally(() => db.$disconnect());
