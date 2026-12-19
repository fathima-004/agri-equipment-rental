BEGIN;
CREATE TABLE clock_history (
  id serial PRIMARY KEY,
  from_time timestamptz NOT NULL,
  to_time timestamptz NOT NULL,
  recorded_at timestamptz NOT NULL DEFAULT clock_timestamp()
);
CREATE FUNCTION record_clock_change() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
  INSERT INTO clock_history(from_time,to_time) VALUES (OLD.season_time,NEW.season_time);
  RETURN NEW;
END $$;
CREATE TRIGGER log_clock AFTER UPDATE ON app_clock FOR EACH ROW
  WHEN (OLD.season_time IS DISTINCT FROM NEW.season_time)
  EXECUTE FUNCTION record_clock_change();

CREATE FUNCTION advance_clock(target timestamptz) RETURNS timestamptz LANGUAGE plpgsql AS $$
BEGIN
  UPDATE app_clock SET season_time=target WHERE id=1 AND season_time < target;
  IF NOT FOUND THEN
    RAISE EXCEPTION 'clock_must_advance' USING ERRCODE='23514', CONSTRAINT='clock_must_advance';
  END IF;
  RETURN target;
END $$;
COMMIT;
