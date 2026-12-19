import { PlannedPage } from "@/components/page/staff-page";

export default function Page() {
  return <PlannedPage titleKey="nav.bills" roles={["farmer"]} task="F8" what="Every bill with a proof QR, and pay-after-mandi options." />;
}
