import { after, test } from "node:test";
import assert from "node:assert/strict";
import { db } from "../../lib/db";
import { errorCode } from "../../lib/domain/errors";

after(() => db.$disconnect());
test("group and subsidy errors carry the shared SQLSTATE and constraint name", async () => {
  await db.$transaction(async tx => {
    // Read diagnostics inside PostgreSQL because Prisma wraps trigger failures.
    await tx.$executeRaw`DO $$
    DECLARE actual text;
    BEGIN
      INSERT INTO booking(id, farmer_id, village_id, requested_at, deadline, terms)
        VALUES ('diagnostic-test','farmer-1','Rampur',now(),now(),'{"mode":"DAY","rate":1,"deposit":0}');
      UPDATE booking SET state='HELD' WHERE id='diagnostic-test';
      BEGIN
        UPDATE booking SET group_id='other' WHERE id='diagnostic-test';
        RAISE EXCEPTION 'expected frozen group';
      EXCEPTION WHEN check_violation THEN
        GET STACKED DIAGNOSTICS actual = CONSTRAINT_NAME;
        IF actual <> 'frozen_group' THEN RAISE EXCEPTION 'wrong group code'; END IF;
      END;
      DELETE FROM booking WHERE id='diagnostic-test';
      BEGIN
        INSERT INTO subsidy VALUES ('diagnostic-test','harvester-1',100,40,'PAID');
        RAISE EXCEPTION 'expected invalid start';
      EXCEPTION WHEN check_violation THEN
        GET STACKED DIAGNOSTICS actual = CONSTRAINT_NAME;
        IF actual <> 'invalid_claim_start' THEN RAISE EXCEPTION 'wrong start code'; END IF;
      END;
      INSERT INTO subsidy VALUES ('diagnostic-test','harvester-1',100,40,'DRAFT');
      BEGIN
        UPDATE subsidy SET state='PAID' WHERE id='diagnostic-test';
        RAISE EXCEPTION 'expected invalid transition';
      EXCEPTION WHEN check_violation THEN
        GET STACKED DIAGNOSTICS actual = CONSTRAINT_NAME;
        IF actual <> 'invalid_claim_transition' THEN RAISE EXCEPTION 'wrong transition code'; END IF;
      END;
      DELETE FROM subsidy_event WHERE claim_id='diagnostic-test';
      DELETE FROM subsidy WHERE id='diagnostic-test';
    END $$`;
  });
  assert.equal(errorCode({ constraint: "frozen_group" }), "frozen_group");
  assert.equal(errorCode(new Error("SQL: invalid_claim_transition")), "invalid_claim_transition");
  assert.equal(errorCode(new Error("other")), undefined);
});
