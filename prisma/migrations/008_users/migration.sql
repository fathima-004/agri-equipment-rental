BEGIN;
CREATE TABLE staff_user (
  id text PRIMARY KEY,
  email text NOT NULL UNIQUE CHECK (email = lower(email)),
  password_hash text NOT NULL,
  role text NOT NULL CHECK (role IN ('owner','store_manager','operator','mechanic')),
  phone text UNIQUE CHECK (phone ~ '^[6-9][0-9]{9}$'),
  pin_hash text,
  resource_id text UNIQUE REFERENCES resource,
  CHECK (role <> 'operator' OR (phone IS NOT NULL AND pin_hash IS NOT NULL AND resource_id IS NOT NULL))
);
ALTER TABLE farmer
  ADD COLUMN id_type text CHECK (id_type IN ('VOTER','RATION','AADHAAR','KCC','DRIVING_LICENCE','PAN')),
  ADD COLUMN id_verified_by text REFERENCES staff_user,
  ADD COLUMN id_verified_at timestamptz,
  ADD COLUMN consent_at timestamptz,
  ADD CONSTRAINT kyc_complete CHECK (
    num_nonnulls(id_type,id_verified_by,id_verified_at,consent_at)=0 OR
    (num_nonnulls(id_type,id_verified_by,id_verified_at,consent_at,id_last_four)=5 AND consent_at <= id_verified_at)
  );
CREATE TABLE session (
  id text PRIMARY KEY,
  user_id text REFERENCES staff_user ON DELETE CASCADE,
  farmer_id text REFERENCES farmer ON DELETE CASCADE,
  expires_at timestamptz NOT NULL,
  CHECK (num_nonnulls(user_id,farmer_id)=1)
);
CREATE TABLE farmer_otp (
  farmer_id text PRIMARY KEY REFERENCES farmer ON DELETE CASCADE,
  otp_hash text NOT NULL,
  expires_at timestamptz NOT NULL,
  attempts integer NOT NULL DEFAULT 0 CHECK (attempts BETWEEN 0 AND 3)
);
COMMIT;
