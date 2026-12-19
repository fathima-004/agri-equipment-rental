-- Rain measured at the office gauge, one row per day. Soybean is sown only after 100 mm since 1 June.
CREATE TABLE rain_log (
    rain_day DATE PRIMARY KEY,
    mm DECIMAL(6,1) NOT NULL
);

-- What a repair cost, typed from the workshop bill, with a photo of the bill. Taken off the machine's profit.
ALTER TABLE staff_maintenance ADD COLUMN cost_paise BIGINT;
ALTER TABLE staff_maintenance ADD COLUMN bill_details VARCHAR(300);
ALTER TABLE staff_maintenance ADD COLUMN bill_photo BOOLEAN DEFAULT FALSE NOT NULL;
