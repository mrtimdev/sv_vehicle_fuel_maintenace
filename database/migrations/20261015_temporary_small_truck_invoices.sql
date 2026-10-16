-- MySQL/MariaDB: run once with the application stopped, after the small-truck
-- invoice/deduction_date migration. New writes require a deduction date.
ALTER TABLE temporary_company_small_trucks ADD COLUMN deduction_date DATE NULL;
-- Legacy temporary entries used their record date for deduction matching.
UPDATE temporary_company_small_trucks SET deduction_date = date WHERE deduction_date IS NULL;
ALTER TABLE temporary_company_small_trucks MODIFY COLUMN deduction_date DATE NOT NULL;
ALTER TABLE temporary_company_small_trucks_aud ADD COLUMN deduction_date DATE NULL;
-- Preserve known deduction dates for already linked records only.
UPDATE company_small_trucks c
JOIN temporary_company_small_trucks t ON t.company_small_truck_id = c.id
SET c.deduction_date = DATE(c.deducted_at)
WHERE c.deduction_date IS NULL AND c.deducted_at IS NOT NULL;

CREATE TABLE IF NOT EXISTS temporary_small_truck_invoices (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    temporary_company_small_truck_id BIGINT NOT NULL UNIQUE,
    khb INT NULL,
    coke INT NULL,
    fsmcg INT NULL,
    other_ticket INT NULL,
    created_at DATETIME(6) NULL,
    updated_at DATETIME(6) NULL,
    created_by BIGINT NULL,
    updated_by BIGINT NULL,
    FOREIGN KEY (temporary_company_small_truck_id) REFERENCES temporary_company_small_trucks(id)
);
CREATE TABLE IF NOT EXISTS temporary_small_truck_invoices_aud (
    id BIGINT NOT NULL,
    rev INT NOT NULL,
    revtype TINYINT NULL,
    temporary_company_small_truck_id BIGINT NULL,
    khb INT NULL,
    coke INT NULL,
    fsmcg INT NULL,
    other_ticket INT NULL,
    created_at DATETIME(6) NULL,
    updated_at DATETIME(6) NULL,
    created_by BIGINT NULL,
    updated_by BIGINT NULL,
    PRIMARY KEY (rev, id)
);
