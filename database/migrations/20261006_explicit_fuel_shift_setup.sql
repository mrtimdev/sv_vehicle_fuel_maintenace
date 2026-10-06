-- Explicit admin setup is required; automatic legacy cabinet rows grant no access.
-- Apply after the previous Fuel Shift migrations. Safe to rerun.
SET @fuel_shift_ddl = IF(EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='users' AND COLUMN_NAME='fuel_shift_setup_confirmed'), 'SELECT 1', 'ALTER TABLE users ADD COLUMN fuel_shift_setup_confirmed BOOLEAN NOT NULL DEFAULT FALSE');
PREPARE fuel_shift_stmt FROM @fuel_shift_ddl;
EXECUTE fuel_shift_stmt;
DEALLOCATE PREPARE fuel_shift_stmt;
SET @fuel_shift_ddl = IF(EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='users_aud' AND COLUMN_NAME='fuel_shift_setup_confirmed'), 'SELECT 1', 'ALTER TABLE users_aud ADD COLUMN fuel_shift_setup_confirmed BOOLEAN NULL');
PREPARE fuel_shift_stmt FROM @fuel_shift_ddl;
EXECUTE fuel_shift_stmt;
DEALLOCATE PREPARE fuel_shift_stmt;
-- Restore explicit setup only from the existing application audit trail.
-- Keep legacy rows, shift readings, images and cabinet reservations intact.
UPDATE users SET fuel_shift_setup_confirmed=TRUE
WHERE fuel_shift_setup_confirmed=FALSE AND EXISTS (
    SELECT 1 FROM audit_logs a WHERE a.entity_name='UserFuelShiftSetup'
    AND a.entity_id=users.id AND a.action='UPDATE'
);
UPDATE fuel_shift_stations SET cabinet_assignments_initialized=TRUE WHERE id=1;
