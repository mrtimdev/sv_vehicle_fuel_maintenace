-- Apply with application writes stopped, before deploying the User relationship.
-- Preserve every legacy username, including names that no longer match a user.
CREATE TABLE truck_maintenance_opened_by_archive AS
SELECT id AS maintenance_id, opened_by AS legacy_username
FROM truck_maintenance WHERE opened_by IS NOT NULL;

ALTER TABLE truck_maintenance ADD COLUMN opened_by_id BIGINT NULL;
UPDATE truck_maintenance m JOIN users u ON u.username = m.opened_by
SET m.opened_by_id = u.id;
ALTER TABLE truck_maintenance
    ADD CONSTRAINT fk_maintenance_opened_by FOREIGN KEY (opened_by_id) REFERENCES users(id);
ALTER TABLE truck_maintenance DROP COLUMN opened_by;
