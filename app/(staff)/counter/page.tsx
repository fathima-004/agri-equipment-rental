import { PlannedPage } from "@/components/page/staff-page";

export default function Page() {
  return <PlannedPage titleKey="nav.counter" roles={["owner", "store_manager"]} task="F4" what="Scan the tool QR, then record a guided video at checkout and return. The app compares them and boxes new damage." />;
}
