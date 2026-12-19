import { db } from "@/lib/db";
import { StaffPage } from "@/components/page/staff-page";
import { SimpleTable, ist } from "@/components/page/simple-table";

export default function InboxPage() {
  return <StaffPage titleKey="nav.inbox" roles={["owner", "store_manager"]} render={async () => {
    const msgs = await db.outbox.findMany({ orderBy: { scheduled_at: "desc" }, take: 100, include: { booking: true } });
    return <SimpleTable head={["When", "Kind", "Booking", "Message", "Sent"]} empty="No messages"
      rows={msgs.map((m) => [ist(m.scheduled_at), m.kind, m.booking ? `#${m.booking.token}` : "—",
        <code key="b" className="text-xs break-all">{JSON.stringify(m.body).slice(0, 120)}</code>, m.sent_at ? ist(m.sent_at) : "Queued"])} />;
  }} />;
}
