-- MySQL/MariaDB: optional explicit schema setup for installations without
-- Hibernate ddl-auto=update. No existing company small truck records are copied.
CREATE TABLE IF NOT EXISTS temporary_company_small_trucks (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    date DATE NOT NULL,
    truck_id BIGINT NOT NULL,
    total_destination TEXT NOT NULL,
    total_km DOUBLE,
    measurement VARCHAR(255),
    litre_quantity DOUBLE,
    total_oils_change DOUBLE NOT NULL,
    note TEXT,
    status VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    company_small_truck_id BIGINT,
    created_by BIGINT,
    updated_by BIGINT,
    created_at DATETIME(6) NOT NULL,
    updated_at DATETIME(6),
    UNIQUE KEY uk_temporary_company_small_truck_company (company_small_truck_id),
    CONSTRAINT fk_temporary_company_small_truck_company FOREIGN KEY (company_small_truck_id) REFERENCES company_small_trucks(id),
    CONSTRAINT fk_temporary_company_small_truck FOREIGN KEY (truck_id) REFERENCES trucks(id),
    CONSTRAINT fk_temporary_company_small_truck_creator FOREIGN KEY (created_by) REFERENCES users(id),
    CONSTRAINT fk_temporary_company_small_truck_updater FOREIGN KEY (updated_by) REFERENCES users(id)
);

CREATE TABLE IF NOT EXISTS temporary_company_small_trucks_aud (
    id BIGINT NOT NULL,
    rev INT NOT NULL,
    revtype TINYINT,
    date DATE,
    truck_id BIGINT,
    total_destination TEXT,
    total_km DOUBLE,
    measurement VARCHAR(255),
    litre_quantity DOUBLE,
    total_oils_change DOUBLE,
    note TEXT,
    status VARCHAR(20),
    company_small_truck_id BIGINT,
    created_by BIGINT,
    updated_by BIGINT,
    created_at DATETIME(6),
    updated_at DATETIME(6),
    PRIMARY KEY (rev, id)
);
