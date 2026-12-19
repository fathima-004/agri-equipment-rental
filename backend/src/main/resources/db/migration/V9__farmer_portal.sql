-- Farmer portal: link each signed-in farmer to the farmer id the booking tables use, remember the
-- payment plan of app bookings, and let complaints come from the app as well as the phone line.
-- Works on H2 and PostgreSQL. Next migration must be V10.

CREATE TABLE farmer_portal_links (
    farmer_id BIGINT PRIMARY KEY REFERENCES farmers(farmer_id),
    temp_farmer_id VARCHAR(10) NOT NULL UNIQUE REFERENCES temp_farmers(id),
    linked_at TIMESTAMP(6) WITH TIME ZONE NOT NULL
);

CREATE TABLE farmer_portal_bookings (
    booking_id BIGINT PRIMARY KEY REFERENCES temp_bookings(id),
    payment_plan VARCHAR(4) NOT NULL CHECK (payment_plan IN ('FULL','EMI')),
    amount_paise BIGINT NOT NULL CHECK (amount_paise > 0),
    created_at TIMESTAMP(6) WITH TIME ZONE NOT NULL
);

ALTER TABLE call_complaints ADD COLUMN source VARCHAR(10) DEFAULT 'CALL' NOT NULL;
ALTER TABLE call_complaints ADD COLUMN description VARCHAR(500);
ALTER TABLE call_complaints ADD COLUMN machine_id VARCHAR(10);
