import { Prisma } from "@prisma/client";
import { z } from "zod";
import { now } from "../clock";

export type Tx = Prisma.TransactionClient;
export const day = 86400000;
export const terms = z.object({
  mode: z.enum(["HOUR", "ACRE", "DAY"]), rate: z.int().nonnegative(), deposit: z.int().nonnegative(),
});
export const lastFour = z.string().regex(/^[0-9]{4}$/);
export const refundAmount = (deposit: bigint) => z.bigint().min(0n).max(deposit);

export async function lockBooking(tx: Tx, id: string) {
  await tx.$queryRaw`SELECT id FROM booking WHERE id=${id} FOR UPDATE`;
  return tx.booking.findUniqueOrThrow({ where: { id } });
}

export async function post(tx: Tx, booking_id: string | null, description: string, amount: bigint,
  debit: string, credit: string, key = description) {
  if (amount === 0n) return;
  await tx.journal_entry.create({ data: {
    id: JSON.stringify([booking_id, key]), booking_id, description, posted_at: await now(tx),
    ledger_line: { create: [{ account: debit, debit: amount }, { account: credit, credit: amount }] },
  } });
}

export type Line = { label: string; amount: bigint; job_id?: string };
export async function scheduleReminders(tx: Tx, booking_id: string, due: Date) {
  const time = await now(tx);
  await tx.outbox.deleteMany({ where: { booking_id, kind: "REMINDER", sent_at: null } });
  await tx.outbox.createMany({ data: [-3, 0, 1].map(offset => ({
    id: JSON.stringify(["reminder", booking_id, +due, offset]), booking_id, kind: "REMINDER",
    scheduled_at: new Date(+due + day * offset), body: { offset, due: due.toISOString() },
  })).filter(row => row.scheduled_at >= time), skipDuplicates: true });
}

export async function invoice(tx: Tx, booking_id: string, lines: Line[]) {
  const issued_at = await now(tx);
  const total = lines.reduce((sum, line) => sum + line.amount, 0n);
  const bill = await tx.invoice.create({ data: { booking_id, issued_at, due_at: issued_at, total,
    invoice_line: { create: lines } } });
  if (total) await scheduleReminders(tx, booking_id, issued_at);
  for (const [index, line] of lines.entries()) {
    await post(tx, booking_id, line.label, line.amount, "receivable",
      line.label === "Damage" ? "damage_recovery" : "hire", "line-" + index);
  }
  await tx.booking.update({ where: { id: booking_id, state: "COMPLETED" }, data: { state: "BILLED" } });
  return bill;
}

export function toolDays(start: Date, due: Date, received: Date) {
  const grace = 2 * 3600000;
  const hire = Math.max(1, Math.ceil((Math.min(+received, +due) - +start - grace) / day));
  const late = Math.max(0, Math.ceil((+received - +due - grace) / day));
  return { hire, late };
}

export function jobCharge(mode: string, rate: number, hours: Prisma.Decimal, acres: Prisma.Decimal) {
  if (mode !== "HOUR" && mode !== "ACRE") throw new Error("invalid_field_rate");
  const units = mode === "HOUR" ? hours.mul(4).round().div(4) : acres;
  return BigInt(units.mul(rate).toFixed(0));
}
