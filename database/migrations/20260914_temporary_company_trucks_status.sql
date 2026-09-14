-- MySQL/MariaDB: add status to existing temporary tables once, if absent.
-- Existing entries start as PENDING; earlier audit snapshots keep unknown status.
ALTER TABLE temporary_company_trucks
    ADD COLUMN status VARCHAR(20) NOT NULL DEFAULT 'PENDING';

ALTER TABLE temporary_company_trucks_aud
    ADD COLUMN status VARCHAR(20) NULL;
