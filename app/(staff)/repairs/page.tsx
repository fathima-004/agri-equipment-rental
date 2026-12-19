import { db } from "@/lib/db";
import { StaffPage } from "@/components/page/staff-page";
import { SimpleTable, ist } from "@/components/page/simple-table";

export default function RepairsPage() {
  return <StaffPage titleKey="nav.repairs" roles={["owner", "mechanic"]} render={async () => {
    const rows = await db.repair_order.findMany({ orderBy: { opened_at: "desc" }, include: { spare_part: true } });
    return <SimpleTable head={["Job", "Location", "Part", "Purchase", "Acres left", "Opened", "Closed"]} empty="No breakdowns reported"
      rows={rows.map((r) => [r.job_id, r.location, r.part_id ?? "—", r.purchase_required ? "Yes" : "No",
        String(r.remaining_acres), ist(r.opened_at), r.closed_at ? ist(r.closed_at) : "Open"])} />;
  }} />;
}
