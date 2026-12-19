import { PlannedPage } from "@/components/page/staff-page";

export default function Page() {
  return <PlannedPage titleKey="nav.today" roles={["operator"]} task="F6" what="Today's jobs for this operator, in order, with travel." />;
}
