-- Apply with application writes stopped; requires MySQL 8+ / MariaDB with window functions.
CREATE TABLE truck_maintenance_history (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    truck_maintenance_id BIGINT NOT NULL,
    truck_id BIGINT NOT NULL,
    maintenance_type VARCHAR(30) NOT NULL,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    active_truck_id BIGINT GENERATED ALWAYS AS (CASE WHEN active THEN truck_id ELSE NULL END) STORED,
    CONSTRAINT fk_history_maintenance FOREIGN KEY (truck_maintenance_id) REFERENCES truck_maintenance(id),
    CONSTRAINT fk_history_truck FOREIGN KEY (truck_id) REFERENCES trucks(id),
    CONSTRAINT uq_maintenance_history_record UNIQUE (truck_maintenance_id),
    CONSTRAINT uq_maintenance_history_active_type UNIQUE (active_truck_id,maintenance_type)
);
-- Retain all existing records as history. Only the latest Closed request per truck/type is current.
-- Opened records are inactive. Request date, then ID, determine the latest Closed request.
INSERT INTO truck_maintenance_history (truck_maintenance_id,truck_id,maintenance_type,active)
SELECT id,truck_id,maintenance_type,(status='CLOSED' AND position_in_status=1)
FROM (
    SELECT id,truck_id,maintenance_type,status,
           ROW_NUMBER() OVER (PARTITION BY truck_id,maintenance_type,status ORDER BY request_date DESC,id DESC) AS position_in_status
    FROM truck_maintenance
) ranked;
