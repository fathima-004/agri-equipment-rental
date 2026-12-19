import { db } from "@/lib/db";
import { StaffPage } from "@/components/page/staff-page";
import { SimpleTable, Stat, rupees, ist } from "@/components/page/simple-table";

export default function DashboardPage() {
  return <StaffPage titleKey="nav.dashboard" roles={["owner"]} render={async ({ seasonNow }) => {
    const [states, inv, pay, fleet, openRentals, outbox, recent] = await Promise.all([
      db.booking.groupBy({ by: ["state"], _count: true }),
      db.invoice.aggregate({ _sum: { total: true, paid: true }, _count: true }),
      db.payment.aggregate({ _sum: { amount: true }, _count: true }),
      db.resource.findMany(),
      db.rental.count({ where: { received_at: null } }),
      db.outbox.count({ where: { sent_at: null } }),
      db.booking.findMany({ orderBy: { requested_at: "desc" }, take: 8, include: { farmer: true } }),
    ]);
    const count = (s: string) => states.find((x) => x.state === s)?._count ?? 0;
    const total = states.reduce((a, x) => a + x._count, 0);
    const billed = inv._sum.total ?? 0n, paid = inv._sum.paid ?? 0n;
    const down = fleet.filter((r) => r.quarantined).length;
    const due = fleet.filter((r) => r.next_service_at != null && Number(r.engine_hours) >= Number(r.next_service_at)).length;
    return <div className="space-y-6">
      <div className="grid grid-cols-2 gap-3 lg:grid-cols-4">
        <Stat label="Bookings this season" value={total} hint={`${count("REQUESTED")} waiting · ${count("PAID")} paid`} href="/bookings" />
        <Stat label="Billed" value={rupees(billed)} hint={`${inv._count} invoices`} href="/money" />
        <Stat label="Owed by farmers" value={rupees(billed - paid)} hint={`collected ${rupees(paid)}`} href="/money" />
        <Stat label="Fleet" value={`${fleet.length - down}/${fleet.length} ready`} hint={`${down} in repair · ${due} service due`} href="/fleet" />
        <Stat label="Tools out" value={openRentals} hint="rentals not yet returned" href="/overdue" />
        <Stat label="Messages queued" value={outbox} hint="reminders not yet sent" href="/inbox" />
        <Stat label="Payments received" value={pay._count} hint={rupees(pay._sum.amount ?? 0n)} />
        <Stat label="Season clock" value={ist(seasonNow).slice(0, 10)} hint="owner can jump the season" href="/clock" />
      </div>
      <section>
        <h2 className="mb-2 text-sm font-semibold uppercase tracking-wide text-[var(--dharti-text-muted)]">Latest bookings</h2>
        <SimpleTable head={["Token", "Farmer", "Village", "Equipment", "Requested", "State"]} empty="No bookings yet"
          rows={recent.map((b) => [`#${b.token}`, b.farmer.name, b.village_id, b.equipment, ist(b.requested_at), b.state])} />
      </section>
    </div>;
  }} />;
}
