import { db } from "@/lib/db";
import { StaffPage } from "@/components/page/staff-page";
import { SimpleTable, rupees, ist } from "@/components/page/simple-table";

const STATES = ["REQUESTED", "CONFIRMED", "ACTIVE", "BILLED", "PAID", "CANCELLED"];

export default function BookingsPage({ searchParams }: { searchParams: Promise<{ state?: string }> }) {
  return <StaffPage titleKey="nav.bookings" roles={["owner", "store_manager"]} render={async () => {
    const { state } = await searchParams;
    const filter = state && STATES.includes(state) ? state : undefined;
    const rows = await db.booking.findMany({
      where: filter ? { state: filter } : undefined,
      orderBy: { token: "desc" }, take: 200, include: { farmer: true, invoice: true },
    });
    return <div className="space-y-4">
      <nav className="flex flex-wrap gap-2 text-sm">
        {[undefined, ...STATES].map((s) => (
          <a key={s ?? "all"} href={s ? `/bookings?state=${s}` : "/bookings"}
            className={`rounded-full border px-3 py-1 ${s === filter ? "border-[var(--dharti-primary)] bg-[var(--dharti-primary-soft)] text-[var(--dharti-primary)]" : "border-[var(--dharti-divider)]"}`}>
            {s ?? "All"}
          </a>
        ))}
      </nav>
      <SimpleTable head={["Token", "Farmer", "Village", "Equipment", "Start", "Bill", "Paid", "State"]} empty="No bookings in this state"
        rows={rows.map((b) => [`#${b.token}`, b.farmer.name, b.village_id, b.equipment, ist(b.estimated_start),
          rupees(b.invoice?.total), rupees(b.invoice?.paid), b.state])} />
      <p className="text-xs text-[var(--dharti-text-muted)]">Showing up to 200, newest first.</p>
    </div>;
  }} />;
}
