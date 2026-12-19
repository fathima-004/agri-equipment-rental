import { db } from "@/lib/db";
import { StaffPage } from "@/components/page/staff-page";
import { SimpleTable } from "@/components/page/simple-table";

export default function PartsPage() {
  return <StaffPage titleKey="nav.parts" roles={["owner", "mechanic"]} render={async () => {
    const parts = await db.spare_part.findMany({ orderBy: { id: "asc" } });
    return <SimpleTable head={["Part", "In stock", "Reorder at", "Status"]} empty="No spare parts recorded"
      rows={parts.map((p) => [p.id, p.stock, p.reorder_at, p.stock < p.reorder_at ? "Reorder" : "OK"])} />;
  }} />;
}
