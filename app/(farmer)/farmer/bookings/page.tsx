import { PlannedPage } from "@/components/page/staff-page";

export default function Page() {
  return <PlannedPage titleKey="nav.bookings" roles={["farmer"]} task="F8" what="Book a machine and follow your booking." />;
}
