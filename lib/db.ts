import { PrismaClient } from "@prisma/client";

const runtime = globalThis as typeof globalThis & { dhartiDb?: PrismaClient };
export const db = runtime.dhartiDb ?? new PrismaClient();

if (process.env.NODE_ENV !== "production") runtime.dhartiDb = db;
