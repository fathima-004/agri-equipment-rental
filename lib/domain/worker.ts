// Start one local worker with tsx lib/domain/worker.ts alongside the Next.js server.
import { setTimeout as pause } from "node:timers/promises";
import { db } from "../db";
import { expireOffers } from "./rental";
import { processOverdue } from "./overdue";

async function run() {
  do {
    try {
      await expireOffers();
      await processOverdue();
    } catch (error) {
      if (process.argv.includes("--once")) throw error;
      console.error("Rental processing failed", error instanceof Error ? error.name : "unknown");
    }
    if (process.argv.includes("--once")) break;
    await pause(15000);
  } while (true);
}

run().finally(() => db.$disconnect());
