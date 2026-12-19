BEGIN;
-- AFTER sees the final group rate copied by apply_group_terms.
CREATE FUNCTION check_field_booking() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
  IF EXISTS (SELECT FROM resource WHERE model=NEW.equipment AND kind IN ('MACHINE','ATTACHMENT')) THEN
    IF NEW.field_id IS NULL THEN
      RAISE EXCEPTION 'field_required' USING ERRCODE='23514', CONSTRAINT='field_required';
    END IF;
    IF NEW.terms->>'mode' = 'DAY' THEN
      RAISE EXCEPTION 'invalid_field_rate' USING ERRCODE='23514', CONSTRAINT='invalid_field_rate';
    END IF;
  END IF;
  RETURN NEW;
END $$;
CREATE TRIGGER field_booking AFTER INSERT OR UPDATE OF equipment,field_id,terms,state ON booking
  FOR EACH ROW EXECUTE FUNCTION check_field_booking();
COMMIT;
