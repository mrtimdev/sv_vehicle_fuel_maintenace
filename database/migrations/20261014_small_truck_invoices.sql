-- MySQL/MariaDB: apply once with the application stopped.
ALTER TABLE company_small_trucks ADD COLUMN deduction_date DATE NULL;
ALTER TABLE company_small_trucks_aud ADD COLUMN deduction_date DATE NULL;

CREATE TABLE IF NOT EXISTS small_truck_invoices (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    company_small_truck_id BIGINT NOT NULL UNIQUE,
    khb INT,
    coke INT,
    fsmcg INT,
    other_ticket INT,
    total INT,
    created_at DATETIME(6),
    updated_at DATETIME(6),
    created_by BIGINT,
    updated_by BIGINT,
    FOREIGN KEY (company_small_truck_id) REFERENCES company_small_trucks(id)
);

CREATE TABLE IF NOT EXISTS small_truck_invoices_aud (
    id BIGINT NOT NULL,
    rev INT NOT NULL,
    revtype TINYINT,
    company_small_truck_id BIGINT,
    khb INT,
    coke INT,
    fsmcg INT,
    other_ticket INT,
    total INT,
    created_at DATETIME(6),
    updated_at DATETIME(6),
    created_by BIGINT,
    updated_by BIGINT,
    PRIMARY KEY (rev, id)
);

CREATE TABLE IF NOT EXISTS small_truck_invoices_verify (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    invoice_id BIGINT NOT NULL UNIQUE,
    khb_verified BOOLEAN,
    coke_verified BOOLEAN,
    fsmcg_verified BOOLEAN,
    other_verified BOOLEAN,
    khb_reason TEXT,
    coke_reason TEXT,
    fsmcg_reason TEXT,
    other_reason TEXT,
    verified_by BIGINT,
    verified_at DATETIME(6),
    created_at DATETIME(6),
    updated_at DATETIME(6),
    FOREIGN KEY (invoice_id) REFERENCES small_truck_invoices(id)
);

CREATE TABLE IF NOT EXISTS small_truck_invoices_verify_aud (
    id BIGINT NOT NULL,
    rev INT NOT NULL,
    revtype TINYINT,
    invoice_id BIGINT,
    khb_verified BOOLEAN,
    coke_verified BOOLEAN,
    fsmcg_verified BOOLEAN,
    other_verified BOOLEAN,
    khb_reason TEXT,
    coke_reason TEXT,
    fsmcg_reason TEXT,
    other_reason TEXT,
    verified_by BIGINT,
    verified_at DATETIME(6),
    created_at DATETIME(6),
    updated_at DATETIME(6),
    PRIMARY KEY (rev, id)
);

