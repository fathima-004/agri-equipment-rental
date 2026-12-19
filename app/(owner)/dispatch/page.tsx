import { redirect } from "next/navigation";
import { connection } from "next/server";
import { revalidatePath } from "next/cache";
import { db } from "../../../lib/db";
import { now } from "../../../lib/clock";
import { isOwner, requireOwner } from "../../../lib/domain/access";
import { dieselFlags, moveBooking, rainDay } from "../../../lib/domain/dispatch";
import { Frame } from "./Frame";
import { Live } from "./Live";

const local = (time: Date) => new Date(+time + 19800000).toISOString().slice(0, 16);

async function update(form: FormData) {
  "use server";
  await requireOwner();
  const date = String(form.get("date"));
  try {
    if (form.has("village")) {
      await rainDay(String(form.get("village")), date);
    } else {
      await moveBooking(String(form.get("booking")), new Date(String(form.get("start")) + ":00+05:30"),
        form.getAll("resource").map(String), form.has("resume"));
    }
  } catch {
    redirect("/dispatch?error=slot&date=" + encodeURIComponent(date));
  }
  revalidatePath("/dispatch");
  redirect("/dispatch?date=" + encodeURIComponent(date));
}

export default async function Dispatch({ searchParams }: {
  searchParams: Promise<{ date?: string; error?: string }>;
}) {
  await connection();
  if (!await isOwner()) return <Frame title="Dispatch" />;
  const query = await searchParams;
  const date = query.date && /^\d{4}-\d\d-\d\d$/.test(query.date) &&
    Number.isFinite(Date.parse(query.date)) ? query.date : local(await now()).slice(0, 10);
  const start = new Date(date + "T00:00:00+05:30");
  const [rows, fleet, villages, flags, repairs] = await Promise.all([
    db.booking.findMany({ where: { OR: [
      { estimated_start: { lt: new Date(+start + 86400000) }, estimated_end: { gt: start } },
      { state: "ACTIVE", resource_reservation: { every: { state: "RELEASED" } } },
    ] }, include: { resource_reservation: { include: { resource: true } } }, orderBy: { estimated_start: "asc" } }),
    db.resource.findMany({ orderBy: { id: "asc" } }), db.village.findMany(), dieselFlags(),
    db.repair_order.findMany({ where: { closed_at: null }, include: { job: true } }),
  ]);
  return <Frame title="Dispatch">
    <Live />
    {query.error && <output>Could not move the booking. Check availability and travel time.</output>}
    <header>
      <form><label>Schedule in IST <input name="date" type="date" defaultValue={date} required /></label><button>View</button></form>
      <form action={update}><input type="hidden" name="date" value={date} />
        <select name="village" aria-label="Rain affected village">{villages.map(v => <option key={v.id}>{v.id}</option>)}</select>
        <button>Move rain day forward</button>
      </form>
    </header>
    <section><table><thead><tr><th>Time</th><th>Token</th><th>Village</th><th>Resources · inbound travel</th><th>Status</th><th>Schedule</th></tr></thead>
      <tbody>{rows.map(row => {
        const slots = row.resource_reservation;
        const resume = row.state === "ACTIVE" && slots.every(s => s.state === "RELEASED");
        return <tr key={row.id}>
          <td>{local(row.estimated_start!).slice(11)} – {local(row.estimated_end!).slice(11)}</td>
          <td>#{row.token}</td><td>{row.village_id}</td>
          <td>{slots.map(s => <div key={s.resource_id}>{s.resource_id} · {s.travel_before} min</div>)}</td>
          <td>{resume ? "Needs replacement" : row.state}</td>
          <td>{(row.state === "CONFIRMED" || resume) && <details><summary>{resume ? "Reassign" : "Move"}</summary>
            <form action={update}>
              <input type="hidden" name="date" value={date} /><input type="hidden" name="booking" value={row.id} />
              {resume && <input type="hidden" name="resume" value="1" />}
              <input type="datetime-local" name="start" aria-label="Start in IST" defaultValue={local(row.estimated_start!)} required />
              {slots.map(slot => <select key={slot.resource_id} name="resource" defaultValue={slot.resource_id} aria-label={slot.resource.model}>
                {fleet.filter(r => r.model === slot.resource.model).map(r => <option disabled={r.quarantined} key={r.id}>{r.id}</option>)}
              </select>)}<button>Save</button>
            </form></details>}</td>
        </tr>;
      })}</tbody></table></section>
    {!rows.length && <p>No bookings for this date.</p>}
    <h2>Service and repairs</h2>
    {fleet.filter(r => r.next_service_at).map(r => <span key={r.id}>{r.id} · {r.next_service_at!.sub(r.engine_hours).toString()} h left　</span>)}
    {repairs.map(r => <p key={r.job_id}>{r.job.machine_id} · {r.remaining_acres.toString()} acres left · {r.location}</p>)}
    <h2>Diesel review</h2>
    {flags.length ? flags.map(f => <p key={f.machine_id}>{f.machine_id} · {f.ratio.toFixed(1)}× median across {f.samples} fills</p>) : <p>No flagged machines.</p>}
  </Frame>;
}
