BEGIN;
CREATE OR REPLACE FUNCTION group_terms() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE
  agreement group_agreement%ROWTYPE;
BEGIN
  IF OLD.state <> 'REQUESTED' AND NEW.group_id IS DISTINCT FROM OLD.group_id THEN
    RAISE EXCEPTION 'frozen_group' USING ERRCODE='23514', CONSTRAINT='frozen_group';
  END IF;
  IF NEW.group_id IS NOT NULL AND NEW.state IN ('CONFIRMED','HELD') AND OLD.state = 'REQUESTED' THEN
    SELECT * INTO STRICT agreement FROM group_agreement WHERE id = NEW.group_id FOR SHARE;
    NEW.terms := NEW.terms || jsonb_build_object('rate', agreement.rate, 'mode', agreement.mode);
  END IF;
  RETURN NEW;
END $$;

CREATE OR REPLACE FUNCTION guard_subsidy() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
  IF TG_OP='INSERT' THEN
    IF NEW.state <> 'DRAFT' THEN RAISE EXCEPTION 'invalid_claim_start' USING ERRCODE='23514', CONSTRAINT='invalid_claim_start'; END IF;
  ELSIF (OLD.state,NEW.state) NOT IN (
    ('DRAFT','SUBMITTED'), ('SUBMITTED','VERIFIED'), ('RESUBMITTED','VERIFIED'),
    ('VERIFIED','APPROVED'), ('APPROVED','PAID'), ('SUBMITTED','REJECTED'),
    ('RESUBMITTED','REJECTED'), ('VERIFIED','REJECTED'), ('REJECTED','RESUBMITTED')
  ) THEN RAISE EXCEPTION 'invalid_claim_transition' USING ERRCODE='23514', CONSTRAINT='invalid_claim_transition';
  END IF;
  INSERT INTO subsidy_event(claim_id,state,recorded_at) SELECT NEW.id,NEW.state,season_time FROM app_clock;
  RETURN NEW;
END $$;
COMMIT;
