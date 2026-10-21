-- Deduction dates are optional for manual entry and imports in all four modules.
ALTER TABLE company_trucks MODIFY COLUMN deduction_date DATE NULL;
ALTER TABLE company_small_trucks MODIFY COLUMN deduction_date DATE NULL;
ALTER TABLE temporary_company_trucks MODIFY COLUMN deduction_date DATE NULL;
ALTER TABLE temporary_company_small_trucks MODIFY COLUMN deduction_date DATE NULL;
