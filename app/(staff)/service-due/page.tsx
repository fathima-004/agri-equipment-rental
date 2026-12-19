import { db } from "@/lib/db";
import { StaffPage } from "@/components/page/staff-page";
import { SimpleTable } from "@/components/page/simple-table";

export default function ServiceDuePage() {
  return <StaffPage titleKey="nav.serviceDue" roles={["owner", "mechanic"]} render={async () => {
    const machines = (await db.resource.findMany({ where: { next_service_at: { not: null } } }))
      .map((r) => ({ ...r, left: Number(r.next_service_at) - Number(r.engine_hours) }))
      .sort((a, b) => a.left - b.left);
    return <SimpleTable head={["Machine", "Model", "Engine hours", "Service at", "Hours left"]} empty="No machines with a service interval"
      rows={machines.map((m) => [m.id, m.model, Number(m.engine_hours).toFixed(1), Number(m.next_service_at).toFixed(0),
        m.left <= 0 ? <strong key="d" className="text-[var(--dharti-status-overdue-fg)]">Due now (dispatch blocked)</strong> : m.left.toFixed(1)])} />;
  }} />;
}
