-- MySQL/MariaDB: run once before starting the updated application when
-- fuel_loans already exists. Fresh databases are created by Hibernate.
ALTER TABLE fuel_loans
    ADD COLUMN balance DECIMAL(12, 2) NULL,
    ADD COLUMN status VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    ADD COLUMN version BIGINT NOT NULL DEFAULT 0;

UPDATE fuel_loans SET balance = quantity;

-- Preserve historical quantities as the initial outstanding balance.
ALTER TABLE fuel_loans_aud
    ADD COLUMN balance DECIMAL(12, 2) NULL,
    ADD COLUMN status VARCHAR(20) NULL;

UPDATE fuel_loans_aud SET balance = quantity, status = 'PENDING';
