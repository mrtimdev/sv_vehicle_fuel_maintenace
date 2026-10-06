-- MySQL/MariaDB: apply after 20261005_fuel_shift_control.sql, with the application stopped.
-- Safe to rerun. Existing users, readings, assignments and open shifts are preserved.
-- Startup seeds cabinet leases; explicit admin setup controls cabinet access.
SET @fuel_shift_ddl = IF(
    EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='users' AND COLUMN_NAME='fuel_shift_photos_allowed'),
    'SELECT 1', 'ALTER TABLE users ADD COLUMN fuel_shift_photos_allowed BOOLEAN NOT NULL DEFAULT FALSE'
);
PREPARE fuel_shift_stmt FROM @fuel_shift_ddl;
EXECUTE fuel_shift_stmt;
DEALLOCATE PREPARE fuel_shift_stmt;
SET @fuel_shift_ddl = IF(
    EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='users_aud' AND COLUMN_NAME='fuel_shift_photos_allowed'),
    'SELECT 1', 'ALTER TABLE users_aud ADD COLUMN fuel_shift_photos_allowed BOOLEAN NULL'
);
PREPARE fuel_shift_stmt FROM @fuel_shift_ddl;
EXECUTE fuel_shift_stmt;
DEALLOCATE PREPARE fuel_shift_stmt;
SET @fuel_shift_ddl = IF(
    EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='fuel_shift_stations' AND COLUMN_NAME='cabinet_assignments_initialized'),
    'SELECT 1', 'ALTER TABLE fuel_shift_stations ADD COLUMN cabinet_assignments_initialized BOOLEAN NOT NULL DEFAULT FALSE'
);
PREPARE fuel_shift_stmt FROM @fuel_shift_ddl;
EXECUTE fuel_shift_stmt;
DEALLOCATE PREPARE fuel_shift_stmt;
SET @fuel_shift_ddl = IF(
    EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='fuel_shift_meters' AND COLUMN_NAME='opening_photo_key'),
    'SELECT 1', 'ALTER TABLE fuel_shift_meters ADD COLUMN opening_photo_key VARCHAR(36) NULL'
);
PREPARE fuel_shift_stmt FROM @fuel_shift_ddl;
EXECUTE fuel_shift_stmt;
DEALLOCATE PREPARE fuel_shift_stmt;
SET @fuel_shift_ddl = IF(
    EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='fuel_shift_meters' AND COLUMN_NAME='opening_photo_name'),
    'SELECT 1', 'ALTER TABLE fuel_shift_meters ADD COLUMN opening_photo_name VARCHAR(255) NULL'
);
PREPARE fuel_shift_stmt FROM @fuel_shift_ddl;
EXECUTE fuel_shift_stmt;
DEALLOCATE PREPARE fuel_shift_stmt;
SET @fuel_shift_ddl = IF(
    EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='fuel_shift_meters' AND COLUMN_NAME='closing_photo_key'),
    'SELECT 1', 'ALTER TABLE fuel_shift_meters ADD COLUMN closing_photo_key VARCHAR(36) NULL'
);
PREPARE fuel_shift_stmt FROM @fuel_shift_ddl;
EXECUTE fuel_shift_stmt;
DEALLOCATE PREPARE fuel_shift_stmt;
SET @fuel_shift_ddl = IF(
    EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='fuel_shift_meters' AND COLUMN_NAME='closing_photo_name'),
    'SELECT 1', 'ALTER TABLE fuel_shift_meters ADD COLUMN closing_photo_name VARCHAR(255) NULL'
);
PREPARE fuel_shift_stmt FROM @fuel_shift_ddl;
EXECUTE fuel_shift_stmt;
DEALLOCATE PREPARE fuel_shift_stmt;
SET @fuel_shift_ddl = IF(
    EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='fuel_shift_meters' AND COLUMN_NAME='previous_shift_no'),
    'SELECT 1', 'ALTER TABLE fuel_shift_meters ADD COLUMN previous_shift_no VARCHAR(255) NULL'
);
PREPARE fuel_shift_stmt FROM @fuel_shift_ddl;
EXECUTE fuel_shift_stmt;
DEALLOCATE PREPARE fuel_shift_stmt;
SET @fuel_shift_ddl = IF(
    EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='fuel_shift_meters_aud' AND COLUMN_NAME='opening_photo_key'),
    'SELECT 1', 'ALTER TABLE fuel_shift_meters_aud ADD COLUMN opening_photo_key VARCHAR(36) NULL'
);
PREPARE fuel_shift_stmt FROM @fuel_shift_ddl;
EXECUTE fuel_shift_stmt;
DEALLOCATE PREPARE fuel_shift_stmt;
SET @fuel_shift_ddl = IF(
    EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='fuel_shift_meters_aud' AND COLUMN_NAME='opening_photo_name'),
    'SELECT 1', 'ALTER TABLE fuel_shift_meters_aud ADD COLUMN opening_photo_name VARCHAR(255) NULL'
);
PREPARE fuel_shift_stmt FROM @fuel_shift_ddl;
EXECUTE fuel_shift_stmt;
DEALLOCATE PREPARE fuel_shift_stmt;
SET @fuel_shift_ddl = IF(
    EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='fuel_shift_meters_aud' AND COLUMN_NAME='closing_photo_key'),
    'SELECT 1', 'ALTER TABLE fuel_shift_meters_aud ADD COLUMN closing_photo_key VARCHAR(36) NULL'
);
PREPARE fuel_shift_stmt FROM @fuel_shift_ddl;
EXECUTE fuel_shift_stmt;
DEALLOCATE PREPARE fuel_shift_stmt;
SET @fuel_shift_ddl = IF(
    EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='fuel_shift_meters_aud' AND COLUMN_NAME='closing_photo_name'),
    'SELECT 1', 'ALTER TABLE fuel_shift_meters_aud ADD COLUMN closing_photo_name VARCHAR(255) NULL'
);
PREPARE fuel_shift_stmt FROM @fuel_shift_ddl;
EXECUTE fuel_shift_stmt;
DEALLOCATE PREPARE fuel_shift_stmt;
SET @fuel_shift_ddl = IF(
    EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='fuel_shift_meters_aud' AND COLUMN_NAME='previous_shift_no'),
    'SELECT 1', 'ALTER TABLE fuel_shift_meters_aud ADD COLUMN previous_shift_no VARCHAR(255) NULL'
);
PREPARE fuel_shift_stmt FROM @fuel_shift_ddl;
EXECUTE fuel_shift_stmt;
DEALLOCATE PREPARE fuel_shift_stmt;
CREATE TABLE IF NOT EXISTS user_fuel_cabinets (
    user_id BIGINT NOT NULL,
    cabinet_no INT NOT NULL,
    PRIMARY KEY (user_id,cabinet_no),
    CONSTRAINT fk_user_fuel_cabinets_user FOREIGN KEY (user_id) REFERENCES users(id)
);
CREATE TABLE IF NOT EXISTS user_fuel_cabinets_aud (
    rev INT NOT NULL, user_id BIGINT NOT NULL, cabinet_no INT NOT NULL, revtype TINYINT,
    PRIMARY KEY (rev,user_id,cabinet_no)
);
CREATE TABLE IF NOT EXISTS fuel_shift_cabinet_leases (
    cabinet_no INT NOT NULL PRIMARY KEY,
    active_shift_id BIGINT NULL,
    CONSTRAINT fk_cabinet_lease_shift FOREIGN KEY (active_shift_id) REFERENCES fuel_shifts(id)
);
