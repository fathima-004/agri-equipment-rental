import { db } from "@/lib/db";
import { StaffPage } from "@/components/page/staff-page";
import { SimpleTable, rupees, ist } from "@/components/page/simple-table";

export default function OverduePage() {
  return <StaffPage titleKey="nav.overdue" roles={["owner", "store_manager"]} render={async ({ seasonNow }) => {
    const out = await db.rental.findMany({ where: { received_at: null }, orderBy: { due_at: "asc" },
      include: { resource: true, booking: { include: { farmer: true } }, recovery_case: true } });
    return <SimpleTable head={["Token", "Farmer", "Phone", "Tool", "Due back", "Deposit", "Status"]} empty="Every tool is back. Nothing overdue."
      rows={out.map((r) => [`#${r.booking.token}`, r.booking.farmer.name, r.booking.farmer.phone, r.resource.model,
        ist(r.due_at), rupees(r.deposit),
        r.recovery_case && !r.recovery_case.closed_at ? "Recovery" : r.due_at < seasonNow ? "Overdue" : "Out"])} />;
  }} />;
}
