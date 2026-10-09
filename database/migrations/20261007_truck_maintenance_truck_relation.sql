-- MySQL/MariaDB: run before deploying the Truck relationship change.
-- Rerunnable after resolving unmatched records. No trucks are created automatically.
DELIMITER $$
DROP PROCEDURE IF EXISTS migrate_maintenance_trucks$$
CREATE PROCEDURE migrate_maintenance_trucks()
BEGIN
    IF NOT EXISTS (SELECT 1 FROM information_schema.columns
        WHERE table_schema=DATABASE() AND table_name='truck_maintenance' AND column_name='truck_id') THEN
        ALTER TABLE truck_maintenance ADD COLUMN truck_id BIGINT NULL;
    END IF;
    IF EXISTS (SELECT 1 FROM information_schema.columns
        WHERE table_schema=DATABASE() AND table_name='truck_maintenance' AND column_name='license_plate') THEN
        UPDATE truck_maintenance m
        JOIN (SELECT TRIM(license_plate) AS plate, MIN(id) AS id
              FROM trucks GROUP BY TRIM(license_plate) HAVING COUNT(*)=1) t
          ON TRIM(m.license_plate)=t.plate
        SET m.truck_id=t.id WHERE m.truck_id IS NULL;
    END IF;
    IF EXISTS (SELECT 1 FROM truck_maintenance m LEFT JOIN trucks t ON t.id=m.truck_id
               WHERE t.id IS NULL) THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT=
          'Maintenance has unmatched trucks. Resolve truck_id using existing trucks and rerun; legacy plates have been preserved.';
    END IF;
    ALTER TABLE truck_maintenance MODIFY COLUMN truck_id BIGINT NOT NULL;
    IF NOT EXISTS (SELECT 1 FROM information_schema.table_constraints
        WHERE constraint_schema=DATABASE() AND table_name='truck_maintenance' AND constraint_name='fk_maintenance_truck') THEN
        ALTER TABLE truck_maintenance ADD CONSTRAINT fk_maintenance_truck
            FOREIGN KEY (truck_id) REFERENCES trucks(id) ON DELETE RESTRICT;
    END IF;
    IF EXISTS (SELECT 1 FROM information_schema.columns
        WHERE table_schema=DATABASE() AND table_name='truck_maintenance' AND column_name='license_plate') THEN
        ALTER TABLE truck_maintenance DROP COLUMN license_plate;
    END IF;
END$$
CALL migrate_maintenance_trucks()$$
DROP PROCEDURE migrate_maintenance_trucks$$
DELIMITER ;
