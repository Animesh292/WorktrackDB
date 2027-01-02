-- ============================================================
-- V11__work_item_board_position.sql
-- The order in which people arranged the work items of a project on the board and in the plan.
--
-- Only adds one column with a default, in one statement, so it changes nothing if it fails. Existing items keep 0 and
-- are shown in the order of their numbers, as before. The first time somebody moves a card, the application gives the
-- items of that project their own positions.
-- ============================================================

ALTER TABLE work_items
    ADD COLUMN board_position BIGINT NOT NULL DEFAULT 0;
