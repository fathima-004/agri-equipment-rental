BEGIN;
CREATE TABLE group_agreement (
  id text PRIMARY KEY,
  rate bigint NOT NULL CHECK (rate >= 0 AND rate <= 9007199254740991),
  mode text NOT NULL CHECK (mode IN ('HOUR','DAY','ACRE'))
);
ALTER TABLE booking
  ADD COLUMN group_id text REFERENCES group_agreement,
  ADD COLUMN token serial UNIQUE,
  ADD COLUMN equipment text NOT NULL DEFAULT 'Unspecified',
  ADD COLUMN estimated_start timestamptz,
  ADD COLUMN estimated_end timestamptz,
  ADD COLUMN override_reason text,
  ADD COLUMN approved_by text,
  ADD CHECK ((override_reason IS NULL AND approved_by IS NULL) OR
    (coalesce(trim(override_reason),'') <> '' AND coalesce(trim(approved_by),'') <> '')),
  ADD CHECK ((estimated_start IS NULL) = (estimated_end IS NULL) AND estimated_end > estimated_start);

CREATE FUNCTION group_terms() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE
  agreement group_agreement%ROWTYPE;
BEGIN
  IF OLD.state <> 'REQUESTED' AND NEW.group_id IS DISTINCT FROM OLD.group_id THEN
    RAISE EXCEPTION 'frozen_group';
  END IF;
  IF NEW.group_id IS NOT NULL AND NEW.state IN ('CONFIRMED','HELD') AND OLD.state = 'REQUESTED' THEN
    SELECT * INTO STRICT agreement FROM group_agreement WHERE id = NEW.group_id FOR SHARE;
    NEW.terms := NEW.terms || jsonb_build_object('rate', agreement.rate, 'mode', agreement.mode);
  END IF;
  RETURN NEW;
END $$;
CREATE TRIGGER apply_group_terms BEFORE UPDATE ON booking
  FOR EACH ROW EXECUTE FUNCTION group_terms();

CREATE INDEX resource_timeline ON resource_reservation(resource_id, starts_at)
  WHERE state IN ('HELD','CONFIRMED','ACTIVE');

CREATE TABLE intake_event (
  id text PRIMARY KEY,
  provider text NOT NULL,
  event_id text NOT NULL,
  channel text NOT NULL CHECK (channel IN ('missed_call','call','whatsapp','transcript','walk_in')),
  phone text NOT NULL CHECK (phone ~ '^[6-9][0-9]{9}$'),
  message text NOT NULL,
  received_at timestamptz NOT NULL,
  draft jsonb,
  resolved_at timestamptz,
  UNIQUE(provider,event_id)
);
CREATE TABLE callback_ticket (
  intake_id text PRIMARY KEY REFERENCES intake_event,
  owner text NOT NULL,
  due_at timestamptz NOT NULL
);
COMMIT;
