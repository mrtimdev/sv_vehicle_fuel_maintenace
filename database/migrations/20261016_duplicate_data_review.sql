-- MySQL/MariaDB: apply once with the application stopped, after the clear-status migration.
ALTER TABLE company_trucks
    ADD COLUMN clear_source VARCHAR(32) NULL,
    ADD COLUMN check_status VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    ADD COLUMN checked_by BIGINT NULL,
    ADD COLUMN checked_at DATETIME(6) NULL,
    ADD CONSTRAINT fk_company_trucks_checked_by FOREIGN KEY (checked_by) REFERENCES users(id);
ALTER TABLE company_trucks_aud
    ADD COLUMN clear_source VARCHAR(32) NULL,
    ADD COLUMN check_status VARCHAR(20) NULL,
    ADD COLUMN checked_by BIGINT NULL,
    ADD COLUMN checked_at DATETIME(6) NULL;
ALTER TABLE company_small_trucks ADD COLUMN clear_source VARCHAR(32) NULL;
ALTER TABLE company_small_trucks_aud ADD COLUMN clear_source VARCHAR(32) NULL;
UPDATE company_trucks SET clear_source = 'FUEL_DEDUCTION' WHERE clear_status = 'CLEARED' AND clear_source IS NULL;
UPDATE company_small_trucks SET clear_source = 'FUEL_DEDUCTION' WHERE clear_status = 'CLEARED' AND clear_source IS NULL;
CREATE INDEX idx_company_trucks_duplicate_review ON company_trucks (truck_id, date, clear_status);
