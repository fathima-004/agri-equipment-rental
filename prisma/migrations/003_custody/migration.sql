BEGIN;
ALTER TABLE resource ADD COLUMN quarantined boolean NOT NULL DEFAULT false;
ALTER TABLE farmer ADD COLUMN id_last_four text CHECK (id_last_four ~ '^[0-9]{4}$');
ALTER TABLE job ADD COLUMN operator_id text REFERENCES resource,
  ADD COLUMN pause_minutes integer NOT NULL DEFAULT 0 CHECK (pause_minutes >= 0),
  ADD COLUMN pause_reason text,
  ADD COLUMN started_at timestamptz,
  ADD COLUMN finished_at timestamptz,
  ADD COLUMN evidence jsonb,
  ADD CHECK (pause_minutes = 0 OR coalesce(trim(pause_reason),'') <> ''),
  ADD CHECK (pause_minutes <= (meter_end - meter_start)*60),
  ADD CHECK (finished_at >= started_at);
CREATE TABLE rental (
  booking_id text PRIMARY KEY REFERENCES booking,
  asset_id text NOT NULL REFERENCES resource,
  template_version integer NOT NULL CHECK (template_version > 0),
  handed_at timestamptz NOT NULL,
  due_at timestamptz NOT NULL CHECK (due_at > handed_at),
  received_at timestamptz CHECK (received_at >= handed_at),
  deposit bigint NOT NULL CHECK (deposit >= 0),
  refund bigint CHECK (refund BETWEEN 0 AND deposit),
  damage bigint CHECK (damage >= 0),
  decision text CHECK (decision IN ('CLEAN','DAMAGED','UNRESOLVED')),
  reviewer text,
  CHECK (decision IS NULL OR (received_at IS NOT NULL AND reviewer IS NOT NULL AND
    refund IS NOT NULL AND damage IS NOT NULL AND refund = greatest(0, deposit-damage))),
  CHECK (decision = 'DAMAGED' OR damage = 0)
);
CREATE UNIQUE INDEX active_custody ON rental(asset_id) WHERE decision IS NULL;
CREATE TABLE invoice (
  booking_id text PRIMARY KEY REFERENCES booking,
  issued_at timestamptz NOT NULL,
  due_at timestamptz NOT NULL,
  total bigint NOT NULL CHECK (total >= 0),
  paid bigint NOT NULL DEFAULT 0 CHECK (paid BETWEEN 0 AND total),
  disputed boolean NOT NULL DEFAULT false
);
CREATE TABLE invoice_line (
  id serial PRIMARY KEY,
  booking_id text NOT NULL REFERENCES invoice,
  label text NOT NULL,
  job_id text REFERENCES job,
  amount bigint NOT NULL CHECK (amount >= 0)
);
CREATE TABLE tool_offer (
  booking_id text PRIMARY KEY REFERENCES booking,
  asset_id text NOT NULL REFERENCES resource,
  offered_at timestamptz NOT NULL,
  offer_expires_at timestamptz NOT NULL,
  status text NOT NULL DEFAULT 'OPEN' CHECK (status IN ('OPEN','EXPIRED','SKIPPED','ACCEPTED'))
);
CREATE UNIQUE INDEX open_offer ON tool_offer(asset_id) WHERE status='OPEN';
CREATE TABLE outbox (
  id text PRIMARY KEY,
  kind text NOT NULL,
  booking_id text REFERENCES booking,
  body jsonb NOT NULL,
  scheduled_at timestamptz NOT NULL,
  sent_at timestamptz
);
COMMIT;
