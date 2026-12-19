import { randomUUID } from "node:crypto";
import { redirect } from "next/navigation";
import { connection } from "next/server";
import { revalidatePath } from "next/cache";
import { z } from "zod";
import { isOwner, requireOwner } from "../../../lib/domain/access";
import { recordPayment } from "../../../lib/domain/activity";
import { addEmi, afterMandi, changeClaim, complain, createClaim, forecast,
  operatorPay, remindersDue, resolveComplaint } from "../../../lib/domain/money";
import { db } from "../../../lib/db";
import { Frame } from "../dispatch/Frame";

const owner = { role: "owner", id: "owner" } as const;
const rupees = (value: bigint) => "₹" + (value / 100n).toLocaleString("en-IN") + "." + String(value % 100n).padStart(2, "0");
const date = (value: Date) => value.toLocaleDateString("en-IN", { timeZone: "Asia/Kolkata" });
const stages: Record<string, string[]> = {
  DRAFT: ["SUBMITTED"], SUBMITTED: ["VERIFIED", "REJECTED"], VERIFIED: ["APPROVED", "REJECTED"],
  APPROVED: ["PAID"], REJECTED: ["RESUBMITTED"], RESUBMITTED: ["VERIFIED", "REJECTED"], PAID: [],
};

async function save(form: FormData) {
  "use server";
  await requireOwner();
  const field = (name: string) => String(form.get(name) ?? "").trim();
  const due = () => new Date(z.iso.date().parse(field("date")) + "T18:00:00+05:30");
  const amount = () => {
    const [whole, fraction = ""] = z.string().regex(/^\d{1,15}(\.\d{1,2})?$/).parse(field("value")).split(".");
    return BigInt(whole) * 100n + BigInt(fraction.padEnd(2, "0"));
  };
  const id = field("id");
  try {
    switch (field("action")) {
      case "payment": {
        await recordPayment({ id: field("key"), farmer_id: id, amount: amount(),
          method: z.enum(["CASH", "UPI"]).parse(field("method")) });
        break;
      }
      case "mandi": await afterMandi(owner, id, field("crop"), due()); break;
      case "emi": await addEmi(owner, field("loan"), due(), amount()); break;
      case "claim": await createClaim(owner, id, amount()); break;
      case "stage": await changeClaim(owner, id, field("stage")); break;
      case "complaint":
        await complain(owner, { booking_id: id, category: z.enum(["BILL","SERVICE","STOPPED","OTHER"]).parse(field("category")),
          asset_id: field("asset") || undefined, detail: field("detail") });
        break;
      case "resolve": await resolveComplaint(owner, id, field("resolution")); break;
      default: throw new Error("unknown_action");
    }
  } catch {
    redirect("/money?error=1");
  }
  revalidatePath("/money");
  redirect("/money");
}

function Amount() {
  return <input type="number" min="0.01" step="0.01" name="value" placeholder="Amount ₹" aria-label="Amount in rupees" required />;
}

export default async function Money({ searchParams }: { searchParams: Promise<{ error?: string }> }) {
  await connection();
  if (!await isOwner()) return <Frame title="Money" />;
  const [cash, bills, claims, farmers, receipts, pay, tickets, reminders, machines] = await Promise.all([
    forecast(owner),
    db.invoice.findMany({ where: { booking: { state: "BILLED" } }, include: {
      booking: { include: { farmer: true } }, invoice_line: true }, orderBy: { due_at: "asc" } }),
    db.subsidy.findMany({ include: { subsidy_event: { orderBy: { id: "asc" } } } }),
    db.farmer.findMany({ orderBy: { name: "asc" } }),
    db.payment.findMany({ orderBy: { receipt: "desc" }, take: 10, include: { allocation: true } }),
    operatorPay(owner), db.complaint.findMany({ where: { status: "OPEN" } }), remindersDue(),
    db.resource.findMany({ where: { model: "Harvester" } }),
  ]);
  return <Frame title="Money">
    {(await searchParams).error && <output>Check the amount, date and record details before trying again.</output>}
    <h2>Collections</h2>
    <form action={save}>
      <input type="hidden" name="key" value={randomUUID()} />
      <select name="id" aria-label="Farmer">{farmers.map(f => <option value={f.id} key={f.id}>{f.name} · {f.village_id}</option>)}</select>
      <Amount /><select name="method" aria-label="Method"><option value="CASH">Cash</option><option value="UPI">UPI · simulated confirmation</option></select>
      <button name="action" value="payment">Record payment</button>
    </form>
    <details><summary>Latest receipts</summary>{receipts.map(r => <p key={r.id}>#{r.receipt} · {r.farmer_id} · {rupees(r.amount)} · {r.method === "UPI" ? "Simulated UPI" : "Cash"} · {r.allocation.map(a => a.booking_id).join(", ")}</p>)}</details>
    <h2>Next 30 days</h2>
    <output>Expected collections {rupees(cash.incoming)}　 Loan instalments {rupees(cash.out)}</output>
    {cash.loans.map(loan => <p key={loan.id}>{loan.loan} · {date(loan.due_at)} · {rupees(loan.amount)}</p>)}
    <form action={save}><input name="loan" placeholder="Loan" required /><input name="date" type="date" aria-label="EMI due date" required /><Amount /><button name="action" value="emi">Add EMI</button></form>
    <h2>Outstanding invoices · {reminders.length} reminders due</h2>
    {reminders.length > 0 && <details><summary>Hindi reminder drafts</summary>
      {reminders.map(item => {
        const bill = bills.find(b => b.booking_id === item.booking_id);
        return bill && <p key={item.id}>{bill.booking.farmer.name} · बिल {bill.booking_id} की बकाया राशि {rupees(bill.total - bill.paid)} है। भुगतान की तारीख {date(bill.due_at)} है।</p>;
      })}
    </details>}
    <section><table><thead><tr><th>Farmer</th><th>Invoice</th><th>Balance</th><th>Due</th><th>Collection plan</th></tr></thead>
      <tbody>{bills.map(b => <tr key={b.booking_id}>
        <td>{b.booking.farmer.name}</td>
        <td><details><summary>{b.booking_id}</summary>{b.invoice_line.map(l => <div key={l.id}>{l.label} · {rupees(l.amount)}</div>)}</details></td>
        <td>{rupees(b.total - b.paid)}</td><td>{date(b.due_at)} {b.crop} {b.disputed && "Disputed"}</td>
        <td><details><summary>Pay after mandi</summary><form action={save}>
          <input name="id" type="hidden" value={b.booking_id} /><input name="crop" placeholder="Crop" required />
          <input type="date" name="date" aria-label="Agreed date" required /><button name="action" value="mandi">Save</button>
        </form></details></td>
      </tr>)}</tbody></table></section>
    {!bills.length && <p>No outstanding invoices.</p>}
    <h2>Harvester subsidy · 40%</h2>
    <form action={save}><select name="id" aria-label="Harvester">{machines.map(m => <option key={m.id}>{m.id}</option>)}</select>
      <label>Purchase cost <Amount /></label><button name="action" value="claim">Create claim</button></form>
    {claims.map(c => <form action={save} key={c.id}><input name="id" type="hidden" value={c.id} />
      {c.machine_id} · {rupees(c.amount)} · {c.subsidy_event.map(e => e.state).join(" → ")}
      <input type="hidden" name="action" value="stage" />
      {stages[c.state].map(s => <button name="stage" key={s} value={s}>{s}</button>)}</form>)}
    <h2>Operator earnings</h2>
    {pay.map(p => <div key={p.operator_id}>{p.operator_id} · {rupees(p.pay)}</div>)}
    <h2>Complaints</h2>
    <form action={save}><input name="id" placeholder="Booking ID" required />
      <select name="category" aria-label="Category"><option value="BILL">Bill</option><option value="STOPPED">Equipment stopped</option><option value="SERVICE">Service</option><option value="OTHER">Other</option></select>
      <input name="asset" placeholder="Asset ID if stopped" /><input name="detail" placeholder="Complaint" required />
      <button name="action" value="complaint">Open ticket</button>
    </form>
    {tickets.map(t => <form action={save} key={t.id}><input type="hidden" name="id" value={t.id} />
      {t.booking_id} · {t.detail}<input name="resolution" placeholder="Resolution" required /><button name="action" value="resolve">Resolve</button></form>)}
  </Frame>;
}
