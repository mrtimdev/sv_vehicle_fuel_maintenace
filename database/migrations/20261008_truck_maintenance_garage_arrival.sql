-- Existing histories have no reliable garage arrival time; retain NULL.
ALTER TABLE truck_maintenance_history ADD COLUMN garage_arrived_at DATETIME NULL;
