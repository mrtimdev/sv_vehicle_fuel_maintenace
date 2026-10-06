-- MySQL/MariaDB: run the full script in one session with the application stopped.
-- Safe to rerun after Hibernate schema creation or a partially completed run.
-- Existing settings, shifts, readings, and station sequence are preserved.
-- Add application_settings.require_fuel_shift only when it is missing.
SET @fuel_shift_ddl = IF(
    EXISTS (SELECT 1 FROM information_schema.COLUMNS
            WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'application_settings' AND COLUMN_NAME = 'require_fuel_shift'),
    'SELECT 1',
    'ALTER TABLE application_settings ADD COLUMN require_fuel_shift BOOLEAN NOT NULL DEFAULT FALSE'
);
PREPARE fuel_shift_stmt FROM @fuel_shift_ddl;
EXECUTE fuel_shift_stmt;
DEALLOCATE PREPARE fuel_shift_stmt;
CREATE TABLE IF NOT EXISTS fuel_shift_stations (
    id BIGINT NOT NULL PRIMARY KEY,
    sequence_number BIGINT NOT NULL DEFAULT 0
);
INSERT INTO fuel_shift_stations (id, sequence_number) VALUES (1, 0)
    ON DUPLICATE KEY UPDATE id = id;
CREATE TABLE IF NOT EXISTS fuel_shifts (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    shift_no VARCHAR(255) NOT NULL UNIQUE,
    active_slot INT NULL UNIQUE,
    operator_id BIGINT NOT NULL,
    status VARCHAR(255) NOT NULL,
    opened_at DATETIME(6) NOT NULL,
    closed_at DATETIME(6), verified_at DATETIME(6),
    closed_by_id BIGINT, verified_by_id BIGINT,
    created_at DATETIME(6) NOT NULL, created_by VARCHAR(255) NOT NULL,
    updated_at DATETIME(6), updated_by VARCHAR(255), previous_shift_no VARCHAR(255),
    cabinet_1_total DECIMAL(19,3), cabinet_2_total DECIMAL(19,3), grand_total DECIMAL(19,3),
    CONSTRAINT fk_fuel_shift_operator FOREIGN KEY (operator_id) REFERENCES users(id),
    CONSTRAINT fk_fuel_shift_closed_by FOREIGN KEY (closed_by_id) REFERENCES users(id),
    CONSTRAINT fk_fuel_shift_verified_by FOREIGN KEY (verified_by_id) REFERENCES users(id)
);
CREATE TABLE IF NOT EXISTS fuel_shift_meters (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY, shift_id BIGINT NOT NULL,
    cabinet_no INT NOT NULL, meter_no INT NOT NULL,
    start_reading DECIMAL(19,3) NOT NULL, current_reading DECIMAL(19,3),
    usage_quantity DECIMAL(19,3), carried_reading DECIMAL(19,3),
    created_at DATETIME(6) NOT NULL, updated_at DATETIME(6),
    UNIQUE (shift_id, cabinet_no, meter_no),
    CONSTRAINT fk_fuel_shift_meter_shift FOREIGN KEY (shift_id) REFERENCES fuel_shifts(id)
);
-- Add company_trucks.fuel_shift_id only when it is missing.
SET @fuel_shift_ddl = IF(
    EXISTS (SELECT 1 FROM information_schema.COLUMNS
            WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'company_trucks' AND COLUMN_NAME = 'fuel_shift_id'),
    'SELECT 1',
    'ALTER TABLE company_trucks ADD COLUMN fuel_shift_id BIGINT NULL'
);
PREPARE fuel_shift_stmt FROM @fuel_shift_ddl;
EXECUTE fuel_shift_stmt;
DEALLOCATE PREPARE fuel_shift_stmt;
-- Add company_small_trucks.fuel_shift_id only when it is missing.
SET @fuel_shift_ddl = IF(
    EXISTS (SELECT 1 FROM information_schema.COLUMNS
            WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'company_small_trucks' AND COLUMN_NAME = 'fuel_shift_id'),
    'SELECT 1',
    'ALTER TABLE company_small_trucks ADD COLUMN fuel_shift_id BIGINT NULL'
);
PREPARE fuel_shift_stmt FROM @fuel_shift_ddl;
EXECUTE fuel_shift_stmt;
DEALLOCATE PREPARE fuel_shift_stmt;
-- Hibernate may have created the same foreign key under another name.
SET @fuel_shift_ddl = IF(
    EXISTS (SELECT 1 FROM information_schema.KEY_COLUMN_USAGE
            WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'company_trucks'
              AND COLUMN_NAME = 'fuel_shift_id' AND REFERENCED_TABLE_SCHEMA = DATABASE()
              AND REFERENCED_TABLE_NAME = 'fuel_shifts' AND REFERENCED_COLUMN_NAME = 'id'),
    'SELECT 1',
    'ALTER TABLE company_trucks ADD CONSTRAINT fk_company_truck_fuel_shift FOREIGN KEY (fuel_shift_id) REFERENCES fuel_shifts(id)'
);
PREPARE fuel_shift_stmt FROM @fuel_shift_ddl;
EXECUTE fuel_shift_stmt;
DEALLOCATE PREPARE fuel_shift_stmt;
-- Hibernate may have created the same foreign key under another name.
SET @fuel_shift_ddl = IF(
    EXISTS (SELECT 1 FROM information_schema.KEY_COLUMN_USAGE
            WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'company_small_trucks'
              AND COLUMN_NAME = 'fuel_shift_id' AND REFERENCED_TABLE_SCHEMA = DATABASE()
              AND REFERENCED_TABLE_NAME = 'fuel_shifts' AND REFERENCED_COLUMN_NAME = 'id'),
    'SELECT 1',
    'ALTER TABLE company_small_trucks ADD CONSTRAINT fk_company_small_truck_fuel_shift FOREIGN KEY (fuel_shift_id) REFERENCES fuel_shifts(id)'
);
PREPARE fuel_shift_stmt FROM @fuel_shift_ddl;
EXECUTE fuel_shift_stmt;
DEALLOCATE PREPARE fuel_shift_stmt;
-- Add company_trucks_aud.fuel_shift_id only when it is missing.
SET @fuel_shift_ddl = IF(
    EXISTS (SELECT 1 FROM information_schema.COLUMNS
            WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'company_trucks_aud' AND COLUMN_NAME = 'fuel_shift_id'),
    'SELECT 1',
    'ALTER TABLE company_trucks_aud ADD COLUMN fuel_shift_id BIGINT NULL'
);
PREPARE fuel_shift_stmt FROM @fuel_shift_ddl;
EXECUTE fuel_shift_stmt;
DEALLOCATE PREPARE fuel_shift_stmt;
-- Add company_small_trucks_aud.fuel_shift_id only when it is missing.
SET @fuel_shift_ddl = IF(
    EXISTS (SELECT 1 FROM information_schema.COLUMNS
            WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'company_small_trucks_aud' AND COLUMN_NAME = 'fuel_shift_id'),
    'SELECT 1',
    'ALTER TABLE company_small_trucks_aud ADD COLUMN fuel_shift_id BIGINT NULL'
);
PREPARE fuel_shift_stmt FROM @fuel_shift_ddl;
EXECUTE fuel_shift_stmt;
DEALLOCATE PREPARE fuel_shift_stmt;
CREATE TABLE IF NOT EXISTS fuel_shifts_aud (
    id BIGINT NOT NULL, rev INT NOT NULL, revtype TINYINT,
    shift_no VARCHAR(255), active_slot INT, operator_id BIGINT, status VARCHAR(255),
    opened_at DATETIME(6), closed_at DATETIME(6), verified_at DATETIME(6),
    closed_by_id BIGINT, verified_by_id BIGINT,
    created_at DATETIME(6), created_by VARCHAR(255), updated_at DATETIME(6),
    updated_by VARCHAR(255), previous_shift_no VARCHAR(255),
    cabinet_1_total DECIMAL(19,3), cabinet_2_total DECIMAL(19,3), grand_total DECIMAL(19,3),
    PRIMARY KEY (rev,id)
);
CREATE TABLE IF NOT EXISTS fuel_shift_meters_aud (
    id BIGINT NOT NULL, rev INT NOT NULL, revtype TINYINT,
    shift_id BIGINT, cabinet_no INT, meter_no INT,
    start_reading DECIMAL(19,3), current_reading DECIMAL(19,3), usage_quantity DECIMAL(19,3), carried_reading DECIMAL(19,3),
    created_at DATETIME(6), updated_at DATETIME(6), PRIMARY KEY (rev,id)
);

-- Repair an earlier schema if the reserved column name was created with quoting.
SET @fuel_shift_ddl = IF(
    EXISTS (SELECT 1 FROM information_schema.COLUMNS
            WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'fuel_shift_meters' AND COLUMN_NAME = 'usage')
    AND NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS
                    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'fuel_shift_meters' AND COLUMN_NAME = 'usage_quantity'),
    'ALTER TABLE fuel_shift_meters CHANGE COLUMN `usage` usage_quantity DECIMAL(19,3) NULL',
    'SELECT 1'
);
PREPARE fuel_shift_stmt FROM @fuel_shift_ddl;
EXECUTE fuel_shift_stmt;
DEALLOCATE PREPARE fuel_shift_stmt;
SET @fuel_shift_ddl = IF(
    EXISTS (SELECT 1 FROM information_schema.COLUMNS
            WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'fuel_shift_meters_aud' AND COLUMN_NAME = 'usage')
    AND NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS
                    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'fuel_shift_meters_aud' AND COLUMN_NAME = 'usage_quantity'),
    'ALTER TABLE fuel_shift_meters_aud CHANGE COLUMN `usage` usage_quantity DECIMAL(19,3) NULL',
    'SELECT 1'
);
PREPARE fuel_shift_stmt FROM @fuel_shift_ddl;
EXECUTE fuel_shift_stmt;
DEALLOCATE PREPARE fuel_shift_stmt;
