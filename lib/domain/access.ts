import { createHmac, timingSafeEqual } from "node:crypto";
import { cookies } from "next/headers";

export function requireRole(role: string, allowed: string[]) {
  if (!allowed.includes(role)) throw new Error("forbidden");
}

function sign(expiry: string, secret: string) {
  return createHmac("sha256", secret).update("owner:" + expiry).digest("hex");
}

export async function ownerLogin(form: FormData) {
  "use server";
  const secret = process.env.OWNER_ACCESS_KEY;
  const entered = String(form.get("key") ?? "");
  if (!secret || !timingSafeEqual(Buffer.from(sign("login", secret)), Buffer.from(sign("login", entered)))) {
    throw new Error("Invalid owner access key");
  }
  const expiry = String(Date.now() + 3600000);
  (await cookies()).set("dharti-owner", expiry + "." + sign(expiry, secret), {
    httpOnly: true, sameSite: "strict", maxAge: 3600, secure: process.env.NODE_ENV === "production",
  });
}

export async function isOwner() {
  const secret = process.env.OWNER_ACCESS_KEY;
  const [expiry, token] = (await cookies()).get("dharti-owner")?.value.split(".") ?? [];
  return !!secret && Number(expiry) > Date.now() && token === sign(expiry, secret);
}

export async function requireOwner() {
  requireRole(await isOwner() ? "owner" : "anonymous", ["owner"]);
}
