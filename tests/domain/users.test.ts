import { test, after } from "node:test";
import assert from "node:assert/strict";
import { randomUUID } from "node:crypto";
import { db } from "../../lib/db";
import { createStaff, issueDemoOtp, verifyLogin } from "../../lib/domain/users";

after(() => db.$disconnect());

test("staff credentials, operator PIN, session ownership and KYC limits", async () => {
  const password = randomUUID();
  const email = password + "@dharti.test";
  const manager = await createStaff({ role: "store_manager", email, password });
  assert.equal((await verifyLogin({ email, password }))?.userId, manager.id);
  assert.equal(await verifyLogin({ email, password: "wrong" }), null);
  const operator = await createStaff({ role: "operator", email: "op-" + email, password,
    phone: "9000000200", resourceId: "operator-2", pin: "7521" });
  assert.equal(await verifyLogin({ email: operator.email, password }), null);
  const result = await verifyLogin({ phone: "9000000200", pin: "7521" });
  assert.equal(result?.userId, operator.id);
  await assert.rejects(db.session.create({ data: { id: randomUUID(), user_id: manager.id,
    farmer_id: "farmer-1", expires_at: new Date() } }));
  await assert.rejects(db.farmer.update({ where: { id: "farmer-1" }, data: { id_type: "AADHAAR" } }));
});

test("demo OTP is hashed, limited to three attempts and consumed once", async t => {
  const old = process.env.DEMO_MODE;
  t.after(() => {
    if (old === undefined) delete process.env.DEMO_MODE;
    else process.env.DEMO_MODE = old;
  });
  process.env.DEMO_MODE = "true";
  const phone = "9000000000";
  const { code } = await issueDemoOtp(phone);
  const row = await db.farmer_otp.findUniqueOrThrow({ where: { farmer_id: "farmer-1" } });
  assert.notEqual(row.otp_hash, code);
  for (let i = 0; i < 3; i++) assert.equal(await verifyLogin({ phone, otp: "000000" }), null);
  assert.equal(await verifyLogin({ phone, otp: code }), null);
  const { code: otp } = await issueDemoOtp(phone);
  const results = await Promise.all([verifyLogin({ phone, otp }), verifyLogin({ phone, otp })]);
  assert.equal(results.filter(Boolean).length, 1);
});
