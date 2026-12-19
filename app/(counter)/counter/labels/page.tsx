import { Suspense } from "react";
import { redirect } from "next/navigation";
import { connection } from "next/server";
import QRCode from "qrcode";
import { signOutAction } from "@/app/(auth)/login/actions";
import { PrintLabelsButton } from "@/app/(counter)/counter/labels/print-button";
import {
  buildAssetQr,
  buildComponentQr,
  getCaptureTemplate,
} from "@/components/counter/templates";
import { AppShell } from "@/components/shell/app-shell";
import { Card, CardContent, CardHeader, CardTitle } from "@/components/ui/card";
import { LoadingState } from "@/components/ui/state-views";
import { getSession, roleHomePath } from "@/lib/auth/session";
import { now } from "@/lib/clock";
import { db } from "@/lib/db";
import { formatIST, t } from "@/lib/i18n";
import { getLocale } from "@/lib/i18n/server";

interface QrLabelItem {
  title: string;
  subtitle: string;
  payload: string;
  dataUrl: string;
}

async function LabelsContent() {
  await connection();
  const session = await getSession();
  if (!session) redirect("/login");
  if (session.role !== "store_manager" && session.role !== "owner") {
    redirect(roleHomePath(session.role));
  }

  const locale = await getLocale();
  const [seasonDate, tools] = await Promise.all([
    now().catch(() => null),
    db.resource.findMany({
      where: { kind: "TOOL" },
      orderBy: { id: "asc" },
    }),
  ]);

  const labels: QrLabelItem[] = [];
  for (const tool of tools) {
    const assetPayload = buildAssetQr(tool.id);
    labels.push({
      title: tool.model,
      subtitle: tool.id,
      payload: assetPayload,
      dataUrl: await QRCode.toDataURL(assetPayload, { width: 180, margin: 1 }),
    });

    const template = getCaptureTemplate(tool.model, 1);
    for (const comp of template.components) {
      const compPayload = buildComponentQr(tool.id, comp);
      labels.push({
        title: `${tool.model} — ${comp}`,
        subtitle: `${tool.id} (${comp})`,
        payload: compPayload,
        dataUrl: await QRCode.toDataURL(compPayload, { width: 180, margin: 1 }),
      });
    }
  }

  return (
    <AppShell
      session={session}
      locale={locale}
      seasonTime={seasonDate ? formatIST(seasonDate, locale) : undefined}
      title={t(locale, "counter.labelsTitle")}
      breadcrumbs={[
        { label: t(locale, "counter.breadcrumb"), href: "/counter" },
        { label: t(locale, "counter.qrLabelsAction") },
      ]}
      primaryAction={<PrintLabelsButton label={t(locale, "counter.printLabels")} />}
      signOutAction={signOutAction}
    >
      <p className="mb-4 text-sm text-dharti-text-muted">
        {t(locale, "counter.labelsSubtitle")}
      </p>
      <div className="grid grid-cols-1 gap-4 sm:grid-cols-2 lg:grid-cols-3">
        {labels.map((item) => (
          <Card key={item.payload} className="break-inside-avoid">
            <CardHeader className="pb-2">
              <CardTitle className="text-sm">{item.title}</CardTitle>
            </CardHeader>
            <CardContent className="flex flex-col items-center gap-2">
              {/* eslint-disable-next-line @next/next/no-img-element */}
              <img
                src={item.dataUrl}
                alt={item.payload}
                width={180}
                height={180}
                className="rounded border border-dharti-divider bg-white p-1"
              />
              <code className="text-xs font-mono text-dharti-primary break-all text-center">
                {item.payload}
              </code>
            </CardContent>
          </Card>
        ))}
      </div>
    </AppShell>
  );
}

export default function LabelsPage() {
  return (
    <Suspense
      fallback={
        <div className="min-h-screen bg-dharti-surface-muted p-6">
          <LoadingState locale="en" label="Generating QR labels..." />
        </div>
      }
    >
      <LabelsContent />
    </Suspense>
  );
}
