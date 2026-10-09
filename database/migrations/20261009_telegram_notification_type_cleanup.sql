-- Run on the application database. Converts old ENUM storage to VARCHAR first.
ALTER TABLE telegram_settings
    MODIFY COLUMN notification_type VARCHAR(30) NULL DEFAULT 'GENERAL';
UPDATE telegram_settings SET notification_type='GENERAL'
    WHERE notification_type IS NULL OR TRIM(notification_type)='';
UPDATE telegram_settings SET notification_type='TRUCK_MAINTENANCE'
    WHERE UPPER(TRIM(notification_type))='FATS_CHANGE';
UPDATE telegram_settings SET notification_type=UPPER(TRIM(notification_type))
    WHERE UPPER(TRIM(notification_type)) IN ('GENERAL','TRUCK_MAINTENANCE');
ALTER TABLE telegram_settings
    MODIFY COLUMN notification_type VARCHAR(30) NOT NULL DEFAULT 'GENERAL';
-- Review any remaining unsupported values without exposing bot tokens.
SELECT id, notification_type FROM telegram_settings
    WHERE notification_type NOT IN ('GENERAL','TRUCK_MAINTENANCE');
