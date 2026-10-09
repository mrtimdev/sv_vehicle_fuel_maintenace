-- Apply before deploying the active-history duplicate policy.
-- Historical/inactive entries may share their original business data.
-- The unique index on active history (truck,type) remains the current-record safeguard.
-- Find both explicitly named and Hibernate-generated unique indexes on duplicate_key.
SET @drop_duplicate_indexes = (
    SELECT GROUP_CONCAT(CONCAT('DROP INDEX `', REPLACE(index_name,'`','``'), '`') SEPARATOR ', ')
    FROM (
        SELECT index_name
        FROM information_schema.statistics
        WHERE table_schema=DATABASE() AND table_name='truck_maintenance'
          AND non_unique=0 AND index_name<>'PRIMARY'
        GROUP BY index_name
        HAVING COUNT(*)=1 AND MIN(column_name)='duplicate_key'
    ) duplicate_indexes
);
SET @duplicate_index_sql = IF(@drop_duplicate_indexes IS NULL,
    'SELECT 1', CONCAT('ALTER TABLE truck_maintenance ', @drop_duplicate_indexes));
PREPARE duplicate_index_stmt FROM @duplicate_index_sql;
EXECUTE duplicate_index_stmt;
DEALLOCATE PREPARE duplicate_index_stmt;
