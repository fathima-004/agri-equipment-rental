import { Prisma } from "@prisma/client";
import { randomInt } from "node:crypto";
import { compare, hash } from "bcryptjs";
import { z } from "zod";
import { db } from "../db";
import { now } from "../clock";
import { invoice, jobCharge, lockBooking, terms } from "./billing";
import { breakdown } from "./dispatch";

export const meter = z.number().nonnegative().multipleOf(0.01);
export const finishInput = z.object({
  end: meter, acres: z.number().positive().max(200).multipleOf(0.01),
  pauseMinutes: z.int().nonnegative().default(0), reason: z.string().trim().min(1).optional(),
  photo: z.string().min(1), otp: z.string().regex(/^\d{6}$/), partial: z.boolean().default(false),
  approvedBy: z.string().trim().min(1).optional(),
  location: z.string().trim().min(1).optional(),
}).refine(data => (!data.pauseMinutes || (data.reason && data.approvedBy)) && (!data.partial || data.location));

export async function issueJobOtp(jobId: string) {
  if (process.env.DEMO_MODE !== "true") throw new Error("demo_disabled");
  const code = String(randomInt(100000, 1000000));
  const otp_hash = await hash(code, 10);
  return db.$transaction(async tx => {
    const job = await tx.job.findUniqueOrThrow({ where: { id: jobId } });
    await lockBooking(tx, job.booking_id);
    await tx.job.findUniqueOrThrow({ where: { id: jobId, finished_at: null } });
    const data = { otp_hash, expires_at: new Date(Date.now() + 300000), attempts: 0 };
    await tx.job_challenge.upsert({ where: { job_id: jobId }, create: { ...data, job_id: jobId }, update: data });
    return { label: "demo OTP", code };
  });
}

export async function startJob(booking_id: string, machine_id: string, operator_id: string,
  opening: number, photo: string, key: string) {
  return db.$transaction(async tx => {
    const booking = await lockBooking(tx, booking_id);
    const prior = await tx.job.findUnique({ where: { id: key } });
    if (prior && prior.booking_id === booking_id && prior.machine_id === machine_id && prior.operator_id === operator_id) return prior;
    if (!booking.field_id) throw new Error("field_required");
    if (terms.parse(booking.terms).mode === "DAY") throw new Error("invalid_field_rate");
    const started_at = await now(tx);
    for (const [resource_id, kind] of [[machine_id, "MACHINE"], [operator_id, "OPERATOR"]]) {
      await tx.resource_reservation.findFirstOrThrow({ where: {
        booking_id, resource_id, resource: { kind, quarantined: false },
        state: "CONFIRMED", starts_at: { lte: started_at }, ends_at: { gt: started_at },
      } });
    }
    if (booking.state === "CONFIRMED") {
      await tx.booking.update({ where: { id: booking_id }, data: { state: "ACTIVE" } });
    } else if (booking.state !== "ACTIVE") throw new Error("invalid_job_state");
    await tx.resource_reservation.updateMany({ where: { booking_id, state: "CONFIRMED" }, data: { state: "ACTIVE" } });
    return tx.job.create({ data: { id: key, booking_id, machine_id, operator_id, started_at,
      meter_start: meter.parse(opening), evidence: { opening: z.string().min(1).parse(photo) } } });
  });
}

export async function finishJob(jobId: string, input: z.input<typeof finishInput>) {
  const data = finishInput.parse(input);
  const result = await db.$transaction(async tx => {
    const { booking_id } = await tx.job.findUniqueOrThrow({ where: { id: jobId } });
    const booking = await lockBooking(tx, booking_id);
    const job = await tx.job.findUniqueOrThrow({ where: { id: jobId } });
    if (job.finished_at) return tx.invoice.findUnique({ where: { booking_id } });
    const price = terms.parse(booking.terms);
    if (!booking.field_id) throw new Error("field_required");
    const field = await tx.field.findUniqueOrThrow({ where: { id: booking.field_id } });
    const prior = await tx.job.aggregate({ where: { booking_id }, _sum: { acres_done: true } });
    const done = new Prisma.Decimal(data.acres).add(prior._sum.acres_done ?? 0);
    const elapsed = new Prisma.Decimal(data.end).sub(job.meter_start);
    if (done.gt(field.acres) || elapsed.lt(0) || elapsed.gt(24) || elapsed.mul(60).lt(data.pauseMinutes)) {
      throw new Error("invalid_job_readings");
    }
    if (data.pauseMinutes && !await tx.staff_user.findFirst({
      where: { id: data.approvedBy, role: "store_manager" }, select: { id: true },
    })) throw new Error("pause_approval_required");
    const challenge = await tx.job_challenge.findUnique({ where: { job_id: jobId } });
    if (!challenge || challenge.attempts >= 3 || +challenge.expires_at <= Date.now()) throw new Error("job_otp_required");
    if (!await compare(data.otp, challenge.otp_hash)) {
      await tx.job_challenge.update({ where: { job_id: jobId }, data: { attempts: { increment: 1 } } });
      // Commit the failed attempt before reporting the error to the caller.
      return false as const;
    }
    await tx.job_challenge.delete({ where: { job_id: jobId } });
    const finished_at = await now(tx);
    await tx.job.update({ where: { id: jobId }, data: {
      finished_at, meter_end: data.end, acres_done: data.acres,
      pause_minutes: data.pauseMinutes, pause_reason: data.reason,
      pause_approved_by: data.pauseMinutes ? data.approvedBy : null,
      verified_at: finished_at,
      evidence: { ...job.evidence as Prisma.JsonObject, closing: data.photo },
    } });
    await tx.resource.update({ where: { id: job.machine_id }, data: { engine_hours: { increment: elapsed } } });
    await tx.resource_reservation.updateMany({ where: { booking_id, state: "ACTIVE" }, data: { state: "RELEASED" } });
    if (data.partial) {
      if (done.eq(field.acres)) throw new Error("no_remaining_acres");
      await breakdown(tx, jobId, field.acres.sub(done), data.photo, data.location!);
      return null;
    }
    if (booking.equipment === "Harvester") {
      await tx.booking.create({ data: {
        id: booking_id + "-reaper", harvest_id: booking_id, farmer_id: booking.farmer_id,
        field_id: booking.field_id, village_id: booking.village_id, equipment: "Straw reaper",
        requested_at: finished_at, deadline: new Date(+finished_at + 86400000),
        terms: { mode: "ACRE", rate: 0, deposit: 0, quoteRequired: true },
      } });
    }
    await tx.booking.update({ where: { id: booking_id }, data: { state: "COMPLETED" } });
    const jobs = await tx.job.findMany({ where: { booking_id } });
    return invoice(tx, booking_id, jobs.map(part => {
      const hours = part.meter_end!.sub(part.meter_start).sub(new Prisma.Decimal(part.pause_minutes).div(60));
      return { job_id: part.id, label: part.machine_id + " " + price.mode,
        amount: jobCharge(price.mode, price.rate, hours, part.acres_done!) };
    }));
  });
  if (result === false) throw new Error("invalid_job_otp");
  return result;
}
