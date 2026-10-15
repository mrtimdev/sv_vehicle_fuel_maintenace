-- MySQL/MariaDB: run once with the application stopped.
ALTER TABLE company_trucks
    ADD COLUMN clear_status VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    ADD COLUMN cleared_by BIGINT NULL,
    ADD COLUMN cleared_at DATETIME(6) NULL,
    ADD CONSTRAINT fk_company_trucks_cleared_by FOREIGN KEY (cleared_by) REFERENCES users(id);
ALTER TABLE company_trucks_aud
    ADD COLUMN clear_status VARCHAR(20) NULL,
    ADD COLUMN cleared_by BIGINT NULL,
    ADD COLUMN cleared_at DATETIME(6) NULL;

ALTER TABLE company_small_trucks
    ADD COLUMN clear_status VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    ADD COLUMN cleared_by BIGINT NULL,
    ADD COLUMN cleared_at DATETIME(6) NULL,
    ADD CONSTRAINT fk_company_small_trucks_cleared_by FOREIGN KEY (cleared_by) REFERENCES users(id);
ALTER TABLE company_small_trucks_aud
    ADD COLUMN clear_status VARCHAR(20) NULL,
    ADD COLUMN cleared_by BIGINT NULL,
    ADD COLUMN cleared_at DATETIME(6) NULL;

