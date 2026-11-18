-- For installations without Hibernate schema updates, run before deployment.
CREATE TABLE driver_app_blocking (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    version BIGINT,
    truck_id BIGINT NOT NULL,
    date DATE NOT NULL,
    reason VARCHAR(1000) NOT NULL,
    driver_app_status VARCHAR(20) NOT NULL DEFAULT 'BLOCKED',
    created_at DATETIME(6) NOT NULL,
    updated_at DATETIME(6) NOT NULL,
    CONSTRAINT uq_driver_app_truck UNIQUE (truck_id),
    CONSTRAINT fk_driver_app_truck FOREIGN KEY (truck_id) REFERENCES trucks(id)
);
CREATE TABLE driver_app_status_history (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    blocking_id BIGINT NOT NULL,
    from_status VARCHAR(20),
    to_status VARCHAR(20) NOT NULL,
    reason VARCHAR(1000) NOT NULL,
    changed_by VARCHAR(255) NOT NULL,
    changed_at DATETIME(6) NOT NULL,
    INDEX idx_driver_app_history (blocking_id, id),
    CONSTRAINT fk_driver_app_history FOREIGN KEY (blocking_id) REFERENCES driver_app_blocking(id)
);
