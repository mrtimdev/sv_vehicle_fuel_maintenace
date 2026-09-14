-- MySQL/MariaDB: apply to an existing temporary_company_trucks table.
-- Match optional import columns in company_trucks without replacing missing
-- Excel values with invented zeroes. Existing rows retain their values.
ALTER TABLE temporary_company_trucks
    MODIFY COLUMN total_km DOUBLE NULL,
    MODIFY COLUMN average DOUBLE NULL,
    MODIFY COLUMN total_oils_change DOUBLE NULL;
