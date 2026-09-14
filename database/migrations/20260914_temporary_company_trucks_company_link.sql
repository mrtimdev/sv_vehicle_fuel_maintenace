-- MySQL/MariaDB: apply these additions once to existing temporary tables.
-- No historic rows are matched or deducted by this schema migration.
ALTER TABLE temporary_company_trucks
    ADD COLUMN company_truck_id BIGINT NULL,
    ADD UNIQUE KEY uk_temporary_company_truck_company (company_truck_id),
    ADD CONSTRAINT fk_temporary_company_truck_company
        FOREIGN KEY (company_truck_id) REFERENCES company_trucks(id);

ALTER TABLE temporary_company_trucks_aud
    ADD COLUMN company_truck_id BIGINT NULL;
