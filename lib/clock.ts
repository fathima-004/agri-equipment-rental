import type { Prisma } from "@prisma/client";
import { db } from "./db";

export async function now(client: Prisma.TransactionClient = db): Promise<Date> {
  const clock = await client.app_clock.findUniqueOrThrow({ where: { id: 1 } });
  return clock.season_time;
}
