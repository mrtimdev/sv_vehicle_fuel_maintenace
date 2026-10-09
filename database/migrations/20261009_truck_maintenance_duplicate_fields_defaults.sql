-- Initialize all nine duplicate-field checkboxes as selected for existing settings.
-- Apply after both truck maintenance duplicate setting/fields migrations.
UPDATE application_settings
SET check_truck_maintenance_duplicates=TRUE,
    truck_maintenance_duplicate_fields='REQUEST_DATE,TRUCK,DEPARTMENT,INTERVAL_KM,CURRENT_KM,LAST_CHANGE_DATE,LAST_CHANGE_KM,NEXT_RANGE,MAINTENANCE_TYPE';
