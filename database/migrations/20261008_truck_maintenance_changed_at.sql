-- Existing records have no reliably recorded timestamp. Keep NULL for those records.
ALTER TABLE truck_maintenance ADD COLUMN changed_at DATETIME NULL;
