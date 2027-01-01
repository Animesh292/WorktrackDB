-- ============================================================
-- V9__one_pending_registration_per_email.sql
-- At most one Pending registration per email, also under concurrent requests.
--
-- pending_email is NULL for Approved and Rejected rows. A unique index accepts any number of NULLs,
-- so rejected registrations stay as history and the applicant can register again.
--
-- This fails, changing nothing, if duplicate Pending rows already exist. Check first:
--   SELECT work_email, COUNT(*) FROM registration
--   WHERE application_status = 'Pending' GROUP BY work_email HAVING COUNT(*) > 1;
-- ============================================================

ALTER TABLE registration
    ADD COLUMN pending_email VARCHAR(255)
        GENERATED ALWAYS AS (CASE WHEN application_status = 'Pending' THEN work_email ELSE NULL END),
    ADD CONSTRAINT uq_registration_pending_email UNIQUE (pending_email);
