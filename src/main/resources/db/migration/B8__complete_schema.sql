-- ============================================================
-- B8__complete_schema.sql
-- Flyway baseline migration: the complete schema as of V8, for new and empty databases only.
--
-- On an empty database Flyway runs this file instead of V1 to V8, then V9 and later. On a database that has a
-- Flyway history it never runs. V1 to V8 stay exactly as they were published. V1-V6 and V8 cannot run on MySQL
-- (CREATE INDEX IF NOT EXISTS, wrong table name), so a later migration alone could never repair a new installation.
--
-- Statements only add objects. HANDOFF.md, "Migration strategy", also uses them to complete a partial schema.
-- MySqlAdoptionTest checks that the result equals V1 to V8.
-- ============================================================

-- From V1
CREATE TABLE IF NOT EXISTS workspace (
    w_id               INT          NOT NULL AUTO_INCREMENT,
    workspace_name     VARCHAR(255),
    city               VARCHAR(255),
    state              VARCHAR(255),
    country            VARCHAR(255),
    address            VARCHAR(255),
    headquarters_name  VARCHAR(255),
    status             VARCHAR(50),
    PRIMARY KEY (w_id)
);

CREATE TABLE IF NOT EXISTS employee (
    employee_id      BIGINT        NOT NULL AUTO_INCREMENT,
    emp_id           VARCHAR(50)   UNIQUE,
    reg_id           INT           NOT NULL UNIQUE,
    role             VARCHAR(50)   NOT NULL,
    employee_status  VARCHAR(50)   NOT NULL,
    PRIMARY KEY (employee_id)
);

CREATE TABLE IF NOT EXISTS department (
    dept_id               VARCHAR(5)      NOT NULL,
    w_id                  INT             NOT NULL,
    dept_name             VARCHAR(255),
    dept_head_employee_id BIGINT,
    capacity              INT,
    budget                DECIMAL(12, 2),
    status                VARCHAR(50),
    PRIMARY KEY (dept_id, w_id),
    CONSTRAINT fk_dept_workspace
        FOREIGN KEY (w_id) REFERENCES workspace (w_id),
    CONSTRAINT fk_dept_head
        FOREIGN KEY (dept_head_employee_id) REFERENCES employee (employee_id)
);

CREATE TABLE IF NOT EXISTS registration (
    reg_id              INT          NOT NULL AUTO_INCREMENT,
    first_name          VARCHAR(255),
    last_name           VARCHAR(255),
    work_email          VARCHAR(255),
    sex                 CHAR(1),
    phn_num             VARCHAR(50),
    workspace_id        INT          NOT NULL,
    department_id       VARCHAR(5)   NOT NULL,
    experience          FLOAT,
    birthdate           DATE,
    role                VARCHAR(50),
    application_status  VARCHAR(50),
    registration_uuid   VARCHAR(255),
    PRIMARY KEY (reg_id)
);

CREATE TABLE IF NOT EXISTS emp_workspace (
    emp_id   VARCHAR(50) NOT NULL,
    work_id  INT         NOT NULL,
    dept_id  VARCHAR(5),
    PRIMARY KEY (emp_id, work_id)
);

CREATE TABLE IF NOT EXISTS login (
    login_id            INT          NOT NULL AUTO_INCREMENT,
    password_hash       VARCHAR(255) NOT NULL,
    employee_id         BIGINT       NOT NULL UNIQUE,
    work_email          VARCHAR(255) NOT NULL UNIQUE,
    must_change_password BOOLEAN     NOT NULL DEFAULT TRUE,
    PRIMARY KEY (login_id),
    CONSTRAINT fk_login_employee
        FOREIGN KEY (employee_id) REFERENCES employee (employee_id)
);

CREATE TABLE IF NOT EXISTS permanent_super_admin (
    id          BIGINT NOT NULL AUTO_INCREMENT,
    employee_id BIGINT NOT NULL UNIQUE,
    PRIMARY KEY (id),
    CONSTRAINT fk_psa_employee
        FOREIGN KEY (employee_id) REFERENCES employee (employee_id)
);

CREATE INDEX idx_registration_uuid
    ON registration (registration_uuid);

CREATE INDEX idx_registration_email
    ON registration (work_email);

CREATE INDEX idx_emp_workspace_work_id
    ON emp_workspace (work_id);

CREATE INDEX idx_emp_workspace_dept
    ON emp_workspace (dept_id, work_id);

-- From V2
CREATE TABLE IF NOT EXISTS project (
    project_id              BIGINT          NOT NULL AUTO_INCREMENT,
    project_key             VARCHAR(50)     NOT NULL,
    name                    VARCHAR(255)    NOT NULL,
    description             TEXT,
    workspace_id            INT             NOT NULL,
    dept_id                 VARCHAR(5)      NOT NULL,
    created_by_emp_id       VARCHAR(50)     NOT NULL,
    status                  VARCHAR(20)     NOT NULL DEFAULT 'DRAFT',
    start_date              DATE,
    target_end_date         DATE,
    actual_completion_date  DATE,
    created_at              DATETIME        NOT NULL,
    updated_at              DATETIME        NOT NULL,
    PRIMARY KEY (project_id),
    CONSTRAINT uq_project_key_workspace_dept
        UNIQUE (project_key, workspace_id, dept_id),
    CONSTRAINT fk_project_workspace
        FOREIGN KEY (workspace_id) REFERENCES workspace (w_id)
);

CREATE INDEX idx_project_workspace_dept
    ON project (workspace_id, dept_id);

CREATE INDEX idx_project_status
    ON project (status);

CREATE INDEX idx_project_created_by
    ON project (created_by_emp_id);

-- From V3
CREATE TABLE IF NOT EXISTS project_members (
    id                  BIGINT          NOT NULL AUTO_INCREMENT,
    project_id          BIGINT          NOT NULL,
    employee_id         BIGINT          NOT NULL,
    role                VARCHAR(30)     NOT NULL,
    status              VARCHAR(20)     NOT NULL DEFAULT 'ACTIVE',
    added_by_emp_id     VARCHAR(50)     NOT NULL,
    created_at          DATETIME        NOT NULL,
    updated_at          DATETIME        NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uq_project_employee
        UNIQUE (project_id, employee_id),
    CONSTRAINT fk_project_member_project
        FOREIGN KEY (project_id) REFERENCES project (project_id)
        ON DELETE CASCADE,
    CONSTRAINT fk_project_member_employee
        FOREIGN KEY (employee_id) REFERENCES employee (employee_id)
);

CREATE INDEX idx_project_member_project
    ON project_members (project_id);

CREATE INDEX idx_project_member_employee
    ON project_members (employee_id);

CREATE INDEX idx_project_member_status
    ON project_members (status);

-- From V4
CREATE TABLE IF NOT EXISTS work_items (
    id                  BIGINT          NOT NULL AUTO_INCREMENT,
    project_id          BIGINT          NOT NULL,
    item_key            VARCHAR(60)     NOT NULL,
    item_number         INT             NOT NULL,
    title               VARCHAR(255)    NOT NULL,
    description         TEXT,
    type                VARCHAR(30)     NOT NULL,
    status              VARCHAR(30)     NOT NULL DEFAULT 'BACKLOG',
    priority            VARCHAR(30)     NOT NULL DEFAULT 'MEDIUM',
    estimation_points   INT,
    parent_id           BIGINT,
    assignee_id         BIGINT,
    reporter_emp_id     VARCHAR(50)     NOT NULL,
    sprint_id           BIGINT,
    acceptance_criteria TEXT,
    start_date          DATE,
    due_date            DATE,
    created_at          DATETIME        NOT NULL,
    updated_at          DATETIME        NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uq_project_item_key
        UNIQUE (project_id, item_key),
    CONSTRAINT uq_project_item_number
        UNIQUE (project_id, item_number),
    CONSTRAINT fk_work_item_project
        FOREIGN KEY (project_id) REFERENCES project (project_id)
        ON DELETE CASCADE,
    CONSTRAINT fk_work_item_parent
        FOREIGN KEY (parent_id) REFERENCES work_items (id)
        ON DELETE SET NULL,
    CONSTRAINT fk_work_item_assignee
        FOREIGN KEY (assignee_id) REFERENCES employee (employee_id)
        ON DELETE SET NULL
);

CREATE INDEX idx_work_items_project
    ON work_items (project_id);

CREATE INDEX idx_work_items_status
    ON work_items (status);

CREATE INDEX idx_work_items_type
    ON work_items (type);

CREATE INDEX idx_work_items_priority
    ON work_items (priority);

CREATE INDEX idx_work_items_assignee
    ON work_items (assignee_id);

CREATE INDEX idx_work_items_parent
    ON work_items (parent_id);

CREATE INDEX idx_work_items_sprint
    ON work_items (sprint_id);

-- From V5
CREATE TABLE IF NOT EXISTS sprints (
    id                  BIGINT          NOT NULL AUTO_INCREMENT,
    project_id          BIGINT          NOT NULL,
    name                VARCHAR(100)    NOT NULL,
    goal                TEXT,
    start_date          DATE            NOT NULL,
    end_date            DATE            NOT NULL,
    state               VARCHAR(30)     NOT NULL DEFAULT 'PLANNED',
    created_by_emp_id   VARCHAR(50)     NOT NULL,
    created_at          DATETIME        NOT NULL,
    updated_at          DATETIME        NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_sprint_project
        FOREIGN KEY (project_id) REFERENCES project (project_id)
        ON DELETE CASCADE
);

CREATE INDEX idx_sprints_project
    ON sprints (project_id);

CREATE INDEX idx_sprints_state
    ON sprints (state);

ALTER TABLE work_items
    ADD CONSTRAINT fk_work_item_sprint
    FOREIGN KEY (sprint_id) REFERENCES sprints (id)
    ON DELETE SET NULL;

-- From V6
CREATE TABLE IF NOT EXISTS work_item_comments (
    id              BIGINT          NOT NULL AUTO_INCREMENT,
    work_item_id    BIGINT          NOT NULL,
    author_id       BIGINT          NOT NULL,
    content         TEXT            NOT NULL,
    is_edited       BOOLEAN         NOT NULL DEFAULT FALSE,
    is_deleted      BOOLEAN         NOT NULL DEFAULT FALSE,
    created_at      DATETIME        NOT NULL,
    updated_at      DATETIME        NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_comment_work_item
        FOREIGN KEY (work_item_id) REFERENCES work_items (id)
        ON DELETE CASCADE,
    CONSTRAINT fk_comment_author
        FOREIGN KEY (author_id) REFERENCES employee (employee_id)
);

CREATE INDEX idx_comment_work_item
    ON work_item_comments (work_item_id);

CREATE INDEX idx_comment_author
    ON work_item_comments (author_id);

CREATE TABLE IF NOT EXISTS activity_logs (
    id              BIGINT          NOT NULL AUTO_INCREMENT,
    project_id      BIGINT          NOT NULL,
    entity_type     VARCHAR(50)     NOT NULL,
    entity_id       BIGINT          NOT NULL,
    action          VARCHAR(50)     NOT NULL,
    actor_emp_id    VARCHAR(50)     NOT NULL,
    description     VARCHAR(500)    NOT NULL,
    old_value       TEXT,
    new_value       TEXT,
    timestamp       DATETIME        NOT NULL,
    PRIMARY KEY (id)
);

CREATE INDEX idx_activity_project
    ON activity_logs (project_id);

CREATE INDEX idx_activity_entity
    ON activity_logs (entity_type, entity_id);

CREATE INDEX idx_activity_timestamp
    ON activity_logs (timestamp);

CREATE TABLE IF NOT EXISTS in_app_notifications (
    id              BIGINT          NOT NULL AUTO_INCREMENT,
    recipient_id    BIGINT          NOT NULL,
    title           VARCHAR(150)    NOT NULL,
    message         VARCHAR(1000)   NOT NULL,
    link            VARCHAR(255),
    is_read         BOOLEAN         NOT NULL DEFAULT FALSE,
    created_at      DATETIME        NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_notification_recipient
        FOREIGN KEY (recipient_id) REFERENCES employee (employee_id)
        ON DELETE CASCADE
);

CREATE INDEX idx_notification_recipient
    ON in_app_notifications (recipient_id);

CREATE INDEX idx_notification_read
    ON in_app_notifications (is_read);

-- From V7
ALTER TABLE emp_workspace
    ADD CONSTRAINT fk_emp_workspace_employee
    FOREIGN KEY (emp_id) REFERENCES employee (emp_id)
    ON DELETE CASCADE;

ALTER TABLE emp_workspace
    ADD CONSTRAINT fk_emp_workspace_department
    FOREIGN KEY (dept_id, work_id) REFERENCES department (dept_id, w_id);

ALTER TABLE registration
    ADD CONSTRAINT fk_registration_department
    FOREIGN KEY (department_id, workspace_id) REFERENCES department (dept_id, w_id);

ALTER TABLE project
    ADD CONSTRAINT fk_project_department
    FOREIGN KEY (dept_id, workspace_id) REFERENCES department (dept_id, w_id);

-- From V8
ALTER TABLE sprints
    ADD COLUMN active_sprint_guard VARCHAR(10)
    GENERATED ALWAYS AS (CASE WHEN state = 'ACTIVE' THEN 'ACTIVE' ELSE NULL END);

ALTER TABLE sprints
    ADD CONSTRAINT uq_project_one_active_sprint
    UNIQUE (project_id, active_sprint_guard);
