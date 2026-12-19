import { PlannedPage } from "@/components/page/staff-page";

export default function Page() {
  return <PlannedPage titleKey="nav.home" roles={["farmer"]} task="F8" what="Your next booking, your token in the queue and what you owe." />;
}
