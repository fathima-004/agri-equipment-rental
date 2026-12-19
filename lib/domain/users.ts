import { randomInt, randomUUID } from "node:crypto";
import { compare, hash } from "bcryptjs";
import { z } from "zod";
import { db } from "../db";

const phone = z.string().regex(/^[6-9]\d{9}$/);
const email = z.email().toLowerCase();
const password = z.string().min(1).refine(value => Buffer.byteLength(value) <= 72);
const pin = z.string().regex(/^\d{4,6}$/);
const staffRole = z.enum(["owner", "store_manager", "operator", "mechanic"]);
const staff = z.discriminatedUnion("role", [
  z.object({ role: staffRole.exclude(["operator"]), email, password }),
  z.object({ role: z.literal("operator"), email, password, phone, pin, resourceId: z.string().min(1) }),
]);

export async function createStaff(input: z.input<typeof staff>) {
  const user = staff.parse(input);
  const operator = user.role === "operator" ? user : null;
  if (operator) {
    await db.resource.findFirstOrThrow({ where: { id: operator.resourceId, kind: "OPERATOR" } });
  }
  return db.staff_user.create({
    data: {
      id: randomUUID(), role: user.role, email: user.email, password_hash: await hash(user.password, 10),
      resource_id: operator?.resourceId, phone: operator?.phone,
      pin_hash: operator ? await hash(operator.pin, 10) : null,
    },
    select: { id: true, role: true, email: true, resource_id: true },
  });
}

async function identify(number: string, farmerId?: string) {
  const matches = await db.farmer.findMany({ where: { phone: phone.parse(number), id: farmerId },
    select: { id: true }, take: 2 });
  return matches.length === 1 ? matches[0] : null;
}

export async function issueDemoOtp(number: string, farmerId?: string) {
  if (process.env.DEMO_MODE !== "true") throw new Error("demo_disabled");
  const farmer = await identify(number, farmerId);
  if (!farmer) throw new Error("select_farmer");
  const code = String(randomInt(100000, 1000000));
  // Authentication expires in real time, even while the simulated season is paused.
  const data = { otp_hash: await hash(code, 10), expires_at: new Date(Date.now() + 300000), attempts: 0 };
  await db.farmer_otp.upsert({ where: { farmer_id: farmer.id },
    create: { farmer_id: farmer.id, ...data }, update: data });
  return { label: "demo OTP", code };
}

const login = z.union([
  z.object({ email, password }).strict(),
  z.object({ phone, pin }).strict(),
  z.object({ phone, otp: z.string().regex(/^\d{6}$/), farmerId: z.string().optional() }).strict(),
]);

export async function verifyLogin(input: z.input<typeof login>) {
  const parsed = login.safeParse(input);
  if (!parsed.success) return null;
  const data = parsed.data;
  if ("otp" in data) {
    if (process.env.DEMO_MODE !== "true") return null;
    const farmer = await identify(data.phone, data.farmerId);
    if (!farmer) return null;
    const farmer_id = farmer.id;
    return db.$transaction(async tx => {
      await tx.$queryRaw`SELECT farmer_id FROM farmer_otp WHERE farmer_id=${farmer_id} FOR UPDATE`;
      const challenge = await tx.farmer_otp.findUnique({ where: { farmer_id } });
      if (!challenge || challenge.attempts >= 3 || +challenge.expires_at <= Date.now()) return null;
      if (!await compare(data.otp, challenge.otp_hash)) {
        await tx.farmer_otp.update({ where: { farmer_id }, data: { attempts: { increment: 1 } } });
        return null;
      }
      await tx.farmer_otp.delete({ where: { farmer_id } });
      return { userId: farmer_id, farmerId: farmer_id, role: "farmer" as const };
    });
  }
  const user = await db.staff_user.findUnique({
    where: "email" in data ? { email: data.email } : { phone: data.phone },
  });
  if (!user || (user.role === "operator") !== ("pin" in data)) return null;
  const valid = "pin" in data ? await compare(data.pin, user.pin_hash!) : await compare(data.password, user.password_hash);
  return valid ? { userId: user.id, role: staffRole.parse(user.role), resourceId: user.resource_id ?? undefined } : null;
}
