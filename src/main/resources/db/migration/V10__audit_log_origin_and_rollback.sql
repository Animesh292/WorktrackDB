-- ============================================================
-- V10__audit_log_origin_and_rollback.sql
-- Where an action came from, and which action a rollback undid.
--
-- Only adds empty columns, so existing entries stay as they are and show no address. One statement, so it changes
-- nothing if it fails.
--
-- workspace_id, dept_id: the department of an entry about a department or a person. Such an entry has project_id 0,
--                        and an entry about a department also entity_id 0.
-- undo_value:            the full previous values, only when old_value holds shortened ones.
-- rollback_of:           the entry that this one undid. Unique, so an action is rolled back at most once.
-- ============================================================

ALTER TABLE activity_logs
    ADD COLUMN ip_address   VARCHAR(45) NULL,
    ADD COLUMN workspace_id INT         NULL,
    ADD COLUMN dept_id      VARCHAR(5)  NULL,
    ADD COLUMN undo_value   MEDIUMTEXT  NULL,
    ADD COLUMN rollback_of  BIGINT      NULL,
    ADD CONSTRAINT uq_activity_rollback_of UNIQUE (rollback_of),
    ADD INDEX idx_activity_department (workspace_id, dept_id);
