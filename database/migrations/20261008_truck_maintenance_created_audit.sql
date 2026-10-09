-- Historical creators/timestamps are unknown; retain NULL rather than inventing values.
ALTER TABLE truck_maintenance
    ADD COLUMN created_by_id BIGINT NULL,
    ADD COLUMN created_at DATETIME NULL,
    ADD CONSTRAINT fk_maintenance_created_by FOREIGN KEY (created_by_id) REFERENCES users(id);
