import type { Prisma } from "@prisma/client";
import { db } from "./db";
import { z } from "zod";
import { requireOwner } from "./domain/access";

export async function now(client: Prisma.TransactionClient = db): Promise<Date> {
  const clock = await client.app_clock.findUniqueOrThrow({ where: { id: 1 } });
  return clock.season_time;
}

export async function advanceClock(to: Date) {
  await requireOwner();
  const target = z.date().parse(to);
  const [row] = await db.$queryRaw<{ season_time: Date }[]>`SELECT advance_clock(${target}::timestamptz) AS season_time`;
  return row.season_time;
}
