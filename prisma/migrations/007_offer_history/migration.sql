BEGIN;
-- Existing offers receive IDs too. Closed offers remain available for the miss count.
ALTER TABLE tool_offer DROP CONSTRAINT tool_offer_pkey,
  ADD COLUMN id serial PRIMARY KEY;
CREATE INDEX tool_offer_booking_id_idx ON tool_offer(booking_id);
CREATE UNIQUE INDEX open_offer_per_booking ON tool_offer(booking_id) WHERE status = 'OPEN';
COMMIT;
