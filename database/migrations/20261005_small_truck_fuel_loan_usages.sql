-- MySQL/MariaDB: run once with the application stopped, after the fuel loan
-- balance/status migration. Fresh databases are created by Hibernate.
CREATE TABLE IF NOT EXISTS small_truck_fuel_loan_usages (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    fuel_loan_id BIGINT NOT NULL,
    company_small_truck_id BIGINT NOT NULL,
    quantity DECIMAL(12, 2) NOT NULL,
    created_at DATETIME(6) NOT NULL,
    created_by VARCHAR(255) NOT NULL,
    INDEX idx_small_fuel_loan_usage_loan (fuel_loan_id),
    INDEX idx_small_fuel_loan_usage_company_small_truck (company_small_truck_id),
    CONSTRAINT fk_small_fuel_loan_usage_loan FOREIGN KEY (fuel_loan_id) REFERENCES fuel_loans(id),
    CONSTRAINT fk_small_fuel_loan_usage_company_small_truck FOREIGN KEY (company_small_truck_id) REFERENCES company_small_trucks(id)
);

CREATE TABLE IF NOT EXISTS small_truck_fuel_loan_usages_aud (
    id BIGINT NOT NULL,
    rev INT NOT NULL,
    revtype TINYINT,
    fuel_loan_id BIGINT,
    company_small_truck_id BIGINT,
    quantity DECIMAL(12, 2),
    created_at DATETIME(6),
    created_by VARCHAR(255),
    PRIMARY KEY (rev, id)
);

