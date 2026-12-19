BEGIN;
ALTER TABLE booking ADD COLUMN harvest_id text UNIQUE REFERENCES booking;
CREATE TABLE spare_part (
  id text PRIMARY KEY,
  stock integer NOT NULL CHECK (stock >= 0),
  reorder_at integer NOT NULL CHECK (reorder_at >= 0)
);
INSERT INTO spare_part VALUES ('harvester-belt', 1, 2);
CREATE TABLE repair_order (
  job_id text PRIMARY KEY REFERENCES job,
  photo text NOT NULL,
  location text NOT NULL,
  part_id text REFERENCES spare_part,
  purchase_required boolean NOT NULL,
  remaining_acres numeric(6,2) NOT NULL CHECK (remaining_acres >= 0),
  opened_at timestamptz NOT NULL,
  closed_at timestamptz
);
COMMIT;
