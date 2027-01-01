-- Step 2 of 2. Run once in MySQL Workbench as root, AFTER the first start of the backend, because that start
-- creates the tables.
--
-- Adds one workspace, two departments, the first Super-Admin and the first Admin, who is the head of both departments.
-- Without a head nobody could be approved. Everyone else registers in the application.
--
-- Both accounts have the temporary password  WorkTrack-local-1  and must choose their own at the first sign-in.
-- This password is public, so never use this file for a database that other people can reach.
--
-- Only the database "worktracklocal" is changed, and only while it has no workspace, employee or registration.

SET @empty = NULL;
SET @empty = NOT EXISTS (SELECT 1 FROM worktracklocal.workspace)
         AND NOT EXISTS (SELECT 1 FROM worktracklocal.employee)
         AND NOT EXISTS (SELECT 1 FROM worktracklocal.registration);

START TRANSACTION;

INSERT INTO worktracklocal.workspace (w_id, workspace_name, status)
SELECT 1, 'Head office', 'Active' FROM DUAL WHERE @empty;
INSERT INTO worktracklocal.department (dept_id, w_id, dept_name, capacity, status)
SELECT 'D1', 1, 'Engineering', 100, 'Active' FROM DUAL WHERE @empty
UNION ALL
SELECT 'D2', 1, 'Operations', 100, 'Active' FROM DUAL WHERE @empty;

-- Super-Admin: superadmin@worktrack.local
INSERT INTO worktracklocal.registration (first_name, last_name, work_email, workspace_id, department_id, role, sex, experience, application_status, registration_uuid)
SELECT 'Super', 'Admin', 'superadmin@worktrack.local', 1, 'D1', 'Super-Admin', 'O', 0, 'Approved', UUID() FROM DUAL WHERE @empty;
SET @reg = (SELECT reg_id FROM worktracklocal.registration WHERE @empty AND work_email = 'superadmin@worktrack.local');
INSERT INTO worktracklocal.employee (emp_id, reg_id, role, employee_status)
SELECT CONCAT('TMP', @reg), @reg, 'Super-Admin', 'Active' FROM DUAL WHERE @empty;
SET @emp = (SELECT employee_id FROM worktracklocal.employee WHERE @empty AND reg_id = @reg);
UPDATE worktracklocal.employee SET emp_id = CONCAT('EM', LPAD(@emp, 6, '0')) WHERE employee_id = @emp;
INSERT INTO worktracklocal.login (password_hash, employee_id, work_email, must_change_password)
SELECT '$2a$10$8PpFFa3Re3JDlWa8s3CQjO0US9dR9o6K85Ihkxxiwv4NE9Zr/YBiK', @emp, 'superadmin@worktrack.local', TRUE FROM DUAL WHERE @empty;
INSERT INTO worktracklocal.permanent_super_admin (employee_id) SELECT @emp FROM DUAL WHERE @empty;

-- Admin of Engineering, head of both departments: admin@worktrack.local
INSERT INTO worktracklocal.registration (first_name, last_name, work_email, workspace_id, department_id, role, sex, experience, application_status, registration_uuid)
SELECT 'First', 'Admin', 'admin@worktrack.local', 1, 'D1', 'Admin', 'O', 0, 'Approved', UUID() FROM DUAL WHERE @empty;
SET @reg = (SELECT reg_id FROM worktracklocal.registration WHERE @empty AND work_email = 'admin@worktrack.local');
INSERT INTO worktracklocal.employee (emp_id, reg_id, role, employee_status)
SELECT CONCAT('TMP', @reg), @reg, 'Admin', 'Active' FROM DUAL WHERE @empty;
SET @emp = (SELECT employee_id FROM worktracklocal.employee WHERE @empty AND reg_id = @reg);
UPDATE worktracklocal.employee SET emp_id = CONCAT('EM', LPAD(@emp, 6, '0')) WHERE employee_id = @emp;
INSERT INTO worktracklocal.login (password_hash, employee_id, work_email, must_change_password)
SELECT '$2a$10$8PpFFa3Re3JDlWa8s3CQjO0US9dR9o6K85Ihkxxiwv4NE9Zr/YBiK', @emp, 'admin@worktrack.local', TRUE FROM DUAL WHERE @empty;
INSERT INTO worktracklocal.emp_workspace (emp_id, work_id, dept_id)
SELECT emp_id, 1, 'D1' FROM worktracklocal.employee WHERE employee_id = @emp;
UPDATE worktracklocal.department SET dept_head_employee_id = @emp
WHERE @empty AND w_id = 1 AND dept_id IN ('D1', 'D2');

COMMIT;

-- Shows the two accounts
SELECT e.emp_id, e.role, l.work_email
FROM worktracklocal.employee e JOIN worktracklocal.login l ON l.employee_id = e.employee_id
ORDER BY e.employee_id;
