-- Run once on installations that already have truck_maintenance.
-- Existing records came from the original greasing report.
ALTER TABLE truck_maintenance
    ADD COLUMN maintenance_type VARCHAR(30) NOT NULL DEFAULT 'GREASING';
