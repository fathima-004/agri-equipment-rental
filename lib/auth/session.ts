import { randomBytes } from "node:crypto";
import { cookies } from "next/headers";
import { db } from "../db";

export type Role =
  | "owner"
  | "store_manager"
  | "operator"
  | "mechanic"
  | "farmer";

export type Session = {
  userId: string;
  role: Role;
  resourceId?: string;
  farmerId?: string;
};

export const SESSION_COOKIE = "dharti_session";
const SESSION_TTL_MS = 1000 * 60 * 60 * 12; // 12 hours real time

const VALID_STAFF_ROLES = new Set<Role>([
  "owner",
  "store_manager",
  "operator",
  "mechanic",
]);

export async function createSession(identity: Session): Promise<string> {
  const id = randomBytes(32).toString("hex");
  const expiresAt = new Date(Date.now() + SESSION_TTL_MS);

  await db.session.create({
    data:
      identity.role === "farmer"
        ? {
            id,
            farmer_id: identity.farmerId ?? identity.userId,
            expires_at: expiresAt,
          }
        : {
            id,
            user_id: identity.userId,
            expires_at: expiresAt,
          },
  });

  const store = await cookies();
  store.set(SESSION_COOKIE, id, {
    httpOnly: true,
    sameSite: "lax",
    path: "/",
    expires: expiresAt,
    secure: process.env.NODE_ENV === "production",
  });

  return id;
}

export async function getSession(): Promise<Session | null> {
  const store = await cookies();
  const id = store.get(SESSION_COOKIE)?.value;
  if (!id) return null;

  const row = await db.session.findUnique({
    where: { id },
    include: {
      staff_user: {
        select: { id: true, role: true, resource_id: true },
      },
      farmer: {
        select: { id: true },
      },
    },
  });

  if (!row) return null;

  if (row.expires_at.getTime() <= Date.now()) {
    await db.session.delete({ where: { id } }).catch(() => undefined);
    return null;
  }

  if (row.farmer) {
    return {
      userId: row.farmer.id,
      farmerId: row.farmer.id,
      role: "farmer",
    };
  }

  if (row.staff_user && VALID_STAFF_ROLES.has(row.staff_user.role as Role)) {
    return {
      userId: row.staff_user.id,
      role: row.staff_user.role as Role,
      resourceId: row.staff_user.resource_id ?? undefined,
    };
  }

  return null;
}

export async function requireRole(...roles: Role[]): Promise<Session> {
  const session = await getSession();
  if (!session) {
    throw new Error("unauthorized");
  }
  if (roles.length > 0 && !roles.includes(session.role)) {
    throw new Error("forbidden");
  }
  return session;
}

export async function destroySession(): Promise<void> {
  const store = await cookies();
  const id = store.get(SESSION_COOKIE)?.value;
  if (id) {
    await db.session.delete({ where: { id } }).catch(() => undefined);
  }
  store.delete(SESSION_COOKIE);
}

export function roleHomePath(role: Role): string {
  switch (role) {
    case "owner":
      return "/";
    case "store_manager":
      return "/";
    case "operator":
      return "/";
    case "mechanic":
      return "/";
    case "farmer":
      return "/";
  }
}
