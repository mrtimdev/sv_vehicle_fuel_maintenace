-- Run once on existing MySQL/MariaDB installations before deploying.
ALTER TABLE telegram_settings ADD COLUMN notification_type VARCHAR(30) NOT NULL DEFAULT 'GENERAL';
CREATE TABLE truck_maintenance (
 id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
 version BIGINT,
 request_date DATE NOT NULL,
 license_plate VARCHAR(255) NOT NULL,
 model VARCHAR(255), vehicle_year INT, department VARCHAR(255),
 interval_km DECIMAL(16,3) NOT NULL,
 current_km DECIMAL(16,3) NOT NULL,
 last_change_date DATE,
 last_change_km DECIMAL(16,3) NOT NULL,
 next_range DECIMAL(16,3) NOT NULL,
 status VARCHAR(20) NOT NULL DEFAULT 'CLOSED',
 opening_reason VARCHAR(1000), opened_date DATE, opened_by VARCHAR(255),
 telegram_setting_id BIGINT, telegram_chat_id VARCHAR(255), telegram_message_id INT,
 INDEX idx_truck_maintenance_status (status), INDEX idx_truck_maintenance_plate (license_plate)
);
