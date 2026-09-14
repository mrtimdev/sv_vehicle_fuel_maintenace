-- MySQL/MariaDB: apply once when Hibernate schema updates are disabled.
-- Adds delivery-order metadata; attachments are stored under file.upload-dir/delivery-orders.

ALTER TABLE company_trucks
    ADD COLUMN do_number VARCHAR(100),
    ADD COLUMN do_attachment_key VARCHAR(36),
    ADD COLUMN do_attachment_name VARCHAR(255),
    ADD COLUMN do_attachment_size BIGINT,
    ADD COLUMN do_updated_at DATETIME(6),
    ADD COLUMN do_updated_by VARCHAR(255);

ALTER TABLE company_trucks_aud
    ADD COLUMN do_number VARCHAR(100),
    ADD COLUMN do_attachment_key VARCHAR(36),
    ADD COLUMN do_attachment_name VARCHAR(255),
    ADD COLUMN do_attachment_size BIGINT,
    ADD COLUMN do_updated_at DATETIME(6),
    ADD COLUMN do_updated_by VARCHAR(255);

ALTER TABLE company_small_trucks
    ADD COLUMN do_number VARCHAR(100),
    ADD COLUMN do_attachment_key VARCHAR(36),
    ADD COLUMN do_attachment_name VARCHAR(255),
    ADD COLUMN do_attachment_size BIGINT,
    ADD COLUMN do_updated_at DATETIME(6),
    ADD COLUMN do_updated_by VARCHAR(255);

ALTER TABLE company_small_trucks_aud
    ADD COLUMN do_number VARCHAR(100),
    ADD COLUMN do_attachment_key VARCHAR(36),
    ADD COLUMN do_attachment_name VARCHAR(255),
    ADD COLUMN do_attachment_size BIGINT,
    ADD COLUMN do_updated_at DATETIME(6),
    ADD COLUMN do_updated_by VARCHAR(255);
