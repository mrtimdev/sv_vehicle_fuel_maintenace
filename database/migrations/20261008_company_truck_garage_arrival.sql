-- Garage arrival belongs to the specific company user record that was notified.
-- Existing history timestamps cannot reliably identify a particular company row;
-- retain them as notification history and leave new company fields NULL.
ALTER TABLE company_trucks ADD COLUMN garage_arrived_at DATETIME NULL;
ALTER TABLE company_small_trucks ADD COLUMN garage_arrived_at DATETIME NULL;
ALTER TABLE company_trucks_aud ADD COLUMN garage_arrived_at DATETIME NULL;
ALTER TABLE company_small_trucks_aud ADD COLUMN garage_arrived_at DATETIME NULL;
