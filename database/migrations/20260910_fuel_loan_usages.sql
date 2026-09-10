-- MySQL/MariaDB: run once with the application stopped, after the fuel loan
-- balance/status migration. Fresh databases are created by Hibernate.
CREATE TABLE IF NOT EXISTS fuel_loan_usages (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    fuel_loan_id BIGINT NOT NULL,
    company_truck_id BIGINT NOT NULL,
    quantity DECIMAL(12, 2) NOT NULL,
    created_at DATETIME(6) NOT NULL,
    created_by VARCHAR(255) NOT NULL,
    INDEX idx_fuel_loan_usage_loan (fuel_loan_id),
    INDEX idx_fuel_loan_usage_company_truck (company_truck_id),
    CONSTRAINT fk_fuel_loan_usage_loan FOREIGN KEY (fuel_loan_id) REFERENCES fuel_loans(id),
    CONSTRAINT fk_fuel_loan_usage_company_truck FOREIGN KEY (company_truck_id) REFERENCES company_trucks(id)
);

CREATE TABLE IF NOT EXISTS fuel_loan_usages_aud (
    id BIGINT NOT NULL,
    rev INT NOT NULL,
    revtype TINYINT,
    fuel_loan_id BIGINT,
    company_truck_id BIGINT,
    quantity DECIMAL(12, 2),
    created_at DATETIME(6),
    created_by VARCHAR(255),
    PRIMARY KEY (rev, id)
);

-- Previous balances were calculated without stored usage. Requeue those loans
-- so the next automatic calculation (or Calculate balance per truck) creates
-- the actual links. Loans with recorded usage are preserved, including when
-- Hibernate has already created the new tables before this migration runs.
UPDATE fuel_loans f SET balance = quantity, status = 'PENDING', version = COALESCE(version, 0) + 1
WHERE quantity > 0 AND status IN ('PARTIAL', 'COMPLETED')
    AND NOT EXISTS (SELECT 1 FROM fuel_loan_usages u WHERE u.fuel_loan_id = f.id);
