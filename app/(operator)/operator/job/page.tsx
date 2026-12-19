import { PlannedPage } from "@/components/page/staff-page";

export default function Page() {
  return <PlannedPage titleKey="nav.jobSheet" roles={["operator"]} task="F6" what="Job sheet: meter photos, pause, acres done and the farmer's OTP. Works offline and syncs later." />;
}
