BEGIN;
ALTER TABLE invoice ADD COLUMN crop text;
ALTER TABLE resource ADD COLUMN hourly_pay bigint NOT NULL DEFAULT 0 CHECK (hourly_pay >= 0);
UPDATE resource SET hourly_pay=15000 WHERE kind='OPERATOR';
CREATE TABLE subsidy (
  id text PRIMARY KEY,
  machine_id text NOT NULL REFERENCES resource,
  cost bigint NOT NULL CHECK (cost > 0),
  amount bigint NOT NULL CHECK (amount = round(cost::numeric * 0.40)),
  state text NOT NULL DEFAULT 'DRAFT' CHECK (state IN
    ('DRAFT','SUBMITTED','VERIFIED','APPROVED','PAID','REJECTED','RESUBMITTED'))
);
CREATE TABLE subsidy_event (
  id serial PRIMARY KEY,
  claim_id text NOT NULL REFERENCES subsidy,
  state text NOT NULL,
  recorded_at timestamptz NOT NULL
);
CREATE FUNCTION guard_subsidy() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
  IF TG_OP='INSERT' THEN
    IF NEW.state <> 'DRAFT' THEN RAISE EXCEPTION 'invalid_claim_start'; END IF;
  ELSIF (OLD.state,NEW.state) NOT IN (
    ('DRAFT','SUBMITTED'), ('SUBMITTED','VERIFIED'), ('RESUBMITTED','VERIFIED'),
    ('VERIFIED','APPROVED'), ('APPROVED','PAID'), ('SUBMITTED','REJECTED'),
    ('RESUBMITTED','REJECTED'), ('VERIFIED','REJECTED'), ('REJECTED','RESUBMITTED')
  ) THEN RAISE EXCEPTION 'invalid_claim_transition';
  END IF;
  INSERT INTO subsidy_event(claim_id,state,recorded_at) SELECT NEW.id,NEW.state,season_time FROM app_clock;
  RETURN NEW;
END $$;
CREATE TRIGGER subsidy_history AFTER INSERT OR UPDATE ON subsidy
  FOR EACH ROW EXECUTE FUNCTION guard_subsidy();
CREATE TABLE instalment (
  id text PRIMARY KEY,
  loan text NOT NULL,
  due_at timestamptz NOT NULL,
  amount bigint NOT NULL CHECK (amount > 0),
  paid_at timestamptz
);
CREATE TABLE complaint (
  id text PRIMARY KEY,
  booking_id text NOT NULL REFERENCES booking,
  asset_id text REFERENCES resource,
  category text NOT NULL CHECK (category IN ('STOPPED','BILL','SERVICE','OTHER')),
  detail text NOT NULL,
  opened_at timestamptz NOT NULL,
  status text NOT NULL DEFAULT 'OPEN' CHECK (status IN ('OPEN','RESOLVED')),
  resolution text,
  CHECK (status <> 'RESOLVED' OR coalesce(trim(resolution),'') <> '')
);
COMMIT;
