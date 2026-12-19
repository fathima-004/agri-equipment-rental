import { PlannedPage } from "@/components/page/staff-page";

export default function Page() {
  return <PlannedPage titleKey="nav.settings" roles={["owner"]} task="later" what="Rate cards, deposits and staff accounts." />;
}
