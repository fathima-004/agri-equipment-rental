// Start with node --env-file=.env --import tsx app/api/exotel/listen.ts
import { exotelServer } from "./bridge";
import { db } from "../../../lib/db";

async function listen() {
  if (!process.env.INTAKE_TOKEN) throw new Error("Missing intake configuration");
  await db.app_clock.findUniqueOrThrow({ where: { id: 1 } });
  exotelServer(process.env.EXOTEL_PATH_KEY ?? "", process.env.EXOTEL_VOICE_KEY).listen(35882, "127.0.0.1");
}

listen().catch(() => {
  console.error("Check the database, base seed and Exotel environment settings.");
  process.exitCode = 1;
});
