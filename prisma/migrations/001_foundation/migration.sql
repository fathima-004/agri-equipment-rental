BEGIN;
CREATE EXTENSION IF NOT EXISTS btree_gist;

CREATE TABLE app_clock (
  id integer PRIMARY KEY DEFAULT 1 CHECK (id = 1),
  season_time timestamptz NOT NULL
);

CREATE TABLE village (
  id text PRIMARY KEY,
  district text NOT NULL,
  acres_per_bigha numeric(10,6) NOT NULL CHECK (acres_per_bigha > 0),
  factor_source text NOT NULL
);
CREATE TABLE travel_time (
  origin text REFERENCES village,
  destination text REFERENCES village,
  minutes integer NOT NULL CHECK (minutes >= 0),
  PRIMARY KEY (origin, destination)
);
CREATE TABLE farmer (
  id text PRIMARY KEY,
  name text NOT NULL,
  phone text NOT NULL CHECK (phone ~ '^[6-9][0-9]{9}$'),
  family_member boolean NOT NULL DEFAULT false,
  village_id text NOT NULL REFERENCES village
);
CREATE UNIQUE INDEX primary_phone ON farmer(phone) WHERE NOT family_member;

CREATE TABLE field (
  id text PRIMARY KEY,
  farmer_id text NOT NULL REFERENCES farmer,
  village_id text NOT NULL REFERENCES village,
  original_area numeric(12,4) NOT NULL CHECK (original_area > 0),
  unit text NOT NULL CHECK (unit IN ('ACRE','BIGHA')),
  factor numeric(10,6) NOT NULL CHECK (factor > 0),
  factor_source text NOT NULL,
  acres numeric(6,2) NOT NULL CHECK (acres > 0 AND acres <= 200),
  CHECK (acres = round(original_area * factor, 2) AND (unit <> 'ACRE' OR factor = 1)),
  UNIQUE (id, farmer_id)
);

CREATE TABLE resource (
  id text PRIMARY KEY,
  kind text NOT NULL CHECK (kind IN ('MACHINE','ATTACHMENT','OPERATOR','TOOL')),
  model text NOT NULL,
  engine_hours numeric(10,2) NOT NULL DEFAULT 0 CHECK (engine_hours >= 0),
  next_service_at numeric(10,2) CHECK (next_service_at > 0),
  CHECK (kind <> 'MACHINE' OR next_service_at IS NOT NULL)
);

CREATE TABLE booking_transition (
  from_state text,
  to_state text,
  PRIMARY KEY (from_state, to_state)
);
INSERT INTO booking_transition VALUES
  ('REQUESTED','HELD'), ('REQUESTED','CONFIRMED'), ('REQUESTED','CANCELLED'),
  ('HELD','CONFIRMED'), ('HELD','CANCELLED'), ('HELD','REQUESTED'),
  ('CONFIRMED','ACTIVE'), ('CONFIRMED','CANCELLED'),
  ('ACTIVE','COMPLETED'), ('COMPLETED','BILLED'), ('BILLED','PAID');

CREATE TABLE booking (
  id text PRIMARY KEY,
  farmer_id text NOT NULL REFERENCES farmer,
  field_id text,
  village_id text NOT NULL REFERENCES village,
  requested_at timestamptz NOT NULL,
  deadline timestamptz NOT NULL,
  state text NOT NULL DEFAULT 'REQUESTED',
  terms jsonb NOT NULL,
  FOREIGN KEY (field_id, farmer_id) REFERENCES field(id, farmer_id),
  CONSTRAINT valid_terms CHECK ((
    jsonb_typeof(terms) = 'object'
    AND terms->>'mode' IN ('HOUR','ACRE','DAY')
    AND jsonb_typeof(terms->'rate') = 'number'
    AND jsonb_typeof(terms->'deposit') = 'number'
    AND terms->>'rate' ~ '^[0-9]+$' AND terms->>'deposit' ~ '^[0-9]+$'
    AND (terms->>'rate')::bigint >= 0 AND (terms->>'deposit')::bigint >= 0
  ) IS TRUE)
);

CREATE FUNCTION guard_booking() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
  IF TG_OP = 'INSERT' THEN
    IF NEW.state <> 'REQUESTED' THEN
      RAISE EXCEPTION 'invalid_initial_state' USING ERRCODE='23514', CONSTRAINT='invalid_initial_state';
    END IF;
  ELSE
    IF OLD.state <> 'REQUESTED' AND NEW.terms IS DISTINCT FROM OLD.terms THEN
      RAISE EXCEPTION 'frozen_terms' USING ERRCODE='23514', CONSTRAINT='frozen_terms';
    END IF;
    IF NEW.state <> OLD.state AND NOT EXISTS (
      SELECT FROM booking_transition WHERE from_state = OLD.state AND to_state = NEW.state
    ) THEN
      RAISE EXCEPTION 'invalid_transition' USING ERRCODE='23514', CONSTRAINT='invalid_transition';
    END IF;
  END IF;
  RETURN NEW;
END $$;
CREATE TRIGGER booking_rules BEFORE INSERT OR UPDATE ON booking
  FOR EACH ROW EXECUTE FUNCTION guard_booking();

CREATE TABLE resource_reservation (
  booking_id text REFERENCES booking,
  resource_id text REFERENCES resource,
  starts_at timestamptz NOT NULL,
  ends_at timestamptz NOT NULL CHECK (ends_at > starts_at),
  travel_before integer NOT NULL CHECK (travel_before >= 0),
  travel_after integer NOT NULL CHECK (travel_after >= 0),
  blocked_from timestamptz NOT NULL,
  blocked_to timestamptz NOT NULL,
  state text NOT NULL CHECK (state IN ('HELD','CONFIRMED','ACTIVE','RELEASED')),
  PRIMARY KEY (booking_id, resource_id),
  CONSTRAINT resource_overlap EXCLUDE USING gist
    (resource_id WITH =, tstzrange(blocked_from, blocked_to, '[)') WITH &&)
    WHERE (state IN ('HELD','CONFIRMED','ACTIVE')) DEFERRABLE INITIALLY IMMEDIATE
);
CREATE FUNCTION set_bounds() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
  NEW.blocked_from := NEW.starts_at - make_interval(mins => NEW.travel_before);
  NEW.blocked_to := NEW.ends_at + make_interval(mins => NEW.travel_after);
  RETURN NEW;
END $$;
CREATE TRIGGER reservation_bounds BEFORE INSERT OR UPDATE ON resource_reservation
  FOR EACH ROW EXECUTE FUNCTION set_bounds();

CREATE TABLE job (
  id text PRIMARY KEY,
  booking_id text NOT NULL REFERENCES booking,
  machine_id text NOT NULL REFERENCES resource,
  meter_start numeric(10,2) NOT NULL CHECK (meter_start >= 0),
  meter_end numeric(10,2) CHECK (meter_end BETWEEN meter_start AND meter_start + 24),
  acres_done numeric(6,2) CHECK (acres_done > 0)
);
CREATE FUNCTION check_dispatch() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE
  machine resource%ROWTYPE;
BEGIN
  IF TG_OP = 'INSERT' OR NEW.machine_id <> OLD.machine_id OR NEW.booking_id <> OLD.booking_id THEN
    SELECT * INTO STRICT machine FROM resource WHERE id = NEW.machine_id FOR UPDATE;
    IF machine.kind <> 'MACHINE' OR greatest(machine.engine_hours, NEW.meter_start) >= machine.next_service_at THEN
      RAISE EXCEPTION 'service_due' USING ERRCODE='23514', CONSTRAINT='service_due';
    END IF;
  END IF;
  IF NEW.acres_done IS NOT NULL AND NOT EXISTS (
    SELECT FROM booking b JOIN field f ON b.field_id = f.id
    WHERE b.id = NEW.booking_id AND NEW.acres_done <= f.acres
  ) THEN
    RAISE EXCEPTION 'field_area_exceeded' USING ERRCODE='23514', CONSTRAINT='field_area_exceeded';
  END IF;
  RETURN NEW;
END $$;
CREATE TRIGGER dispatch_rules BEFORE INSERT OR UPDATE ON job
  FOR EACH ROW EXECUTE FUNCTION check_dispatch();

CREATE TABLE journal_entry (
  id text PRIMARY KEY,
  booking_id text REFERENCES booking,
  posted_at timestamptz NOT NULL,
  description text NOT NULL
);
CREATE TABLE ledger_line (
  id bigserial PRIMARY KEY,
  entry_id text NOT NULL REFERENCES journal_entry,
  account text NOT NULL,
  debit bigint NOT NULL DEFAULT 0 CHECK (debit >= 0),
  credit bigint NOT NULL DEFAULT 0 CHECK (credit >= 0),
  CHECK ((debit > 0) <> (credit > 0))
);
CREATE INDEX entry_lines ON ledger_line(entry_id);

CREATE FUNCTION check_balance() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE
  entry text;
BEGIN
  IF TG_TABLE_NAME = 'journal_entry' THEN
    entry := NEW.id;
  ELSE
    entry := NEW.entry_id;
  END IF;
  IF NOT EXISTS (
    SELECT FROM ledger_line WHERE entry_id = entry
    GROUP BY entry_id HAVING sum(debit) = sum(credit)
  ) THEN
    RAISE EXCEPTION 'unbalanced_entry' USING ERRCODE='23514', CONSTRAINT='unbalanced_entry';
  END IF;
  RETURN NULL;
END $$;
CREATE CONSTRAINT TRIGGER journal_balance AFTER INSERT ON journal_entry
  DEFERRABLE INITIALLY DEFERRED FOR EACH ROW EXECUTE FUNCTION check_balance();
CREATE CONSTRAINT TRIGGER ledger_balance AFTER INSERT ON ledger_line
  DEFERRABLE INITIALLY DEFERRED FOR EACH ROW EXECUTE FUNCTION check_balance();

CREATE FUNCTION forbid_ledger_edits() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
  RAISE EXCEPTION 'ledger_append_only' USING ERRCODE='23514', CONSTRAINT='ledger_append_only';
END $$;
CREATE TRIGGER immutable_journal BEFORE UPDATE OR DELETE OR TRUNCATE ON journal_entry
  FOR EACH STATEMENT EXECUTE FUNCTION forbid_ledger_edits();
CREATE TRIGGER immutable_lines BEFORE UPDATE OR DELETE OR TRUNCATE ON ledger_line
  FOR EACH STATEMENT EXECUTE FUNCTION forbid_ledger_edits();
COMMIT;
