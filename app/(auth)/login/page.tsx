import { Suspense } from "react";
import { redirect } from "next/navigation";
import { connection } from "next/server";
import { getSession, roleHomePath } from "@/lib/auth/session";
import { getLocale } from "@/lib/i18n/server";
import { LoadingState } from "@/components/ui/state-views";
import { LoginForm } from "./login-form";

async function LoginContent() {
  await connection();
  const session = await getSession();
  if (session) {
    redirect(roleHomePath(session.role));
  }

  const locale = await getLocale();
  const demoMode = process.env.DEMO_MODE === "true";

  return <LoginForm locale={locale} demoMode={demoMode} />;
}

export default function LoginPage() {
  return (
    <Suspense
      fallback={
        <div className="mx-auto max-w-md px-4 py-12">
          <LoadingState locale="en" rows={3} />
        </div>
      }
    >
      <LoginContent />
    </Suspense>
  );
}
