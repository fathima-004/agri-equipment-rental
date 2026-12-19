ALTER TABLE farmers ADD COLUMN farm_area_acres DECIMAL(12, 2);
ALTER TABLE farmers ADD CONSTRAINT farmers_positive_area
    CHECK (farm_area_acres > 0);
