-- Apply after the previous Fuel Shift migrations, with the application stopped.
-- Rerunnable: retain cabinet numbers, assignments, shifts, images and names.
CREATE TABLE IF NOT EXISTS fuel_cabinets (
    id INT NOT NULL PRIMARY KEY,
    name VARCHAR(120) NOT NULL UNIQUE,
    image_key VARCHAR(36) NULL,
    image_name VARCHAR(255) NULL
);
CREATE TABLE IF NOT EXISTS fuel_cabinets_aud (
    id INT NOT NULL, rev INT NOT NULL, revtype TINYINT,
    name VARCHAR(120), image_key VARCHAR(36), image_name VARCHAR(255),
    PRIMARY KEY(rev,id)
);
INSERT INTO fuel_cabinets (id,name) SELECT 1,'Cabinet 1' WHERE NOT EXISTS (SELECT 1 FROM fuel_cabinets WHERE id=1);
INSERT INTO fuel_cabinets (id,name) SELECT 2,'Cabinet 2' WHERE NOT EXISTS (SELECT 1 FROM fuel_cabinets WHERE id=2);
INSERT INTO fuel_cabinets (id,name)
SELECT legacy.cabinet_no,CONCAT('Cabinet ',legacy.cabinet_no)
FROM (SELECT cabinet_no FROM user_fuel_cabinets UNION SELECT cabinet_no FROM fuel_shift_meters) legacy
WHERE NOT EXISTS (SELECT 1 FROM fuel_cabinets c WHERE c.id=legacy.cabinet_no);
SET @fuel_shift_ddl = IF(
    EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='fuel_shift_meters' AND COLUMN_NAME='cabinet_name'),
    'SELECT 1','ALTER TABLE fuel_shift_meters ADD COLUMN cabinet_name VARCHAR(120) NULL'
);
PREPARE fuel_shift_stmt FROM @fuel_shift_ddl;
EXECUTE fuel_shift_stmt;
DEALLOCATE PREPARE fuel_shift_stmt;
SET @fuel_shift_ddl = IF(
    EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='fuel_shift_meters_aud' AND COLUMN_NAME='cabinet_name'),
    'SELECT 1','ALTER TABLE fuel_shift_meters_aud ADD COLUMN cabinet_name VARCHAR(120) NULL'
);
PREPARE fuel_shift_stmt FROM @fuel_shift_ddl;
EXECUTE fuel_shift_stmt;
DEALLOCATE PREPARE fuel_shift_stmt;
