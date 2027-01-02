-- ============================================================
-- migration_preflight.sql  (MySQL 8.0, read-only)
--
-- Compares one database with every WorkTrack migration, V1 to V11: tables, columns, indexes, foreign keys,
-- checks and triggers. MySQL keeps the finished part of a failed migration, so a missing flyway_schema_history
-- does not prove that a database is untouched.
--
-- Use a new connection, select the database, and run the whole file:
--   mysql -u <account> -p --table <database> < scripts/migration_preflight.sql > preflight_<database>.txt
--
-- It reads information_schema and the Flyway history only, never business data, inside a READ ONLY transaction.
-- The account needs SELECT and TRIGGER, either global or granted on exactly this database name. Otherwise the
-- verdict is CANNOT CONFIRM. Privileges received through a role or a wildcard grant do not count.
--
-- Names are compared exactly, including letter case: on Linux "WorkTrack" and "worktrack" are two databases.
-- information_schema mixes collations. TABLES.TABLE_SCHEMA is case-sensitive, but DATABASE() and TABLE_SCHEMA and
-- GRANTEE of the privilege views are utf8mb3_general_ci and would treat them as one. Every comparison here
-- therefore converts to utf8mb4 and uses utf8mb4_bin.
--
-- The expected definitions were read from MySQL 8.0 after running V1 to V11 with the known errors of V1-V6 and V8
-- corrected, which equals B8, V9, V10 and V11. MySqlPreflightTest fails if they no longer match the migrations.
-- ============================================================

SET NAMES utf8mb4 COLLATE utf8mb4_bin;
START TRANSACTION READ ONLY;
SET SESSION sql_mode = 'ONLY_FULL_GROUP_BY,STRICT_TRANS_TABLES,NO_ENGINE_SUBSTITUTION';

-- The selected database exactly as the server stores its name. NULL if none is selected, or if it was selected with
-- other upper or lower case (possible on macOS): the queries below would then find nothing and it would look empty.
SET @schema = (SELECT CONVERT(schema_name USING utf8mb4) FROM information_schema.schemata
  WHERE CONVERT(schema_name USING utf8mb4) COLLATE utf8mb4_bin = CONVERT(DATABASE() USING utf8mb4) COLLATE utf8mb4_bin);

-- [migration, kind, table, object, definition]
SET @expected = CAST('[
[1, "TABLE", "department", "", "InnoDB"],
[1, "COLUMN", "department", "budget", "decimal(12,2) NULL"],
[1, "COLUMN", "department", "capacity", "int NULL"],
[1, "COLUMN", "department", "dept_head_employee_id", "bigint NULL"],
[1, "COLUMN", "department", "dept_id", "varchar(5) NOT NULL"],
[1, "COLUMN", "department", "dept_name", "varchar(255) NULL"],
[1, "COLUMN", "department", "status", "varchar(50) NULL"],
[1, "COLUMN", "department", "w_id", "int NOT NULL"],
[1, "INDEX", "department", "fk_dept_head", "(dept_head_employee_id)"],
[1, "INDEX", "department", "fk_dept_workspace", "(w_id)"],
[1, "INDEX", "department", "primary", "UNIQUE (dept_id, w_id)"],
[1, "FOREIGN KEY", "department", "fk_dept_head", "(dept_head_employee_id) -> employee (employee_id) ON DELETE NO ACTION ON UPDATE NO ACTION"],
[1, "FOREIGN KEY", "department", "fk_dept_workspace", "(w_id) -> workspace (w_id) ON DELETE NO ACTION ON UPDATE NO ACTION"],
[1, "TABLE", "emp_workspace", "", "InnoDB"],
[1, "COLUMN", "emp_workspace", "dept_id", "varchar(5) NULL"],
[1, "COLUMN", "emp_workspace", "emp_id", "varchar(50) NOT NULL"],
[1, "COLUMN", "emp_workspace", "work_id", "int NOT NULL"],
[1, "INDEX", "emp_workspace", "idx_emp_workspace_dept", "(dept_id, work_id)"],
[1, "INDEX", "emp_workspace", "idx_emp_workspace_work_id", "(work_id)"],
[1, "INDEX", "emp_workspace", "primary", "UNIQUE (emp_id, work_id)"],
[1, "TABLE", "employee", "", "InnoDB"],
[1, "COLUMN", "employee", "emp_id", "varchar(50) NULL"],
[1, "COLUMN", "employee", "employee_id", "bigint NOT NULL auto_increment"],
[1, "COLUMN", "employee", "employee_status", "varchar(50) NOT NULL"],
[1, "COLUMN", "employee", "reg_id", "int NOT NULL"],
[1, "COLUMN", "employee", "role", "varchar(50) NOT NULL"],
[1, "INDEX", "employee", "emp_id", "UNIQUE (emp_id)"],
[1, "INDEX", "employee", "primary", "UNIQUE (employee_id)"],
[1, "INDEX", "employee", "reg_id", "UNIQUE (reg_id)"],
[1, "TABLE", "login", "", "InnoDB"],
[1, "COLUMN", "login", "employee_id", "bigint NOT NULL"],
[1, "COLUMN", "login", "login_id", "int NOT NULL auto_increment"],
[1, "COLUMN", "login", "must_change_password", "tinyint(1) NOT NULL DEFAULT 1"],
[1, "COLUMN", "login", "password_hash", "varchar(255) NOT NULL"],
[1, "COLUMN", "login", "work_email", "varchar(255) NOT NULL"],
[1, "INDEX", "login", "employee_id", "UNIQUE (employee_id)"],
[1, "INDEX", "login", "primary", "UNIQUE (login_id)"],
[1, "INDEX", "login", "work_email", "UNIQUE (work_email)"],
[1, "FOREIGN KEY", "login", "fk_login_employee", "(employee_id) -> employee (employee_id) ON DELETE NO ACTION ON UPDATE NO ACTION"],
[1, "TABLE", "permanent_super_admin", "", "InnoDB"],
[1, "COLUMN", "permanent_super_admin", "employee_id", "bigint NOT NULL"],
[1, "COLUMN", "permanent_super_admin", "id", "bigint NOT NULL auto_increment"],
[1, "INDEX", "permanent_super_admin", "employee_id", "UNIQUE (employee_id)"],
[1, "INDEX", "permanent_super_admin", "primary", "UNIQUE (id)"],
[1, "FOREIGN KEY", "permanent_super_admin", "fk_psa_employee", "(employee_id) -> employee (employee_id) ON DELETE NO ACTION ON UPDATE NO ACTION"],
[1, "TABLE", "registration", "", "InnoDB"],
[1, "COLUMN", "registration", "application_status", "varchar(50) NULL"],
[1, "COLUMN", "registration", "birthdate", "date NULL"],
[1, "COLUMN", "registration", "department_id", "varchar(5) NOT NULL"],
[1, "COLUMN", "registration", "experience", "float NULL"],
[1, "COLUMN", "registration", "first_name", "varchar(255) NULL"],
[1, "COLUMN", "registration", "last_name", "varchar(255) NULL"],
[1, "COLUMN", "registration", "phn_num", "varchar(50) NULL"],
[1, "COLUMN", "registration", "reg_id", "int NOT NULL auto_increment"],
[1, "COLUMN", "registration", "registration_uuid", "varchar(255) NULL"],
[1, "COLUMN", "registration", "role", "varchar(50) NULL"],
[1, "COLUMN", "registration", "sex", "char(1) NULL"],
[1, "COLUMN", "registration", "work_email", "varchar(255) NULL"],
[1, "COLUMN", "registration", "workspace_id", "int NOT NULL"],
[1, "INDEX", "registration", "idx_registration_email", "(work_email)"],
[1, "INDEX", "registration", "idx_registration_uuid", "(registration_uuid)"],
[1, "INDEX", "registration", "primary", "UNIQUE (reg_id)"],
[1, "TABLE", "workspace", "", "InnoDB"],
[1, "COLUMN", "workspace", "address", "varchar(255) NULL"],
[1, "COLUMN", "workspace", "city", "varchar(255) NULL"],
[1, "COLUMN", "workspace", "country", "varchar(255) NULL"],
[1, "COLUMN", "workspace", "headquarters_name", "varchar(255) NULL"],
[1, "COLUMN", "workspace", "state", "varchar(255) NULL"],
[1, "COLUMN", "workspace", "status", "varchar(50) NULL"],
[1, "COLUMN", "workspace", "w_id", "int NOT NULL auto_increment"],
[1, "COLUMN", "workspace", "workspace_name", "varchar(255) NULL"],
[1, "INDEX", "workspace", "primary", "UNIQUE (w_id)"],
[2, "TABLE", "project", "", "InnoDB"],
[2, "COLUMN", "project", "actual_completion_date", "date NULL"],
[2, "COLUMN", "project", "created_at", "datetime NOT NULL"],
[2, "COLUMN", "project", "created_by_emp_id", "varchar(50) NOT NULL"],
[2, "COLUMN", "project", "dept_id", "varchar(5) NOT NULL"],
[2, "COLUMN", "project", "description", "text NULL"],
[2, "COLUMN", "project", "name", "varchar(255) NOT NULL"],
[2, "COLUMN", "project", "project_id", "bigint NOT NULL auto_increment"],
[2, "COLUMN", "project", "project_key", "varchar(50) NOT NULL"],
[2, "COLUMN", "project", "start_date", "date NULL"],
[2, "COLUMN", "project", "status", "varchar(20) NOT NULL DEFAULT DRAFT"],
[2, "COLUMN", "project", "target_end_date", "date NULL"],
[2, "COLUMN", "project", "updated_at", "datetime NOT NULL"],
[2, "COLUMN", "project", "workspace_id", "int NOT NULL"],
[2, "INDEX", "project", "idx_project_created_by", "(created_by_emp_id)"],
[2, "INDEX", "project", "idx_project_status", "(status)"],
[2, "INDEX", "project", "idx_project_workspace_dept", "(workspace_id, dept_id)"],
[2, "INDEX", "project", "primary", "UNIQUE (project_id)"],
[2, "INDEX", "project", "uq_project_key_workspace_dept", "UNIQUE (project_key, workspace_id, dept_id)"],
[2, "FOREIGN KEY", "project", "fk_project_workspace", "(workspace_id) -> workspace (w_id) ON DELETE NO ACTION ON UPDATE NO ACTION"],
[3, "TABLE", "project_members", "", "InnoDB"],
[3, "COLUMN", "project_members", "added_by_emp_id", "varchar(50) NOT NULL"],
[3, "COLUMN", "project_members", "created_at", "datetime NOT NULL"],
[3, "COLUMN", "project_members", "employee_id", "bigint NOT NULL"],
[3, "COLUMN", "project_members", "id", "bigint NOT NULL auto_increment"],
[3, "COLUMN", "project_members", "project_id", "bigint NOT NULL"],
[3, "COLUMN", "project_members", "role", "varchar(30) NOT NULL"],
[3, "COLUMN", "project_members", "status", "varchar(20) NOT NULL DEFAULT ACTIVE"],
[3, "COLUMN", "project_members", "updated_at", "datetime NOT NULL"],
[3, "INDEX", "project_members", "idx_project_member_employee", "(employee_id)"],
[3, "INDEX", "project_members", "idx_project_member_project", "(project_id)"],
[3, "INDEX", "project_members", "idx_project_member_status", "(status)"],
[3, "INDEX", "project_members", "primary", "UNIQUE (id)"],
[3, "INDEX", "project_members", "uq_project_employee", "UNIQUE (project_id, employee_id)"],
[3, "FOREIGN KEY", "project_members", "fk_project_member_employee", "(employee_id) -> employee (employee_id) ON DELETE NO ACTION ON UPDATE NO ACTION"],
[3, "FOREIGN KEY", "project_members", "fk_project_member_project", "(project_id) -> project (project_id) ON DELETE CASCADE ON UPDATE NO ACTION"],
[4, "TABLE", "work_items", "", "InnoDB"],
[4, "COLUMN", "work_items", "acceptance_criteria", "text NULL"],
[4, "COLUMN", "work_items", "assignee_id", "bigint NULL"],
[4, "COLUMN", "work_items", "created_at", "datetime NOT NULL"],
[4, "COLUMN", "work_items", "description", "text NULL"],
[4, "COLUMN", "work_items", "due_date", "date NULL"],
[4, "COLUMN", "work_items", "estimation_points", "int NULL"],
[4, "COLUMN", "work_items", "id", "bigint NOT NULL auto_increment"],
[4, "COLUMN", "work_items", "item_key", "varchar(60) NOT NULL"],
[4, "COLUMN", "work_items", "item_number", "int NOT NULL"],
[4, "COLUMN", "work_items", "parent_id", "bigint NULL"],
[4, "COLUMN", "work_items", "priority", "varchar(30) NOT NULL DEFAULT MEDIUM"],
[4, "COLUMN", "work_items", "project_id", "bigint NOT NULL"],
[4, "COLUMN", "work_items", "reporter_emp_id", "varchar(50) NOT NULL"],
[4, "COLUMN", "work_items", "sprint_id", "bigint NULL"],
[4, "COLUMN", "work_items", "start_date", "date NULL"],
[4, "COLUMN", "work_items", "status", "varchar(30) NOT NULL DEFAULT BACKLOG"],
[4, "COLUMN", "work_items", "title", "varchar(255) NOT NULL"],
[4, "COLUMN", "work_items", "type", "varchar(30) NOT NULL"],
[4, "COLUMN", "work_items", "updated_at", "datetime NOT NULL"],
[4, "INDEX", "work_items", "idx_work_items_assignee", "(assignee_id)"],
[4, "INDEX", "work_items", "idx_work_items_parent", "(parent_id)"],
[4, "INDEX", "work_items", "idx_work_items_priority", "(priority)"],
[4, "INDEX", "work_items", "idx_work_items_project", "(project_id)"],
[4, "INDEX", "work_items", "idx_work_items_sprint", "(sprint_id)"],
[4, "INDEX", "work_items", "idx_work_items_status", "(status)"],
[4, "INDEX", "work_items", "idx_work_items_type", "(type)"],
[4, "INDEX", "work_items", "primary", "UNIQUE (id)"],
[4, "INDEX", "work_items", "uq_project_item_key", "UNIQUE (project_id, item_key)"],
[4, "INDEX", "work_items", "uq_project_item_number", "UNIQUE (project_id, item_number)"],
[4, "FOREIGN KEY", "work_items", "fk_work_item_assignee", "(assignee_id) -> employee (employee_id) ON DELETE SET NULL ON UPDATE NO ACTION"],
[4, "FOREIGN KEY", "work_items", "fk_work_item_parent", "(parent_id) -> work_items (id) ON DELETE SET NULL ON UPDATE NO ACTION"],
[4, "FOREIGN KEY", "work_items", "fk_work_item_project", "(project_id) -> project (project_id) ON DELETE CASCADE ON UPDATE NO ACTION"],
[5, "TABLE", "sprints", "", "InnoDB"],
[5, "COLUMN", "sprints", "created_at", "datetime NOT NULL"],
[5, "COLUMN", "sprints", "created_by_emp_id", "varchar(50) NOT NULL"],
[5, "COLUMN", "sprints", "end_date", "date NOT NULL"],
[5, "COLUMN", "sprints", "goal", "text NULL"],
[5, "COLUMN", "sprints", "id", "bigint NOT NULL auto_increment"],
[5, "COLUMN", "sprints", "name", "varchar(100) NOT NULL"],
[5, "COLUMN", "sprints", "project_id", "bigint NOT NULL"],
[5, "COLUMN", "sprints", "start_date", "date NOT NULL"],
[5, "COLUMN", "sprints", "state", "varchar(30) NOT NULL DEFAULT PLANNED"],
[5, "COLUMN", "sprints", "updated_at", "datetime NOT NULL"],
[5, "INDEX", "sprints", "idx_sprints_project", "(project_id)"],
[5, "INDEX", "sprints", "idx_sprints_state", "(state)"],
[5, "INDEX", "sprints", "primary", "UNIQUE (id)"],
[5, "FOREIGN KEY", "sprints", "fk_sprint_project", "(project_id) -> project (project_id) ON DELETE CASCADE ON UPDATE NO ACTION"],
[5, "FOREIGN KEY", "work_items", "fk_work_item_sprint", "(sprint_id) -> sprints (id) ON DELETE SET NULL ON UPDATE NO ACTION"],
[6, "TABLE", "activity_logs", "", "InnoDB"],
[6, "COLUMN", "activity_logs", "action", "varchar(50) NOT NULL"],
[6, "COLUMN", "activity_logs", "actor_emp_id", "varchar(50) NOT NULL"],
[6, "COLUMN", "activity_logs", "description", "varchar(500) NOT NULL"],
[6, "COLUMN", "activity_logs", "entity_id", "bigint NOT NULL"],
[6, "COLUMN", "activity_logs", "entity_type", "varchar(50) NOT NULL"],
[6, "COLUMN", "activity_logs", "id", "bigint NOT NULL auto_increment"],
[6, "COLUMN", "activity_logs", "new_value", "text NULL"],
[6, "COLUMN", "activity_logs", "old_value", "text NULL"],
[6, "COLUMN", "activity_logs", "project_id", "bigint NOT NULL"],
[6, "COLUMN", "activity_logs", "timestamp", "datetime NOT NULL"],
[6, "INDEX", "activity_logs", "idx_activity_entity", "(entity_type, entity_id)"],
[6, "INDEX", "activity_logs", "idx_activity_project", "(project_id)"],
[6, "INDEX", "activity_logs", "idx_activity_timestamp", "(timestamp)"],
[6, "INDEX", "activity_logs", "primary", "UNIQUE (id)"],
[6, "TABLE", "in_app_notifications", "", "InnoDB"],
[6, "COLUMN", "in_app_notifications", "created_at", "datetime NOT NULL"],
[6, "COLUMN", "in_app_notifications", "id", "bigint NOT NULL auto_increment"],
[6, "COLUMN", "in_app_notifications", "is_read", "tinyint(1) NOT NULL DEFAULT 0"],
[6, "COLUMN", "in_app_notifications", "link", "varchar(255) NULL"],
[6, "COLUMN", "in_app_notifications", "message", "varchar(1000) NOT NULL"],
[6, "COLUMN", "in_app_notifications", "recipient_id", "bigint NOT NULL"],
[6, "COLUMN", "in_app_notifications", "title", "varchar(150) NOT NULL"],
[6, "INDEX", "in_app_notifications", "idx_notification_read", "(is_read)"],
[6, "INDEX", "in_app_notifications", "idx_notification_recipient", "(recipient_id)"],
[6, "INDEX", "in_app_notifications", "primary", "UNIQUE (id)"],
[6, "FOREIGN KEY", "in_app_notifications", "fk_notification_recipient", "(recipient_id) -> employee (employee_id) ON DELETE CASCADE ON UPDATE NO ACTION"],
[6, "TABLE", "work_item_comments", "", "InnoDB"],
[6, "COLUMN", "work_item_comments", "author_id", "bigint NOT NULL"],
[6, "COLUMN", "work_item_comments", "content", "text NOT NULL"],
[6, "COLUMN", "work_item_comments", "created_at", "datetime NOT NULL"],
[6, "COLUMN", "work_item_comments", "id", "bigint NOT NULL auto_increment"],
[6, "COLUMN", "work_item_comments", "is_deleted", "tinyint(1) NOT NULL DEFAULT 0"],
[6, "COLUMN", "work_item_comments", "is_edited", "tinyint(1) NOT NULL DEFAULT 0"],
[6, "COLUMN", "work_item_comments", "updated_at", "datetime NOT NULL"],
[6, "COLUMN", "work_item_comments", "work_item_id", "bigint NOT NULL"],
[6, "INDEX", "work_item_comments", "idx_comment_author", "(author_id)"],
[6, "INDEX", "work_item_comments", "idx_comment_work_item", "(work_item_id)"],
[6, "INDEX", "work_item_comments", "primary", "UNIQUE (id)"],
[6, "FOREIGN KEY", "work_item_comments", "fk_comment_author", "(author_id) -> employee (employee_id) ON DELETE NO ACTION ON UPDATE NO ACTION"],
[6, "FOREIGN KEY", "work_item_comments", "fk_comment_work_item", "(work_item_id) -> work_items (id) ON DELETE CASCADE ON UPDATE NO ACTION"],
[7, "FOREIGN KEY", "emp_workspace", "fk_emp_workspace_department", "(dept_id, work_id) -> department (dept_id, w_id) ON DELETE NO ACTION ON UPDATE NO ACTION"],
[7, "FOREIGN KEY", "emp_workspace", "fk_emp_workspace_employee", "(emp_id) -> employee (emp_id) ON DELETE CASCADE ON UPDATE NO ACTION"],
[7, "INDEX", "project", "fk_project_department", "(dept_id, workspace_id)"],
[7, "FOREIGN KEY", "project", "fk_project_department", "(dept_id, workspace_id) -> department (dept_id, w_id) ON DELETE NO ACTION ON UPDATE NO ACTION"],
[7, "INDEX", "registration", "fk_registration_department", "(department_id, workspace_id)"],
[7, "FOREIGN KEY", "registration", "fk_registration_department", "(department_id, workspace_id) -> department (dept_id, w_id) ON DELETE NO ACTION ON UPDATE NO ACTION"],
[8, "COLUMN", "sprints", "active_sprint_guard", "varchar(10) NULL VIRTUAL GENERATED (case when (`state` = ''ACTIVE'') then ''ACTIVE'' else NULL end)"],
[8, "INDEX", "sprints", "uq_project_one_active_sprint", "UNIQUE (project_id, active_sprint_guard)"],
[9, "COLUMN", "registration", "pending_email", "varchar(255) NULL VIRTUAL GENERATED (case when (`application_status` = ''Pending'') then `work_email` else NULL end)"],
[9, "INDEX", "registration", "uq_registration_pending_email", "UNIQUE (pending_email)"],
[10, "COLUMN", "activity_logs", "dept_id", "varchar(5) NULL"],
[10, "COLUMN", "activity_logs", "ip_address", "varchar(45) NULL"],
[10, "COLUMN", "activity_logs", "rollback_of", "bigint NULL"],
[10, "COLUMN", "activity_logs", "undo_value", "mediumtext NULL"],
[10, "COLUMN", "activity_logs", "workspace_id", "int NULL"],
[10, "INDEX", "activity_logs", "idx_activity_department", "(workspace_id, dept_id)"],
[10, "INDEX", "activity_logs", "uq_activity_rollback_of", "UNIQUE (rollback_of)"],
[11, "COLUMN", "work_items", "board_position", "bigint NOT NULL DEFAULT 0"]
]' AS JSON);

-- Both sides of each join are bound to @schema and compared in utf8mb4_bin, so a second database whose name differs only
-- in letter case can never contribute a row. A foreign key into another database is shown as database.table.
SET @actual = (SELECT JSON_ARRAYAGG(JSON_ARRAY(k, t, n, d)) FROM (
  SELECT 'TABLE' AS k, IF(@@lower_case_table_names = 0, table_name, LOWER(table_name)) AS t, '' AS n, IF(table_type = 'BASE TABLE', engine, table_type) AS d
  FROM information_schema.tables WHERE CONVERT(table_schema USING utf8mb4) COLLATE utf8mb4_bin = @schema
  UNION ALL
  SELECT 'COLUMN', IF(@@lower_case_table_names = 0, table_name, LOWER(table_name)), LOWER(column_name), CONCAT_WS(' ',
    REGEXP_REPLACE(column_type, '^(int|bigint)[(][0-9]+[)]', '$1'),
    IF(is_nullable = 'YES', 'NULL', 'NOT NULL'),
    IF(column_default IS NULL, NULL, CONCAT('DEFAULT ', column_default)),
    NULLIF(extra, ''),
    IF(generation_expression = '', NULL, REGEXP_REPLACE(REPLACE(generation_expression, CHAR(92 USING utf8mb4), ''), '_[a-z0-9]+''', '''')))
  FROM information_schema.columns WHERE CONVERT(table_schema USING utf8mb4) COLLATE utf8mb4_bin = @schema
  UNION ALL
  SELECT 'INDEX', IF(@@lower_case_table_names = 0, table_name, LOWER(table_name)), LOWER(index_name), CONCAT(
    IF(MAX(non_unique) = 0, 'UNIQUE ', ''), IF(MAX(index_type) = 'BTREE', '', CONCAT(MAX(index_type), ' ')), '(',
    GROUP_CONCAT(CONCAT(COALESCE(LOWER(column_name), 'expression'), IF(sub_part IS NULL, '', CONCAT('[', sub_part, ']'))) ORDER BY seq_in_index SEPARATOR ', '), ')')
  FROM information_schema.statistics WHERE CONVERT(table_schema USING utf8mb4) COLLATE utf8mb4_bin = @schema GROUP BY table_name, index_name
  UNION ALL
  SELECT 'FOREIGN KEY', IF(@@lower_case_table_names = 0, r.table_name, LOWER(r.table_name)), LOWER(r.constraint_name), CONCAT(
    '(', GROUP_CONCAT(LOWER(c.column_name) ORDER BY c.ordinal_position SEPARATOR ', '), ') -> ',
    IF(IF(@@lower_case_table_names = 0, CONVERT(r.unique_constraint_schema USING utf8mb4) COLLATE utf8mb4_bin = @schema, LOWER(CONVERT(r.unique_constraint_schema USING utf8mb4) COLLATE utf8mb4_bin) = LOWER(@schema)), '', CONCAT(r.unique_constraint_schema, '.')),
    IF(@@lower_case_table_names = 0, r.referenced_table_name, LOWER(r.referenced_table_name)),
    ' (', GROUP_CONCAT(LOWER(c.referenced_column_name) ORDER BY c.ordinal_position SEPARATOR ', '), ')',
    ' ON DELETE ', MAX(r.delete_rule), ' ON UPDATE ', MAX(r.update_rule))
  FROM information_schema.referential_constraints r
  JOIN information_schema.key_column_usage c ON CONVERT(c.constraint_schema USING utf8mb4) COLLATE utf8mb4_bin = @schema
    AND CONVERT(c.table_schema USING utf8mb4) COLLATE utf8mb4_bin = @schema
    AND CONVERT(c.table_name USING utf8mb4) COLLATE utf8mb4_bin = CONVERT(r.table_name USING utf8mb4) COLLATE utf8mb4_bin
    AND CONVERT(c.constraint_name USING utf8mb4) COLLATE utf8mb4_bin = CONVERT(r.constraint_name USING utf8mb4) COLLATE utf8mb4_bin
    AND c.referenced_table_name IS NOT NULL -- not a unique index with the same name
  WHERE CONVERT(r.constraint_schema USING utf8mb4) COLLATE utf8mb4_bin = @schema
  GROUP BY r.table_name, r.constraint_name, r.unique_constraint_schema, r.referenced_table_name
  UNION ALL
  SELECT 'CHECK', IF(@@lower_case_table_names = 0, t.table_name, LOWER(t.table_name)), LOWER(t.constraint_name), c.check_clause
  FROM information_schema.table_constraints t
  JOIN information_schema.check_constraints c ON CONVERT(c.constraint_schema USING utf8mb4) COLLATE utf8mb4_bin = @schema
    AND CONVERT(c.constraint_name USING utf8mb4) COLLATE utf8mb4_bin = CONVERT(t.constraint_name USING utf8mb4) COLLATE utf8mb4_bin
  WHERE CONVERT(t.table_schema USING utf8mb4) COLLATE utf8mb4_bin = @schema
    AND CONVERT(t.constraint_schema USING utf8mb4) COLLATE utf8mb4_bin = @schema AND t.constraint_type = 'CHECK'
  UNION ALL
  SELECT 'TRIGGER', IF(@@lower_case_table_names = 0, event_object_table, LOWER(event_object_table)), LOWER(trigger_name), CONCAT(action_timing, ' ', event_manipulation)
  FROM information_schema.triggers WHERE CONVERT(trigger_schema USING utf8mb4) COLLATE utf8mb4_bin = @schema
) found);

SET @actual = COALESCE(@actual, JSON_ARRAY());

-- Found by their columns, so that a history table with another name is not missed
SET @histories = (SELECT JSON_ARRAYAGG(table_name) FROM (
  SELECT table_name FROM information_schema.columns
  WHERE CONVERT(table_schema USING utf8mb4) COLLATE utf8mb4_bin = @schema AND LOWER(column_name) IN ('installed_rank', 'script', 'checksum', 'success')
  GROUP BY table_name HAVING COUNT(*) = 4) h);

SET @worktrack_tables = (SELECT COUNT(*) FROM JSON_TABLE(@actual, '$[*]' COLUMNS (k VARCHAR(20) PATH '$[0]', t VARCHAR(64) PATH '$[1]')) a
  WHERE a.k = 'TABLE' AND a.t IN (SELECT e.t FROM JSON_TABLE(@expected, '$[*]' COLUMNS (t VARCHAR(64) PATH '$[2]')) e));
SET @all_tables = (SELECT COUNT(*) FROM information_schema.tables WHERE CONVERT(table_schema USING utf8mb4) COLLATE utf8mb4_bin = @schema);

-- Without these privileges information_schema hides objects and the database would look empty. Only a grant on this
-- exact name is evidence: in a grant "_" and "%" are wildcards, and a grant on a similar name, or on the same name
-- in other letter case, proves nothing here. Table and column grants (TABLE_PRIVILEGES, COLUMN_PRIVILEGES) are never
-- evidence, because they reveal only the tables they name.
-- MySQL applies only the most specific of several matching grants, so a second, differently written grant that also
-- matches (@competing) makes the exact one unreliable. It matches the way the server does: case-sensitive when
-- lower_case_table_names is 0, otherwise not.
-- Global grants do not count while partial_revokes is on, because one database can be excluded from them.
-- The host is cut off at the last "@", because a user name may contain that character.
SET @host = SUBSTRING_INDEX(CURRENT_USER(), '@', -1);
SET @grantee = CONCAT('''', LEFT(CURRENT_USER(), CHAR_LENGTH(CURRENT_USER()) - CHAR_LENGTH(@host) - 1), '''@''', @host, '''');
SET @competing = (SELECT COUNT(*) FROM information_schema.schema_privileges
  WHERE CONVERT(grantee USING utf8mb4) COLLATE utf8mb4_bin = @grantee
    AND CONVERT(table_schema USING utf8mb4) COLLATE utf8mb4_bin <> @schema
    AND (@schema LIKE CONVERT(table_schema USING utf8mb4) COLLATE utf8mb4_bin
      OR (@@lower_case_table_names <> 0 AND LOWER(@schema) LIKE LOWER(CONVERT(table_schema USING utf8mb4)) COLLATE utf8mb4_bin)));
SET @privileges = (SELECT COUNT(DISTINCT p) FROM (
  SELECT privilege_type AS p FROM information_schema.user_privileges
  WHERE CONVERT(grantee USING utf8mb4) COLLATE utf8mb4_bin = @grantee AND @@GLOBAL.partial_revokes = 0
  UNION ALL
  SELECT privilege_type FROM information_schema.schema_privileges
  WHERE CONVERT(grantee USING utf8mb4) COLLATE utf8mb4_bin = @grantee
    AND CONVERT(table_schema USING utf8mb4) COLLATE utf8mb4_bin = @schema AND @competing = 0) g
  WHERE p IN ('SELECT', 'TRIGGER'));

-- 1. Verdict. HANDOFF.md, "Migration strategy", has the route for each one. BLOCKED means that starting the
-- application with Flyway enabled is not safe yet
SELECT '1 VERDICT' AS section, DATABASE() AS database_name, VERSION() AS server_version, CURRENT_USER() AS account, CASE
  WHEN DATABASE() IS NULL THEN 'CANNOT CONFIRM: no database is selected'
  WHEN @schema IS NULL THEN 'CANNOT CONFIRM: select the database with exactly the upper and lower case shown by SHOW DATABASES'
  WHEN @histories IS NOT NULL THEN 'BLOCKED: Flyway history exists. See sections 2, 3 and 4. Never delete or repair it'
  WHEN @worktrack_tables > 0 THEN 'BLOCKED: WorkTrack tables exist without Flyway history. See sections 2 and 3'
  WHEN @all_tables > 0 THEN 'BLOCKED: the database holds other tables. See section 3'
  WHEN @privileges < 2 THEN 'CANNOT CONFIRM: the account needs SELECT and TRIGGER, global or granted on exactly this database name'
  ELSE 'EMPTY: no trace of any migration' END AS verdict;

-- 2. Each migration against the database
SELECT '2 MIGRATIONS' AS section, CONCAT('V', v) AS migration,
  CASE WHEN SUM(d IS NOT NULL) = 0 THEN 'NOT APPLIED' WHEN SUM(d <=> x) = COUNT(*) THEN 'COMPLETE' ELSE 'PARTIAL' END AS state,
  COUNT(*) AS expected_objects, SUM(d <=> x) AS matching, SUM(d IS NULL) AS missing, SUM(d IS NOT NULL AND d <> x) AS different
FROM (
  SELECT e.v, e.x, a.d
  FROM JSON_TABLE(@expected, '$[*]' COLUMNS (v INT PATH '$[0]', k VARCHAR(20) PATH '$[1]', t VARCHAR(64) PATH '$[2]', n VARCHAR(64) PATH '$[3]', x VARCHAR(500) PATH '$[4]')) e
  LEFT JOIN JSON_TABLE(@actual, '$[*]' COLUMNS (k VARCHAR(20) PATH '$[0]', t VARCHAR(64) PATH '$[1]', n VARCHAR(64) PATH '$[2]', d TEXT PATH '$[3]')) a
    ON a.k = e.k AND a.t = e.t AND a.n = e.n) c
GROUP BY v ORDER BY v;

-- 3. Every difference. Objects of a migration that left no trace at all are not listed
SELECT '3 DIFFERENCES' AS section, c.* FROM (
  SELECT CONCAT('V', e.v) AS migration, IF(a.d IS NULL, 'MISSING', 'DIFFERENT') AS problem, e.k AS kind, e.t AS table_name, e.n AS object_name, e.x AS expected, a.d AS found
  FROM JSON_TABLE(@expected, '$[*]' COLUMNS (v INT PATH '$[0]', k VARCHAR(20) PATH '$[1]', t VARCHAR(64) PATH '$[2]', n VARCHAR(64) PATH '$[3]', x VARCHAR(500) PATH '$[4]')) e
  LEFT JOIN JSON_TABLE(@actual, '$[*]' COLUMNS (k VARCHAR(20) PATH '$[0]', t VARCHAR(64) PATH '$[1]', n VARCHAR(64) PATH '$[2]', d TEXT PATH '$[3]')) a
    ON a.k = e.k AND a.t = e.t AND a.n = e.n
  WHERE NOT (a.d <=> e.x) AND e.v IN (
    SELECT e2.v FROM JSON_TABLE(@expected, '$[*]' COLUMNS (v INT PATH '$[0]', k VARCHAR(20) PATH '$[1]', t VARCHAR(64) PATH '$[2]', n VARCHAR(64) PATH '$[3]')) e2
    JOIN JSON_TABLE(@actual, '$[*]' COLUMNS (k VARCHAR(20) PATH '$[0]', t VARCHAR(64) PATH '$[1]', n VARCHAR(64) PATH '$[2]')) a2
      ON a2.k = e2.k AND a2.t = e2.t AND a2.n = e2.n)
  UNION ALL
  SELECT '-', 'UNEXPECTED', a.k, a.t, a.n, NULL, a.d
  FROM JSON_TABLE(@actual, '$[*]' COLUMNS (k VARCHAR(20) PATH '$[0]', t VARCHAR(64) PATH '$[1]', n VARCHAR(64) PATH '$[2]', d TEXT PATH '$[3]')) a
  LEFT JOIN JSON_TABLE(@expected, '$[*]' COLUMNS (k VARCHAR(20) PATH '$[1]', t VARCHAR(64) PATH '$[2]', n VARCHAR(64) PATH '$[3]')) e
    ON a.k = e.k AND a.t = e.t AND a.n = e.n
  WHERE e.k IS NULL AND NOT (a.t MEMBER OF (COALESCE(CAST(IF(@@lower_case_table_names = 0, CAST(@histories AS CHAR), LOWER(CAST(@histories AS CHAR))) AS JSON), JSON_ARRAY())))
    AND (a.k = 'TABLE' OR a.t IN (SELECT e3.t FROM JSON_TABLE(@expected, '$[*]' COLUMNS (t VARCHAR(64) PATH '$[2]')) e3))
  UNION ALL
  SELECT '-', 'MIXED COLLATIONS', 'DATABASE', '-', '-', 'one collation', GROUP_CONCAT(DISTINCT collation_name ORDER BY collation_name SEPARATOR ', ')
  FROM information_schema.columns
  WHERE CONVERT(table_schema USING utf8mb4) COLLATE utf8mb4_bin = @schema AND collation_name IS NOT NULL AND NOT (CONVERT(table_name USING utf8mb4) MEMBER OF (COALESCE(CAST(@histories AS JSON), JSON_ARRAY())))
  HAVING COUNT(DISTINCT collation_name) > 1
) c ORDER BY LENGTH(migration), migration, table_name, kind, object_name;

-- 4. Flyway history of this database, including failed attempts
SET SESSION group_concat_max_len = 100000;
SET @history_query = COALESCE((SELECT CONCAT(GROUP_CONCAT(CONCAT(
    'SELECT ''4 FLYWAY HISTORY'' AS section, ', QUOTE(h.t), ' AS history_table, installed_rank, version, script, checksum, installed_on, success FROM `', REPLACE(h.t, '`', '``'), '`')
    SEPARATOR ' UNION ALL '), ' ORDER BY history_table, installed_rank')
  FROM JSON_TABLE(@histories, '$[*]' COLUMNS (t VARCHAR(64) PATH '$')) h),
  'SELECT ''4 FLYWAY HISTORY'' AS section, ''no history table'' AS result');
PREPARE history_query FROM @history_query;
EXECUTE history_query;
DEALLOCATE PREPARE history_query;

-- 5. Databases on this server that need their own run
SELECT '5 DATABASES TO CHECK' AS section, c.table_schema AS database_name,
  COUNT(DISTINCT IF(w.t IS NULL, NULL, c.table_name)) AS worktrack_tables,
  IF(SUM(LOWER(c.column_name) = 'installed_rank') > 0, 'yes', 'no') AS flyway_history
FROM information_schema.columns c
LEFT JOIN (SELECT DISTINCT e.t FROM JSON_TABLE(@expected, '$[*]' COLUMNS (t VARCHAR(64) PATH '$[2]')) e) w ON w.t = CONVERT(LOWER(c.table_name) USING utf8mb4)
WHERE c.table_schema NOT IN ('information_schema', 'mysql', 'performance_schema', 'sys')
GROUP BY c.table_schema HAVING worktrack_tables > 0 OR flyway_history = 'yes' ORDER BY c.table_schema;

COMMIT;
