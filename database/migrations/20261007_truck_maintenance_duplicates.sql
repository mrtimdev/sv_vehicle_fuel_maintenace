-- MySQL 8+/MariaDB with window-function support. Run after the truck relationship migration.
-- Existing duplicate data is archived before cleanup. Opened records take precedence.
DELIMITER $$
DROP PROCEDURE IF EXISTS deduplicate_truck_maintenance$$
CREATE PROCEDURE deduplicate_truck_maintenance()
BEGIN
    DECLARE EXIT HANDLER FOR SQLEXCEPTION BEGIN ROLLBACK; RESIGNAL; END;
    IF NOT EXISTS (SELECT 1 FROM information_schema.columns
        WHERE table_schema=DATABASE() AND table_name='truck_maintenance' AND column_name='duplicate_key') THEN
        ALTER TABLE truck_maintenance ADD COLUMN duplicate_key VARCHAR(64) NULL;
    END IF;
    UPDATE truck_maintenance SET duplicate_key=LOWER(SHA2(CONCAT(
        HEX(DATE_FORMAT(request_date,'%Y-%m-%d')),'|',
        HEX(CAST(truck_id AS CHAR)),'|',HEX(TRIM(COALESCE(department,''))),'|',
        HEX(CAST(interval_km AS CHAR)),'|',HEX(CAST(current_km AS CHAR)),'|',
        HEX(COALESCE(DATE_FORMAT(last_change_date,'%Y-%m-%d'),'')),'|',
        HEX(CAST(last_change_km AS CHAR)),'|',HEX(CAST(next_range AS CHAR)),'|',
        HEX(maintenance_type)
    ),256));
    -- Copy the columns without active-table uniqueness or foreign-key constraints.
    CREATE TABLE IF NOT EXISTS truck_maintenance_duplicate_archive AS
        SELECT * FROM truck_maintenance WHERE 1=0;
    IF NOT EXISTS (SELECT 1 FROM information_schema.table_constraints WHERE constraint_schema=DATABASE()
        AND table_name='truck_maintenance_duplicate_archive' AND constraint_type='PRIMARY KEY') THEN
        ALTER TABLE truck_maintenance_duplicate_archive ADD PRIMARY KEY(id);
    END IF;
    DROP TEMPORARY TABLE IF EXISTS maintenance_duplicate_ids;
    CREATE TEMPORARY TABLE maintenance_duplicate_ids AS
        SELECT id FROM (
            SELECT id, ROW_NUMBER() OVER (
                PARTITION BY duplicate_key
                ORDER BY CASE WHEN status='OPENED' THEN 0 ELSE 1 END,
                         CASE WHEN status='OPENED' THEN opened_date ELSE NULL END DESC, id ASC
            ) AS duplicate_rank FROM truck_maintenance
        ) ranked WHERE duplicate_rank>1;
    START TRANSACTION;
    INSERT IGNORE INTO truck_maintenance_duplicate_archive
        SELECT m.* FROM truck_maintenance m JOIN maintenance_duplicate_ids d ON d.id=m.id;
    DELETE m FROM truck_maintenance m JOIN maintenance_duplicate_ids d ON d.id=m.id;
    COMMIT;
    DROP TEMPORARY TABLE maintenance_duplicate_ids;
    ALTER TABLE truck_maintenance MODIFY COLUMN duplicate_key VARCHAR(64) NOT NULL;
    IF NOT EXISTS (SELECT 1 FROM information_schema.statistics WHERE table_schema=DATABASE()
        AND table_name='truck_maintenance' AND index_name='uq_maintenance_duplicate_key') THEN
        ALTER TABLE truck_maintenance ADD CONSTRAINT uq_maintenance_duplicate_key UNIQUE(duplicate_key);
    END IF;
END$$
CALL deduplicate_truck_maintenance()$$
DROP PROCEDURE deduplicate_truck_maintenance$$
DELIMITER ;
