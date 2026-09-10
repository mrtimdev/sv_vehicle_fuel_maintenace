-- MySQL/MariaDB: run once, before starting the updated application, if fuel_loans
-- already exists with license_plate. Fresh databases need no migration.
-- Back up first. The application must be stopped while this script runs.
-- Unmatched current or historical plates must be reconciled before proceeding.
DELIMITER //
CREATE PROCEDURE migrate_fuel_loans_to_truck()
BEGIN
    IF EXISTS (
        SELECT 1 FROM fuel_loans f LEFT JOIN trucks t ON t.license_plate = TRIM(f.license_plate)
        WHERE t.id IS NULL
    ) THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Fuel loans contain unknown plates; reconcile them with trucks first';
    END IF;
    IF EXISTS (
        SELECT 1 FROM fuel_loans_aud f LEFT JOIN trucks t ON t.license_plate = TRIM(f.license_plate)
        WHERE f.license_plate IS NOT NULL AND t.id IS NULL
    ) THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Fuel loan audit history contains unknown plates; reconcile before migrating';
    END IF;
    ALTER TABLE fuel_loans ADD COLUMN truck_id BIGINT NULL;
    ALTER TABLE fuel_loans_aud ADD COLUMN truck_id BIGINT NULL;
    UPDATE fuel_loans f JOIN trucks t ON t.license_plate = TRIM(f.license_plate)
        SET f.truck_id = t.id;
    UPDATE fuel_loans_aud f JOIN trucks t ON t.license_plate = TRIM(f.license_plate)
        SET f.truck_id = t.id;
    ALTER TABLE fuel_loans MODIFY COLUMN truck_id BIGINT NOT NULL,
        ADD CONSTRAINT fk_fuel_loans_truck FOREIGN KEY (truck_id) REFERENCES trucks(id),
        DROP COLUMN license_plate;
    -- Retain the original audit snapshot, but allow future revisions without it.
    ALTER TABLE fuel_loans_aud MODIFY COLUMN license_plate VARCHAR(100) NULL;
END//
DELIMITER ;
CALL migrate_fuel_loans_to_truck();
DROP PROCEDURE migrate_fuel_loans_to_truck;
