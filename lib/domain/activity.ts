import { z } from "zod";
import { now } from "../clock";
import { db } from "../db";
import { post } from "./billing";

const fuel = z.object({
  id: z.string().min(1), job_id: z.string().min(1), litres: z.number().min(1).max(400),
  price: z.int().min(1000).max(30000), meter: z.number().nonnegative(), receipt: z.string().min(1),
});

export async function recordFuel(input: z.input<typeof fuel>) {
  const data = fuel.parse(input);
  await db.diesel_fill.createMany({ data: [{ ...data, recorded_at: await now() }], skipDuplicates: true });
}

const payment = z.object({
  id: z.string().min(1), farmer_id: z.string().min(1), method: z.enum(["CASH", "UPI"]),
  amount: z.bigint().positive(), booking_id: z.string().optional(),
});

export function recordPayment(input: z.input<typeof payment>) {
  const data = payment.parse(input);
  return db.$transaction(async tx => {
    const { id, farmer_id, amount, method } = data;
    await tx.$queryRaw`SELECT id FROM farmer WHERE id=${farmer_id} FOR UPDATE`;
    const prior = await tx.payment.findUnique({ where: { id }, include: { allocation: true } });
    if (prior) {
      if (prior.amount !== amount || prior.farmer_id !== farmer_id || prior.method !== method ||
          (data.booking_id && !prior.allocation.some(row => row.booking_id === data.booking_id))) {
        throw new Error("payment_key_reused");
      }
      return prior;
    }
    await tx.payment.create({ data: { id, farmer_id, amount, method, received_at: await now(tx) } });
    const invoices = await tx.invoice.findMany({
      where: { booking_id: data.booking_id, booking: { farmer_id }, disputed: false },
      orderBy: [{ due_at: "asc" }, { booking_id: "asc" }],
    });
    let left = amount;
    for (const bill of invoices) {
      const due = bill.total - bill.paid;
      if (!due) continue;
      const applied = left < due ? left : due;
      const { booking_id } = bill;
      await tx.allocation.create({ data: { payment_id: id, booking_id, amount: applied } });
      await tx.invoice.update({ where: { booking_id }, data: { paid: { increment: applied } } });
      await post(tx, booking_id, method, applied, method === "CASH" ? "cash" : "upi_clearing", "receivable", "payment-" + id);
      if (due === applied) {
        await tx.booking.update({ where: { id: booking_id }, data: { state: "PAID" } });
        await tx.outbox.deleteMany({ where: { booking_id, kind: "REMINDER", sent_at: null } });
      }
      left -= applied;
      if (!left) break;
    }
    if (left) throw new Error("overpayment");
    return tx.payment.findUniqueOrThrow({ where: { id }, include: { allocation: true } });
  });
}
