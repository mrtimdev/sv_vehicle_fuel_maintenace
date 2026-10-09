-- Existing installations that stored the original module name.
-- Widen a native ENUM as well as VARCHAR before updating the value.
ALTER TABLE telegram_settings
    MODIFY COLUMN notification_type VARCHAR(30) NOT NULL DEFAULT 'GENERAL';
UPDATE telegram_settings
    SET notification_type = 'TRUCK_MAINTENANCE'
    WHERE notification_type = 'FATS_CHANGE';
