import { db } from "@/lib/db";
import { StaffPage } from "@/components/page/staff-page";
import { FleetTable, type FleetRow } from "@/components/shell/fleet-table";

export default function FleetPage() {
  return <StaffPage titleKey="nav.fleet" roles={["owner", "store_manager", "mechanic"]} render={async ({ locale }) => {
    const resources = await db.resource.findMany({ orderBy: { id: "asc" } });
    const rows: FleetRow[] = resources.map((r) => {
      const hrs = Number(r.engine_hours);
      const next = r.next_service_at != null ? Number(r.next_service_at) : null;
      return { id: r.id, model: r.model, kind: r.kind, engineHours: `${hrs.toFixed(1)} h`,
        nextServiceAt: next != null ? `${next.toFixed(0)} h` : "—",
        status: r.quarantined ? "quarantined" : next != null && hrs >= next ? "overdue" : "available" };
    });
    return <FleetTable rows={rows} locale={locale} />;
  }} />;
}
