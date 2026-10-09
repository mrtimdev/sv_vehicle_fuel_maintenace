-- Apply after 20261008_truck_maintenance_duplicate_setting.sql.
ALTER TABLE application_settings ADD COLUMN truck_maintenance_duplicate_fields VARCHAR(255) NOT NULL DEFAULT 'REQUEST_DATE,TRUCK,DEPARTMENT,INTERVAL_KM,CURRENT_KM,LAST_CHANGE_DATE,LAST_CHANGE_KM,NEXT_RANGE,MAINTENANCE_TYPE';
UPDATE application_settings SET check_truck_maintenance_duplicates=TRUE;
