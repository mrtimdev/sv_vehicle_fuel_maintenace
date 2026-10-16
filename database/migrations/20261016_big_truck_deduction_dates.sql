-- MySQL/MariaDB: apply once with the application stopped.
-- Main records may retain an unknown legacy deduction date; all new manual/import writes require it.
ALTER TABLE company_trucks ADD COLUMN deduction_date DATE NULL;
ALTER TABLE company_trucks_aud ADD COLUMN deduction_date DATE NULL;
ALTER TABLE temporary_company_trucks ADD COLUMN deduction_date DATE NULL;
UPDATE temporary_company_trucks SET deduction_date = date WHERE deduction_date IS NULL;
ALTER TABLE temporary_company_trucks MODIFY COLUMN deduction_date DATE NOT NULL;
ALTER TABLE temporary_company_trucks_aud ADD COLUMN deduction_date DATE NULL;
UPDATE company_trucks c
JOIN temporary_company_trucks t ON t.company_truck_id = c.id
SET c.deduction_date = DATE(c.deducted_at)
WHERE c.deduction_date IS NULL AND c.deducted_at IS NOT NULL;
