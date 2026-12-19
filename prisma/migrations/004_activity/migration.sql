BEGIN;
CREATE TABLE diesel_fill (
  id text PRIMARY KEY,
  job_id text NOT NULL REFERENCES job,
  litres numeric(6,2) NOT NULL CHECK (litres BETWEEN 1 AND 400),
  price bigint NOT NULL CHECK (price BETWEEN 1000 AND 30000),
  meter numeric(10,2) NOT NULL CHECK (meter >= 0),
  receipt text NOT NULL,
  recorded_at timestamptz NOT NULL
);
CREATE TABLE payment (
  id text PRIMARY KEY,
  receipt serial UNIQUE,
  farmer_id text NOT NULL REFERENCES farmer,
  amount bigint NOT NULL CHECK (amount > 0),
  method text NOT NULL CHECK (method IN ('CASH','UPI')),
  received_at timestamptz NOT NULL
);
CREATE TABLE allocation (
  payment_id text REFERENCES payment,
  booking_id text REFERENCES invoice,
  amount bigint NOT NULL CHECK (amount > 0),
  PRIMARY KEY (payment_id, booking_id)
);
COMMIT;
