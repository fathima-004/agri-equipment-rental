import { z } from "zod";
import { db } from "../db";
import { now } from "../clock";
import { offerNext } from "./rental";
import type { Tx } from "./billing";

async function lockResource(tx: Tx, id: string) {
  await tx.$queryRaw`SELECT id FROM resource WHERE id=${id} FOR UPDATE`;
  return tx.resource.findUniqueOrThrow({ where: { id } });
}

async function releaseIfClear(tx: Tx, id: string) {
  const repairs = await tx.repair_order.count({ where: { job: { machine_id: id }, closed_at: null } });
  const complaints = await tx.complaint.count({ where: { asset_id: id, category: "STOPPED", status: "OPEN" } });
  if (repairs || complaints) return false;
  await tx.resource.update({ where: { id }, data: { quarantined: false } });
  return true;
}

export function closeRepair(job_id: string) {
  return db.$transaction(async tx => {
    const job = await tx.job.findUniqueOrThrow({ where: { id: job_id } });
    await lockResource(tx, job.machine_id);
    const order = await tx.repair_order.update({
      where: { job_id, closed_at: null }, data: { closed_at: await now(tx) },
    });
    await releaseIfClear(tx, job.machine_id);
    return order;
  });
}

export function completeService(id: string, intervalHours: number) {
  const interval = z.int().positive().max(99999).parse(intervalHours);
  return db.$transaction(async tx => {
    const machine = await lockResource(tx, id);
    if (machine.kind !== "MACHINE") throw new Error("machine_required");
    const next_service_at = machine.engine_hours.add(interval);
    await releaseIfClear(tx, id);
    return tx.resource.update({ where: { id }, data: { next_service_at } });
  });
}

export function returnToolToService(id: string) {
  return db.$transaction(async tx => {
    const tool = await lockResource(tx, id);
    if (tool.kind !== "TOOL" || !tool.quarantined) throw new Error("quarantined_tool_required");
    if (await tx.rental.count({ where: { asset_id: id, decision: null } })) throw new Error("inspection_pending");
    if (!await releaseIfClear(tx, id)) throw new Error("repair_pending");
    return offerNext(tx, id);
  });
}
