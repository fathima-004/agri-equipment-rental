import { db } from "../../../../lib/db";
import { isOwner } from "../../../../lib/domain/access";

export async function GET(request: Request) {
  if (!await isOwner()) return new Response(null, { status: 403 });
  let timer: ReturnType<typeof setTimeout>;
  const stream = new ReadableStream({
    start(controller) {
      const encoder = new TextEncoder();
      let last = "";
      const poll = async () => {
        if (request.signal.aborted) return;
        try {
          const [row] = await db.$queryRaw<{ version: string }[]>`
            SELECT md5(coalesce(string_agg(xmin::text, ',' ORDER BY id), '')) AS version FROM booking`;
          if (request.signal.aborted) return;
          if (last && last !== row.version) controller.enqueue(encoder.encode("data: changed\n\n"));
          else controller.enqueue(encoder.encode(": heartbeat\n\n"));
          last = row.version;
          timer = setTimeout(poll, 5000);
        } catch (error) {
          controller.error(error);
        }
      };
      request.signal.addEventListener("abort", () => clearTimeout(timer), { once: true });
      void poll();
    },
    cancel() { clearTimeout(timer); },
  });
  return new Response(stream, { headers: { "Content-Type": "text/event-stream", "Cache-Control": "no-store" } });
}
