-- MySQL/MariaDB: run once before deploying optional truck model/year.
CREATE TABLE truck_models (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    name VARCHAR(100) NOT NULL UNIQUE
);
INSERT INTO truck_models(name) VALUES ('MISUBISHI FUSO'),('HYUNDAI'),('HINO'),('HINO-PROFIA');
ALTER TABLE trucks
    ADD COLUMN model_id BIGINT NULL,
    ADD COLUMN vehicle_year INT NULL,
    ADD CONSTRAINT fk_trucks_model FOREIGN KEY(model_id) REFERENCES truck_models(id) ON DELETE RESTRICT;
-- Truck is audited with Envers. Earlier revisions keep unknown optional metadata.
ALTER TABLE trucks_aud ADD COLUMN model_id BIGINT NULL, ADD COLUMN vehicle_year INT NULL;
