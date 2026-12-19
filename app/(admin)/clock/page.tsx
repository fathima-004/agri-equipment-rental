import { connection } from "next/server";
import { redirect } from "next/navigation";
import { revalidatePath } from "next/cache";
import { advanceClock, now } from "../../../lib/clock";
import { db } from "../../../lib/db";
import { isOwner } from "../../../lib/domain/access";
import { Frame } from "../../(owner)/dispatch/Frame";

const format = new Intl.DateTimeFormat("en-IN", { timeZone: "Asia/Kolkata", dateStyle: "medium", timeStyle: "short" });

async function jump(form: FormData) {
  "use server";
  try {
    const target = form.has("local") ? String(form.get("local")) + ":00+05:30" : String(form.get("target"));
    await advanceClock(new Date(target));
  } catch {
    redirect("/clock?error=1");
  }
  revalidatePath("/dispatch");
  revalidatePath("/money");
  revalidatePath("/clock");
  redirect("/clock");
}

export default async function Clock({ searchParams }: { searchParams: Promise<{ error?: string }> }) {
  await connection();
  if (!await isOwner()) return <Frame title="Season clock" />;
  const current = await now();
  const year = new Date(+current + 19800000).getUTCFullYear();
  const jumps = ["06", "08", "03"].map(month => {
    const date = new Date(year + "-" + month + "-01T08:00:00+05:30");
    if (date <= current) date.setUTCFullYear(year + 1);
    return date;
  }).sort((a,b) => +a - +b);
  const history = await db.clock_history.findMany({ orderBy: { id: "desc" }, take: 10 });
  return <Frame title="Season clock">
    <output>{format.format(current)} IST</output>
    {(await searchParams).error && <p role="alert">Choose a time after the current season time.</p>}
    <h2>Advance to</h2>
    <p>Moving forward can expire waitlist offers and trigger reminders. This action cannot be undone.</p>
    <form action={jump}>
      {jumps.map(date => <button key={+date} name="target" value={date.toISOString()}>{format.format(date)}</button>)}
    </form>
    <form action={jump}>
      <label>Custom time (IST) <input type="datetime-local" name="local" required /></label>
      <button>Advance clock</button>
    </form>
    <h2>Recent changes</h2>
    {history.length === 0 && <p>No changes yet.</p>}
    {history.map(row => <p key={row.id}>{format.format(row.from_time)} → {format.format(row.to_time)}</p>)}
  </Frame>;
}
