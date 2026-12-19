BEGIN;
ALTER TABLE job ADD COLUMN verified_at timestamptz,
  ADD COLUMN pause_approved_by text REFERENCES staff_user;

CREATE TABLE job_challenge (
  job_id text PRIMARY KEY REFERENCES job ON DELETE CASCADE,
  otp_hash text NOT NULL,
  expires_at timestamptz NOT NULL,
  attempts integer NOT NULL DEFAULT 0 CHECK (attempts BETWEEN 0 AND 3)
);

CREATE FUNCTION check_job_proof() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
  IF NEW.finished_at IS NOT NULL AND NEW.verified_at IS NULL THEN
    RAISE EXCEPTION 'job_otp_required' USING ERRCODE='23514', CONSTRAINT='job_otp_required';
  END IF;
  IF NEW.pause_minutes > 0 AND NOT EXISTS (
    SELECT FROM staff_user WHERE id=NEW.pause_approved_by AND role='store_manager'
  ) THEN
    RAISE EXCEPTION 'pause_approval_required' USING ERRCODE='23514', CONSTRAINT='pause_approval_required';
  END IF;
  RETURN NEW;
END $$;
CREATE TRIGGER job_proof BEFORE INSERT OR UPDATE OF finished_at,verified_at,pause_minutes,pause_approved_by
  ON job FOR EACH ROW EXECUTE FUNCTION check_job_proof();

CREATE TABLE recovery_case (
  booking_id text PRIMARY KEY REFERENCES rental,
  opened_at timestamptz NOT NULL,
  closed_at timestamptz CHECK (closed_at >= opened_at)
);
COMMIT;
