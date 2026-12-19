import { db } from "@/lib/db";
import { StaffPage } from "@/components/page/staff-page";
import { SimpleTable } from "@/components/page/simple-table";

export default function FarmersPage() {
  return <StaffPage titleKey="nav.farmers" roles={["owner", "store_manager"]} render={async () => {
    const farmers = await db.farmer.findMany({ orderBy: [{ village_id: "asc" }, { name: "asc" }] });
    return <SimpleTable head={["Name", "Phone", "Village", "ID", "Verified"]} empty="No farmers yet"
      rows={farmers.map((f) => [f.name + (f.family_member ? " (family)" : ""), f.phone, f.village_id,
        f.id_type ? `${f.id_type} ••${f.id_last_four ?? ""}` : "—", f.id_verified_at ? "Yes" : "No"])} />;
  }} />;
}
