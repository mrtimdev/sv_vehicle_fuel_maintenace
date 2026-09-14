-- MySQL/MariaDB: optional explicit schema setup for installations without
-- Hibernate ddl-auto=update. No existing company truck records are copied.
CREATE TABLE IF NOT EXISTS temporary_company_trucks (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    date DATE NOT NULL,
    truck_id BIGINT NOT NULL,
    total_destination TEXT NOT NULL,
    total_km DOUBLE,
    average DOUBLE,
    measurement VARCHAR(255) NOT NULL,
    litre_quantity DOUBLE NOT NULL,
    total_oils_change DOUBLE,
    other_oils TEXT,
    note TEXT,
    status VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    company_truck_id BIGINT,
    created_by BIGINT,
    updated_by BIGINT,
    created_at DATETIME(6) NOT NULL,
    updated_at DATETIME(6),
    UNIQUE KEY uk_temporary_company_truck_company (company_truck_id),
    CONSTRAINT fk_temporary_company_truck_company FOREIGN KEY (company_truck_id) REFERENCES company_trucks(id),
    CONSTRAINT fk_temporary_company_truck FOREIGN KEY (truck_id) REFERENCES trucks(id),
    CONSTRAINT fk_temporary_company_truck_creator FOREIGN KEY (created_by) REFERENCES users(id),
    CONSTRAINT fk_temporary_company_truck_updater FOREIGN KEY (updated_by) REFERENCES users(id)
);

CREATE TABLE IF NOT EXISTS temporary_company_trucks_aud (
    id BIGINT NOT NULL,
    rev INT NOT NULL,
    revtype TINYINT,
    date DATE,
    truck_id BIGINT,
    total_destination TEXT,
    total_km DOUBLE,
    average DOUBLE,
    measurement VARCHAR(255),
    litre_quantity DOUBLE,
    total_oils_change DOUBLE,
    other_oils TEXT,
    note TEXT,
    status VARCHAR(20),
    company_truck_id BIGINT,
    created_by BIGINT,
    updated_by BIGINT,
    created_at DATETIME(6),
    updated_at DATETIME(6),
    PRIMARY KEY (rev, id)
);
