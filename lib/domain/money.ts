import { randomUUID } from "node:crypto";
import { z } from "zod";
import { db } from "../db";
import { now } from "../clock";
import { day, post, scheduleReminders } from "./billing";
import { requireRole } from "./access";

type Actor = { role: "owner" | "farmer" | "store" | "operator"; id: string };
const text = z.string().trim().min(1).max(500);
const amount = z.bigint().positive().max(9223372036854775807n);

export function readInvoice(actor: Actor, booking_id: string) {
  requireRole(actor.role, ["owner", "farmer"]);
  return db.invoice.findFirstOrThrow({
    where: { booking_id, booking: actor.role === "farmer" ? { farmer_id: actor.id } : undefined },
    include: { invoice_line: true, allocation: true },
  });
}

export async function afterMandi(actor: Actor, booking_id: string, crop: string, due_at: Date) {
  requireRole(actor.role, ["owner"]);
  return db.$transaction(async tx => {
    if (z.date().parse(due_at) <= await now(tx)) throw new Error("future_date_required");
    const bill = await tx.invoice.update({ where: { booking_id, booking: { state: "BILLED" } },
      data: { crop: text.parse(crop), due_at } });
    await scheduleReminders(tx, booking_id, due_at);
    return bill;
  });
}

export async function remindersDue() {
  const time = await now();
  return db.outbox.findMany({ where: {
    kind: "REMINDER", sent_at: null, scheduled_at: { lte: time },
    booking: { state: "BILLED", invoice: { disputed: false } },
  }, orderBy: { scheduled_at: "asc" } });
}

export function createClaim(actor: Actor, machine_id: string, cost: bigint) {
  requireRole(actor.role, ["owner"]);
  amount.parse(cost);
  return db.$transaction(async tx => {
    await tx.resource.findFirstOrThrow({ where: { id: machine_id, model: "Harvester" } });
    return tx.subsidy.create({ data: { id: randomUUID(), machine_id, cost, amount: (cost * 40n + 50n) / 100n } });
  });
}

export function changeClaim(actor: Actor, id: string, state: string) {
  requireRole(actor.role, ["owner"]);
  return db.$transaction(async tx => {
    const claim = await tx.subsidy.update({ where: { id }, data: { state: text.parse(state) } });
    if (state === "PAID") await post(tx, null, "Subsidy", claim.amount, "cash", "subsidy", "claim-" + id);
    return claim;
  });
}

export async function addEmi(actor: Actor, loan: string, due_at: Date, value: bigint) {
  requireRole(actor.role, ["owner"]);
  return db.instalment.create({ data: { id: randomUUID(), loan: text.parse(loan),
    due_at: z.date().parse(due_at), amount: amount.parse(value) } });
}

export async function forecast(actor: Actor) {
  requireRole(actor.role, ["owner"]);
  const time = await now();
  const due_at = { gte: time, lt: new Date(+time + 30 * day) };
  const [loans, bills] = await Promise.all([
    db.instalment.findMany({ where: { due_at, paid_at: null }, orderBy: { due_at: "asc" } }),
    db.invoice.aggregate({ where: { due_at, disputed: false }, _sum: { total: true, paid: true } }),
  ]);
  return { loans, out: loans.reduce((sum, item) => sum + item.amount, 0n),
    incoming: (bills._sum.total ?? 0n) - (bills._sum.paid ?? 0n) };
}

export async function operatorPay(actor: Actor) {
  requireRole(actor.role, ["owner", "operator"]);
  return db.$queryRaw<{ operator_id: string; pay: bigint }[]>`
    SELECT operator_id, round(sum((meter_end-meter_start-pause_minutes/60.0)*hourly_pay))::bigint AS pay
    FROM job JOIN resource ON resource.id=operator_id
    WHERE finished_at IS NOT NULL AND (${actor.role}='owner' OR operator_id=${actor.id})
    GROUP BY operator_id ORDER BY operator_id`;
}

const ticket = z.object({
  booking_id: text, category: z.enum(["STOPPED","BILL","SERVICE","OTHER"]),
  detail: text, asset_id: text.optional(),
});
export function complain(actor: Actor, input: z.input<typeof ticket>) {
  requireRole(actor.role, ["owner", "farmer", "store"]);
  const data = ticket.parse(input);
  return db.$transaction(async tx => {
    const { booking_id, asset_id } = data;
    await tx.booking.findFirstOrThrow({ where: {
      id: booking_id, farmer_id: actor.role === "farmer" ? actor.id : undefined,
    } });
    if (asset_id || data.category === "STOPPED") {
      if (!asset_id) throw new Error("asset_required");
      await tx.resource_reservation.findFirstOrThrow({ where: { booking_id, resource_id: asset_id,
        resource: { kind: { not: "OPERATOR" } } } });
      if (data.category === "STOPPED") await tx.resource.update({ where: { id: asset_id }, data: { quarantined: true } });
    }
    if (data.category === "BILL") {
      await tx.invoice.update({ where: { booking_id }, data: { disputed: true } });
    }
    return tx.complaint.create({ data: { ...data, id: randomUUID(), opened_at: await now(tx) } });
  });
}

export function resolveComplaint(actor: Actor, id: string, resolution: string) {
  requireRole(actor.role, ["owner"]);
  return db.$transaction(async tx => {
    const row = await tx.complaint.update({ where: { id, status: "OPEN" },
      data: { status: "RESOLVED", resolution: text.parse(resolution) } });
    if (row.category === "BILL") {
      const booking_id = row.booking_id;
      await tx.$queryRaw`SELECT booking_id FROM invoice WHERE booking_id=${booking_id} FOR UPDATE`;
      const open = await tx.complaint.count({ where: { booking_id, category: "BILL", status: "OPEN" } });
      if (!open) await tx.invoice.update({ where: { booking_id }, data: { disputed: false } });
    }
    return row;
  });
}
