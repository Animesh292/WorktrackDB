# WORKTRACK BACKEND — LIVING HANDOFF DOCUMENT
> **Last updated:** 2027-01-01
> **Current state:** Phases 1 to 8 are built and tested, each on its own review branch. Nothing is merged or deployed, and no migration has run on any existing database. See "Production readiness" for what is open.

---

## ⚡ HOW TO RESUME IN A NEW SESSION
1. Read this section, then `WorkTrack_Claude_Code_V1_Master_Prompt.md` for the requirements.
2. The step trackers further down are history, their test counts too, and their endpoint lists are older than `openapi.json`. Their "Done" marks mean the code was written, not that it was verified on MySQL.
3. On 2027-01-01 the owner approved building Phases 2 to 8 in order and pushing each tested phase to its own review branch. Merging, deploying and touching existing databases are not approved.
4. Now: the frontend, in the folder `frontend/`. On 2027-01-01 the owner decided that it is written from scratch, in its own folder, and that Lovable is not used. `docs/FRONTEND_INTEGRATION.md` and `openapi.json` are its reference, `frontend/README.md` tells how to run and test it. The backend stays as it is. Progress is in "FRONTEND PROGRESS".
5. Choices made without the owner are listed under "Decisions to confirm", with how to reverse each one.

---

## OVERALL PROGRESS

| Phase | Status | Known gaps |
|-------|--------|------------|
| 1 — Foundation | In review | See "Migration status" below |
| 2 — Projects | In review | None known. Work items, sprints and comments of closed projects become read-only in Phases 4 to 6 |
| 3 — Membership | In review | None known |
| 4 — WorkItems | In review | None known |
| 5 — Sprints | In review | None known |
| 6 — Collaboration | In review | Attachments are not built. The specification asks for approval first |
| 7 — Dashboards | In review | None known |
| 8 — API handoff | In review | The login limits are per instance, see "Production readiness" |

---

## FRONTEND PROGRESS

Each stage has its own branch, which starts from the one before. The first starts from `review/phase8-handoff`.

| Stage | Status | Branch |
|-------|--------|--------|
| 1. Sign-in, password change, registration, navigation | In review | `review/frontend-1-foundation` |
| 2. Visual theme and the start page of each role | In review | `review/frontend-2-theme` |
| 3. Projects and members | In review | `review/frontend-3-projects` |
| 4. Work items | In review | `review/frontend-4-work-items` |
| 5. Sprints and backlog planning | In review | `review/frontend-5-sprints` |
| 6. Comments, notifications and history | In review | `review/frontend-6-collaboration` |
| 7. Approvals and employee management | In review | `review/frontend-7-people` |
| 8. Names of colleagues, and defects found in the end-to-end check | In review | `review/frontend-8-names`, with a small addition to the API |
| 9. Password reset by an administrator | In review | `review/frontend-9-password-reset`, contains stages 1 to 9 |
| 10. Files to run everything on a Windows PC | In review | `review/local-setup`, contains stages 1 to 10 |
| 11. Dashboard, audit log, retiring of projects | In review | `review/frontend-10-dashboard`, contains everything. Changes the API, see "API changes with the dashboard" |
| 12. Departments page, rollback from the audit log, dropdowns | In review | `review/frontend-11-departments-rollback`, contains everything. **Adds migration V10**, see "API changes with departments and rollback" |
| 13. New project screen, board and plan for work items | In review | `claude/project-thread-bmtwq7`, contains everything. **Adds migration V11**, see "API changes with the board" |
| 14. Workspaces in the application, new department pages | In review | `claude/project-thread-hrg6i5`, contains everything. No migration, see "API changes with workspaces" |
| 15. New design of every page, menu on the left, dark theme | In review | `claude/project-thread-uu9iy5`, contains everything. Only the frontend changed, no API and no migration. See `docs/DESIGN.md` |

All operations of the API were considered. These have no page, on purpose: `GET /check-health/Health` (for monitoring), the older lists and figures that `/portfolio/...` and `/audit-log` replaced (`GET /projects/mine`, `/workspaces/.../projects`, `/projects/{id}/activity`, `/dashboards/super-admin`, `/dashboards/department/{workspaceId}/{deptId}` with its `/activity` and `/sprints`, `/dashboards/staff/activity`), `/projects/{id}/members/me` and `/sprints/active`, and the list of items reported by the caller (`scope=REPORTED`), of which the start page shows only the number.

Limits that come from the API, not from the frontend:

- To add a colleague to a project, an OWNER or MANAGER who is not an administrator types the employee id. Only administrators can list a department.
- A date of a project can be changed but not removed.
- A department head must be an active Admin of the same workspace, and nobody can be approved into a department without a head. The only exception is the first Admin of a workspace, see "API changes with workspaces".
- Someone who forgot the password asks an administrator, see "API changes with the password reset". There is no reset by email. The password of a Permanent Super-Admin is reset only in the database, see "Permanent Super-Admin recovery", case B.

Checked on 2027-01-01 with the real backend and MySQL 8.0.46:

- 58 browser tests in Chromium, with the backend running on Java 17. `e2e/permissions.spec.ts` compares, for OWNER, MANAGER, CONTRIBUTOR, VIEWER and a Super-Admin, every offered step of an item and every button of a project with what the API accepts. They agree.
- The main journeys of an applicant, Staff, Admin and Super-Admin in Firefox 162.0.2 and in WebKitGTK 2.52.6, which has Safari's engine, also in a 400 px wide window. This was done by a script outside the repository.

Defects found by this and corrected:

- After signing out, the next person who signed in landed on the page that the previous one had open.
- In Safari's engine, "Back" after signing out could restore the previous page from memory, still signed in.
- The history named a sprint by its internal number. It is now a link to the sprint.

Not tested: Safari itself on a Mac or iPhone, a real phone, and a production web server with HTTPS.

---

## REVIEW BRANCHES

None is merged. Do not merge them or run any migration before the review is approved. Each phase branch contains all earlier ones, so review them in order.

| Branch | Content |
|--------|---------|
| `review/phase1-code` | All Phase 1 code, tests, V9, the preflight script and this document. V1 to V8 are untouched |
| `review/phase1-migrations` | Option A: in-place corrections to V1-V6 and V8. **Rejected, do not use** |
| `review/phase1-migrations-frozen` | Option B, **chosen by the owner**: `review/phase1-code`, B8, and the tested adoption routes. V1 to V8 as published. See "Migration strategy" |
| `review/phase2-projects` | Phase 2, on top of option B |
| `review/phase3-membership` | Phase 3, on top of Phase 2 |
| `review/phase4-work-items` | Phase 4, on top of Phase 3 |
| `review/phase5-sprints` | Phase 5, on top of Phase 4, with the migration corrections |
| `review/phase6-collaboration` | Phase 6, on top of Phase 5 |
| `review/phase7-dashboards` | Phase 7, on top of Phase 6 |
| `review/phase8-handoff` | Phase 8, on top of Phase 7, with the last preflight correction. Contains everything |

`review/phase1-code` alone cannot build a MySQL database, so its MySQL tests fail there. They pass on `review/phase1-migrations-frozen`.

---

## MIGRATION STATUS

V1 to V8 are frozen exactly as published, and they never ran on MySQL:

- Spring Boot 4 configures Flyway only through `spring-boot-starter-flyway`, which was missing. It is now in `pom.xml`.
- V1-V6 use `CREATE INDEX IF NOT EXISTS`, which MySQL does not support.
- V8 alters `sprint`; the table is `sprints`.

The owner chose option B on 2027-01-01: V1 to V8 stay unchanged and a Flyway baseline migration, `B8__complete_schema.sql`, holds the complete schema as of V8. `V9__one_pending_registration_per_email.sql` follows it: one Pending registration per email, enforced by the database. `V10__audit_log_origin_and_rollback.sql` follows V9: five empty columns and two indexes for `activity_logs`. It changes no existing value. `V11__work_item_board_position.sql` follows V10: one column, `work_items.board_position`, with the default 0. Option A (`review/phase1-migrations`, corrected V1 to V8) is rejected. Never combine the two.

A later migration could not repair this, because Flyway runs versions in order and stops at V1. Flyway runs B8 *instead of* V1 to V8, but only in a schema history that is still empty. In a history that already has entries, B8 is ignored.

### Migration strategy

Nothing here is a universal procedure. Run the preflight first (see "Preflight"), find the case, and follow only that case. **Every case except 6 needs the owner's approval for that one database before the first step that writes.**

| Case | Situation | Flyway runs | Flyway skips | Old history table | Second history table | Baseline |
|------|-----------|-------------|--------------|-------------------|----------------------|----------|
| 1 | V1-V8 successful, checksums equal the published files | V9, V10, V11 | V1-V8 (already recorded), B8 | Kept and continued | No | None |
| 2a | V1-V8 successful with other files, and those files still exist | V9, V10, V11 | V1-V8 (already recorded). B8 is not in the folder | Kept and continued | No | None |
| 2b | As 2a, but the files are lost or the owner prefers the published set | V9, V10, V11 | V1-V8, B8 | Kept unchanged, no longer used | Yes | 8 |
| 3 | At least one failed entry, or a history that ends before V8 | V9, V10, V11 | V1-V8, B8 | Kept unchanged, no longer used | Yes | 8 |
| 4 | Some WorkTrack objects, no history | V9, V10, V11 | V1-V8, B8 | There is none | No | 8, only after the schema was completed |
| 5 | Complete schema, no history | V9, V10, V11 | V1-V8, B8 | There is none | No | 8 (9 if V9 is `COMPLETE` too) |
| 6 | New, empty database | B8, then V9, V10 and V11 | V1-V8 | There is none | No | None |

In cases 2b to 5 the baseline is a record in the history that says "everything up to 8 is there". Flyway does not check whether that is true. Only the preflight does, and that is why it is not optional: `WORKTRACK_FLYWAY_BASELINE_ON_MIGRATE=true` alone accepts an incomplete schema without any message. `MySqlAdoptionTest` shows this.

**Checksums.** Flyway compares the checksum of every recorded migration with the file on every start, before it runs anything. It refuses to start on a difference and changes nothing. Case 1 and case 2 are told apart by comparing section 4 of the preflight with this table. Line endings do not matter.

| Migration | Published checksum |
|-----------|--------------------|
| V1 | `-1515878267` |
| V2 | `-327732699` |
| V3 | `1530437778` |
| V4 | `325203223` |
| V5 | `-1740141468` |
| V6 | `1756322736` |
| V7 | `-803865410` |
| V8 | `-941443252` |

**Never do these, in any case.** Do not run `flyway repair`: it rewrites checksums and removes failed entries, which hides what happened. Do not edit, delete or rename a history table. Do not change V1 to V8. Do not turn off validation (`validate-on-migrate`) or ignore migration patterns.

### Steps before and after, for cases 1 to 5

Before:

1. Get the owner's approval for this database. Stop the application and every other writer.
2. Back up the database and prove that the backup restores. MySQL cannot roll back a schema change, so the restored backup is the only way back.
3. Do everything below on a restored copy first, then repeat it on the real database in a maintenance window.
4. Run the preflight and keep its output. Continue only if its account was sufficient (no `CANNOT CONFIRM`).
5. Run the four data checks under "Environment setup". Each must return no rows. Otherwise the owner decides how to correct the data, row by row.

After:

1. The preflight shows V1 to V11 `COMPLETE` and no row in section 3.
2. Section 4 shows the history described for the case, with no failed entry in the table that is in use.
3. The old history table, if there was one, has the same rows as in step 4 above.
4. Row counts of all tables are the same as before.
5. Start the application once more. Section 4 does not change.

### Case 1. Successful V1 to V8, published checksums

The published files cannot produce this on MySQL, so first find out how this history came about. The usual explanation is that corrected files were run and the checksums were rewritten afterwards with `flyway repair`. Equal checksums therefore prove nothing about the schema.

1. All eight checksums in section 4 equal the table above, every entry is successful, and there is no entry above 8.
2. V1 to V8 must be `COMPLETE` and section 3 empty. If not, stop: Flyway would continue without noticing. The missing or different objects need their own reviewed migration (V12 or later), approved by the owner.
3. Start with `WORKTRACK_FLYWAY_ENABLED=true`. No other Flyway variable is needed.

Flyway validates V1 to V8 against the published files, ignores B8 and runs V9, V10 and V11.

### Case 2. Successful V1 to V8 from other files

With the published files the application refuses to start: "Migration checksum mismatch". That is correct. Do not repair it. The schema must be `COMPLETE` with an empty section 3, otherwise stop as in case 1. Then the owner chooses:

**2a. Keep the one history.** Possible only if the exact files that were used still exist.

1. Put the V1 to V8 files that were used and copies of V9, V10 and V11 from this repository into one folder outside the repository. Do not add B8. A folder with two files for the same version is refused, so it cannot be combined with `classpath:db/migration`.
2. Start with `WORKTRACK_FLYWAY_ENABLED=true` and `WORKTRACK_FLYWAY_LOCATIONS=filesystem:<folder>`.
3. Keep that setting and that folder for this database permanently, and copy every later migration (V12 and up) into it with each release. This duty is the price of 2a. If a migration is forgotten, Flyway does not complain. The application only refuses to start if the forgotten migration added a column or table, as V10 and V11 do, and not for an index or a constraint. Without the setting the application refuses to start and changes nothing.

Flyway validates V1 to V8 against the files that were really used, so nothing is hidden.

**2b. Start a second history.** Recommended if nobody can guarantee the duty in 2a.

1. Start with `WORKTRACK_FLYWAY_ENABLED=true`, `WORKTRACK_FLYWAY_TABLE=worktrack_schema_history`, `WORKTRACK_FLYWAY_BASELINE_ON_MIGRATE=true` and `WORKTRACK_FLYWAY_BASELINE_VERSION=8`.
2. Set `WORKTRACK_FLYWAY_BASELINE_ON_MIGRATE` back to `false`. Keep `WORKTRACK_FLYWAY_TABLE` permanently. See "Limits of a second history table".

### Case 3. Failed or unfinished history

Flyway refuses to start: "Detected failed migration to version ...". With the published files this is always so, because V1 fails on MySQL and leaves its seven tables behind. A history that was baselined below 8, or that stops before V8 without a failure, runs into the same errors at the next file.

1. If V9 is the failed one: V9 is a single statement and changed nothing. Correct the duplicate Pending registrations with the owner and go to step 4.
2. Complete the schema as in case 4, steps 1 to 3.
3. The preflight must now show V1 to V8 `COMPLETE` and an empty section 3.
4. Continue as in case 2b. The failed history stays as evidence and is not used again.

### Case 4. Partial schema without history

1. On the copy, run `mysql -u <account> -p --force <copy> < B8__complete_schema.sql 2> errors.txt` from `src/main/resources/db/migration`. The statements only add objects, they never change or remove one.
2. Every error in `errors.txt` must be 1050, 1060, 1061 or 1826 ("already exists"). Anything else means stop. 1452 is a row whose parent is missing, 1062 is duplicate data such as two active sprints. No row is changed. The owner decides how to correct the data, then repeat step 1.
3. Run the preflight again. `MISSING` must be gone. `DIFFERENT`, `UNEXPECTED` and `MIXED COLLATIONS` are never corrected automatically: write a statement for each one, have it reviewed, and get the owner's approval. Stop if one cannot be explained.
4. Start with `WORKTRACK_FLYWAY_ENABLED=true`, `WORKTRACK_FLYWAY_BASELINE_ON_MIGRATE=true` and `WORKTRACK_FLYWAY_BASELINE_VERSION=8`, then set `WORKTRACK_FLYWAY_BASELINE_ON_MIGRATE` back to `false`. The normal history table `flyway_schema_history` is created.

### Case 5. Complete schema without history

V1 to V8 are `COMPLETE` and section 3 is empty. Do only step 4 of case 4. If V9 is `COMPLETE` as well, use `WORKTRACK_FLYWAY_BASELINE_VERSION=9`; Flyway then runs only V10 and V11. If Flyway is enabled without a baseline, the application refuses to start and changes nothing.

### Case 6. New, empty database

The preflight says `EMPTY`. Start with `WORKTRACK_FLYWAY_ENABLED=true`. Flyway runs B8, V9, V10 and V11 and creates `flyway_schema_history`. No approval or baseline is needed.

If the data of an old database is not needed, this is also the simplest way out of cases 1 to 5: create a new database beside it and leave the old one alone.

### Limits of a second history table

It is a controlled alternative for cases 2b and 3, not a repair:

- Flyway knows nothing about the old table. The checksums of V1 to V8 are not validated again for this database. The saved preflight output is the only proof that the schema was right.
- `WORKTRACK_FLYWAY_TABLE` must be set for every application instance, script and Flyway command line that uses this database. If it is forgotten, the old history is used and the start is refused, because that history holds a failed entry or other checksums. Nothing is changed.
- That protection does not exist for a history that merely ends early, for example at V3 without a failure. There Flyway tries the next version and records the failure in the old table. Set the variable everywhere.
- Other databases keep the default table. The difference belongs into the operations notes of this database.
- A person who finds the old table later may believe it. Do not delete it. Record the date, the reason and the new table's name.

### What cannot be automated

| Situation | What to do |
|-----------|-----------|
| `DIFFERENT`, `UNEXPECTED` or `MIXED COLLATIONS` in section 3 | Manual. One reviewed statement each, approved by the owner |
| Data that breaks a constraint (errors 1062, 1452, or a data check that returns rows) | Manual. The owner decides which rows are right |
| Successful V1 to V8 but an incomplete schema | Stop. Needs its own forward migration, reviewed and approved |
| Checksums that match neither the published files nor files someone still has | Case 2b, only if the preflight shows no difference |
| A history with entries above 10, or migrations unknown to this repository | Stop. Not covered |
| The account does not see everything (`CANNOT CONFIRM`) | Stop. Repeat with a sufficient account |
| MariaDB, MySQL 5.7 or MySQL 8.4 and later | Not covered. Only 8.0.46 was tested |

### Preflight

`scripts/migration_preflight.sql` is read-only. It opens a `START TRANSACTION READ ONLY` and, apart from session settings and variables, runs only SELECT statements on `information_schema` and the Flyway history tables. Its output holds structure and history, no business data.

```
mysql -u <account> -p --table <database> < scripts/migration_preflight.sql > preflight_<database>.txt
```

On Windows use Command Prompt, because PowerShell does not support `<`: `mysql -u root -p --table worktrack_db < scripts\migration_preflight.sql > preflight_worktrack_db.txt`

| Section | Content |
|---------|---------|
| 1 | Verdict |
| 2 | Each migration: `COMPLETE`, `PARTIAL` or `NOT APPLIED` |
| 3 | Every missing, different or unexpected table, column, index, foreign key, check and trigger |
| 4 | Every Flyway history table with its checksums, also failed entries |
| 5 | Other databases on this server that need their own run. Only those the account can see |

| Verdict | Case |
|---------|------|
| `EMPTY` | 6 |
| `BLOCKED: Flyway history exists` | 1, 2 or 3. Sections 2 to 4 decide |
| `BLOCKED: WorkTrack tables exist without Flyway history` | 4 or 5. Sections 2 and 3 decide |
| `BLOCKED: the database holds other tables` | None. Find out what it is |
| `CANNOT CONFIRM` | Unknown. No database is selected, or it is not proven that the account sees everything |

**When an account is sufficient.** MySQL hides objects from accounts without privileges on them, so a full database can look empty. The account needs SELECT and TRIGGER, either globally or granted on exactly this database name. These never count as proof:

- a grant on a similar name, or on the same name in other upper or lower case. On Linux `WorkTrack` and `worktrack` are two databases,
- a wildcard grant (`%`, or `_`, which matches any character unless it is written `\_`),
- an exact grant beside another grant that also matches, because MySQL applies only the most specific one,
- grants on single tables or columns, grants received through a role, and grants of another account,
- a global grant while `partial_revokes` is on.

**How names are compared.** `TABLES.TABLE_SCHEMA` and the other object views use a case-sensitive collation (`utf8mb3_bin`), but `DATABASE()` and the privilege views use `utf8mb3_general_ci`, which ignores case. Every comparison converts to `utf8mb4` and uses `utf8mb4_bin`. The selected name must also appear in `SCHEMATA` with exactly the same letters, otherwise the verdict is `CANNOT CONFIRM`.

The joins for foreign keys and checks bind both sides to the selected schema and compare schema, table and constraint names in `utf8mb4_bin`. Their result for one database does not depend on a second one whose name differs only in letter case. Before, they relied on the collation that MySQL 8.0.46 happens to give those columns. A foreign key into another database is shown as `database.table` and therefore as `DIFFERENT`, also when that database has the same name in other letter case.

---

## ENVIRONMENT SETUP

**To run everything on a Windows PC with a new local database**, follow [scripts/local/README.md](scripts/local/README.md). The files were run on a new MySQL 8.0.46 (Linux, `lower_case_table_names=1`), and `start-backend.cmd` only in Wine with stand-ins for PowerShell and Maven. They were not run on Windows or in MySQL Workbench.

Java 17 or later and MySQL 8.0.

| Variable | Required | Purpose |
|----------|----------|---------|
| `WORKTRACK_DB_URL` | Yes | JDBC URL, e.g. `jdbc:mysql://localhost:3306/worktrack_db` |
| `WORKTRACK_DB_USERNAME`, `WORKTRACK_DB_PASSWORD` | Yes | Database account |
| `WORKTRACK_JWT_SECRET` | Yes | Signing secret, at least 32 bytes |
| `WORKTRACK_LOGIN_MAX_ATTEMPTS` | No | Password attempts per account within the window. Default `10` |
| `WORKTRACK_LOGIN_WINDOW` | No | Length of that window, ISO-8601. Default `PT15M` |
| `WORKTRACK_CLIENT_MAX_LOGINS`, `WORKTRACK_CLIENT_LOGIN_WINDOW` | No | Login requests per client address. Default `100` in `PT15M` |
| `WORKTRACK_CLIENT_MAX_REGISTRATIONS`, `WORKTRACK_CLIENT_REGISTRATION_WINDOW` | No | Registrations per client address. Default `20` in `PT1H` |
| `WORKTRACK_FORWARD_HEADERS_STRATEGY` | No | Default `none`. `native` only behind a reverse proxy that overwrites `X-Forwarded-For`. Without it everyone behind the proxy counts as one address |
| `SERVER_TOMCAT_REMOTEIP_INTERNALPROXIES` | With `native` | Regular expression for the address of the proxy. By default Tomcat accepts forwarded addresses from every private network address |
| `WORKTRACK_CORS_ORIGINS` | No | Comma-separated frontend origins. Default `http://localhost:5173` |
| `WORKTRACK_FLYWAY_ENABLED` | No | Default `false`. Starting the app never migrates a database unless this is `true` |
| `WORKTRACK_FLYWAY_BASELINE_ON_MIGRATE` | No | Default `false`. Only for the one adoption start in cases 2b to 5 of "Migration strategy" |
| `WORKTRACK_FLYWAY_BASELINE_VERSION` | No | Default `8`. The last migration the existing schema already contains. Used only together with the line above |
| `WORKTRACK_FLYWAY_TABLE` | No | Default `flyway_schema_history`. Only for cases 2b and 3 of "Migration strategy", then permanently |
| `WORKTRACK_FLYWAY_LOCATIONS` | No | Default `classpath:db/migration`. Only for case 2a of "Migration strategy", then permanently |

**New, empty database:** set `WORKTRACK_FLYWAY_ENABLED=true` and start the application.

**Existing database:** never enable Flyway before the preflight. Follow "Migration strategy". These data checks belong to it; each must return no rows:

```sql
-- V9 fails if an email has more than one Pending registration
SELECT work_email, COUNT(*) FROM registration
WHERE application_status = 'Pending' GROUP BY work_email HAVING COUNT(*) > 1;

-- V8 fails if a project has more than one active sprint
SELECT project_id, COUNT(*) FROM sprints WHERE state = 'ACTIVE' GROUP BY project_id HAVING COUNT(*) > 1;

-- Items placed in another project's sprint by the old creation endpoint
SELECT w.id, w.project_id, s.project_id AS sprint_project FROM work_items w
JOIN sprints s ON s.id = w.sprint_id WHERE s.project_id <> w.project_id;

-- Permanent Super-Admin records whose employee is no longer an active Super-Admin
SELECT p.id, e.emp_id, e.role, e.employee_status FROM permanent_super_admin p
JOIN employee e ON e.employee_id = p.employee_id
WHERE e.role <> 'Super-Admin' OR e.employee_status <> 'Active';
```

### First Super-Admin and permanent authority

No API creates the first Super-Admin or changes `permanent_super_admin`, on purpose. A database administrator does it by hand, with a second person reviewing. At least one Active workspace and department must exist. Replace the values, and store a BCrypt hash, never a password (`htpasswd -nBC 10 admin` prints one after `admin:`).

```sql
START TRANSACTION;
INSERT INTO registration (first_name, last_name, work_email, workspace_id, department_id, role, sex, experience, application_status, registration_uuid)
VALUES ('First', 'Last', 'admin@example.com', 1, 'D1', 'Super-Admin', 'X', 0, 'Approved', UUID());
SET @reg = LAST_INSERT_ID();
INSERT INTO employee (emp_id, reg_id, role, employee_status) VALUES (CONCAT('TMP', @reg), @reg, 'Super-Admin', 'Active');
SET @emp = LAST_INSERT_ID();
UPDATE employee SET emp_id = CONCAT('EM', LPAD(@emp, 6, '0')) WHERE employee_id = @emp;
INSERT INTO login (password_hash, employee_id, work_email, must_change_password) VALUES ('<bcrypt hash>', @emp, 'admin@example.com', TRUE);
INSERT INTO permanent_super_admin (employee_id) VALUES (@emp);  -- only for permanent authority
COMMIT;
```

### Permanent Super-Admin recovery

No Permanent Super-Admin can suspend, activate, terminate or change the role of another, and no API changes `permanent_super_admin`. Recovery is therefore done in the database, on purpose.

Before any of the cases below: get the owner's written approval, have a second person review the statements, back up the database, and record who did it, when and why. These changes do not appear in the activity history. Run each block in one session and check the row counts before COMMIT. If a count differs, run ROLLBACK. Keep at least two active Permanent Super-Admins, so that one locked account never stops the work.

**A. Suspended account.** Changing only the status is not safe. A suspension does not end tokens, it only blocks them, so a token issued before it works again as soon as the account is Active, for up to 2 hours after it was issued. The statements below therefore set a new temporary password in the same transaction, before the status. That ends every earlier token and the old password for good.

After a security-related suspension, first find out how the account was compromised and secure the person's email and device. If `WORKTRACK_JWT_SECRET` may have leaked, replace it and restart every instance: a password reset does not help against someone who can sign tokens and read the database. Replacing it signs everyone out. Generate a new random temporary password, store only its BCrypt hash, and give it to the person in a separate, verified channel.

```sql
START TRANSACTION;
SELECT e.emp_id, e.role, e.employee_status FROM employee e
JOIN permanent_super_admin p ON p.employee_id = e.employee_id
WHERE e.emp_id = '<emp id>' FOR UPDATE;          -- expect 1 row: Super-Admin, Suspended
UPDATE login l JOIN employee e ON e.employee_id = l.employee_id
SET l.password_hash = '<bcrypt hash>', l.must_change_password = TRUE
WHERE e.emp_id = '<emp id>' AND e.employee_status = 'Suspended';  -- expect 1 row changed: ends all earlier tokens
UPDATE employee e JOIN permanent_super_admin p ON p.employee_id = e.employee_id
SET e.employee_status = 'Active'
WHERE e.emp_id = '<emp id>' AND e.role = 'Super-Admin' AND e.employee_status = 'Suspended';  -- expect 1 row changed
COMMIT;
```

Then check that a request with an old token returns 401 `INVALID_TOKEN`, not 200. `MySqlApiIntegrationTest` runs exactly these statements.

**B. Lost or leaked password.** Store a BCrypt hash of a temporary password, never the password. All earlier tokens stop working at once and the person must choose a new password.

```sql
START TRANSACTION;
UPDATE login l JOIN employee e ON e.employee_id = l.employee_id
SET l.password_hash = '<bcrypt hash>', l.must_change_password = TRUE
WHERE e.emp_id = '<emp id>';                     -- expect 1 row changed
COMMIT;
```

**C. Blocked by the login limit.** Wait for the time in `Retry-After`, at most 15 minutes by default. Restarting the application also clears the count. No database change is needed.

**D. Terminated account.** Termination is final. Do not reactivate it. Create a new account as described under "First Super-Admin and permanent authority", with a new email.

**E. Permanent authority must end.** First make sure another active Permanent Super-Admin exists. Delete the record, and the account becomes a normal Super-Admin that a Permanent Super-Admin can manage through the API.

```sql
START TRANSACTION;
SELECT e.emp_id FROM employee e JOIN permanent_super_admin p ON p.employee_id = e.employee_id
WHERE e.role = 'Super-Admin' AND e.employee_status = 'Active' FOR UPDATE;  -- expect another person besides this one
DELETE p FROM permanent_super_admin p JOIN employee e ON e.employee_id = p.employee_id
WHERE e.emp_id = '<emp id>';                     -- expect 1 row deleted
COMMIT;
```

---

## AUTHENTICATION BEHAVIOR

### Token invalidation

- A token is valid for 2 hours and carries a fingerprint of the password it was issued for: an HMAC-SHA256 of the stored BCrypt hash, keyed with `WORKTRACK_JWT_SECRET`. It reveals neither the password nor the hash.
- Every request compares it with the current hash in the database. After any password change, also to the same password or directly in the database, all earlier tokens of that account get 401 `INVALID_TOKEN` at once. Other accounts are not affected.
- This includes the token used for the change. `POST /login/change-password` still returns 204 and the client must sign in again.
- Tokens issued before this version have no fingerprint and are rejected, so everyone signs in once more after the deployment.
- A token is also rejected when the employee has no login record.
- Status and role are also read from the database on every request, so a suspension or role change applies at once.
- A suspension blocks tokens but does not end them. If the account becomes Active again within 2 hours, a token issued before the suspension works again. After a security-related suspension reset the password first, see "Permanent Super-Admin recovery".
- Limitation: there is no logout on the server. A token that is merely discarded stays valid until it expires or the password changes.
- No database change was needed.

### Login rate limit

- Each account gets 10 password attempts in 15 minutes, counted from the first one. Further attempts get 429 `TOO_MANY_LOGIN_ATTEMPTS` with `Retry-After` in seconds, also with the right password, until the window ends. Set it with `WORKTRACK_LOGIN_MAX_ATTEMPTS` and `WORKTRACK_LOGIN_WINDOW`.
- A correct password clears the count. Wrong current passwords in `POST /login/change-password` count as well.
- An attempt is counted before the password is checked, so parallel guesses cannot exceed the limit. Unknown emails are limited too.
- Besides that, one client address gets 100 login requests in 15 minutes and 20 registrations in an hour, then 429 `TOO_MANY_REQUESTS` with `Retry-After`. An IPv6 /64 network counts as one address.
- Order of the filters: CORS, address limit, JWT. Both own filters are beans, and Spring Boot would also register them with Tomcat. `SpringSecurity` switches that off with a disabled `FilterRegistrationBean` for each, so they run only in the security chain. Do the same for any new filter bean that is added to the chain.
- An unknown email costs the same BCrypt check as a known one, so the time of the answer does not reveal which emails have accounts.

Limitations:

- Counts are in memory. Each application instance has its own, and a restart clears them.
- At most 100,000 emails are tracked. Beyond that the oldest count is dropped.
- Someone who knows an email can keep that account from signing in for up to 15 minutes at a time. Sessions that are already signed in continue.

What is scheduled against these is in "Production readiness".

---

## TESTS

H2 does not prove that migrations, constraints or locking work on MySQL, so the tests in `src/test/java/.../mysql` run against a real server when `WORKTRACK_TEST_MYSQL_URL` is set, and are reported as skipped otherwise. They create databases named `worktrack_it_<random>` or `worktrackit<random>` and one user named `wt_<random>`, and remove exactly those at the end. **Use a throwaway server**, never one that holds data you need. The account must be allowed to create and drop databases and users, and to grant privileges.

Linux or macOS:

```
export WORKTRACK_TEST_MYSQL_URL=jdbc:mysql://127.0.0.1:3306/
export WORKTRACK_TEST_MYSQL_USERNAME=root
export WORKTRACK_TEST_MYSQL_PASSWORD=<password>
sh mvnw test
```

Windows Command Prompt:

```
set "WORKTRACK_TEST_MYSQL_URL=jdbc:mysql://127.0.0.1:3306/"
set "WORKTRACK_TEST_MYSQL_USERNAME=root"
set "WORKTRACK_TEST_MYSQL_PASSWORD=<password>"
mvnw.cmd test
```

One class: add `-Dtest=MySqlApiIntegrationTest`.

Results on 2027-01-01 with MySQL 8.0.46, JDK 21 (compiled for Java 17), Flyway 12.4.0:

**`review/phase8-handoff`, which contains everything:**

| Command | Surefire "Tests run" | Passed | Skipped | Failed | Errors |
|---------|----|----|----|----|----|
| `mvn -o package -DforkCount=3 -DreuseForks=true`, MySQL set | 433 | 433 | 0 | 0 | 0 |
| `mvn -o test`, MySQL not set | 308 | 164 | 144 | 0 | 0 |
| `mvn -o test -Dtest=*MySql*Test -DforkCount=3 -DreuseForks=true`, MySQL with `lower_case_table_names=1` as on Windows | 269 | 259 | 10 | 0 | 0 |

**`claude/project-thread-uu9iy5`, the new design:** only the frontend changed, so the backend tests were not repeated. The frontend gives 94 unit tests and 81 browser tests in Chromium, all passed. The browser tests ran in parts, each with its own database, and every page is now checked for accessibility in the light and in the dark theme.

**`claude/project-thread-bmtwq7`, which adds 5 more:** the first command gives 486 run, 486 passed, 0 skipped, 0 failed, 0 errors (6 unit tests with mocks were adapted and repeated on their own). The frontend gives 85 unit tests and 76 browser tests in Chromium, all passed on the last state of the code. The browser tests ran in parts, each with its own database. Dragging was tested with a mouse, not with a finger on a real phone.

**`review/frontend-11-departments-rollback`, which adds 14 more:** the first command gives 477 run, 477 passed, 0 skipped, 0 failed, 0 errors (`MySqlAdoptionTest` was corrected and repeated on its own) on JDK 21. The frontend gives 62 unit tests and 65 browser tests, all passed.

**`review/frontend-10-dashboard`, which adds 9 more:** the first command gives 463 run, 463 passed, 0 skipped, 0 failed, 0 errors on JDK 21. The frontend gives 58 unit tests and 62 browser tests, all passed.

**`review/frontend-9-password-reset`, which adds 20 more:** the first command gives 454 run, 454 passed, 0 skipped, 0 failed, 0 errors on JDK 21.

**`review/frontend-8-names`, which adds one test:** the first command gives 434 run, 434 passed, 0 skipped, 0 failed, 0 errors on Java 17.0.21. The other two were not repeated.

`-o` only means that Maven used already downloaded dependencies. `-DforkCount=3` runs classes in parallel. Surefire's "Tests run" includes the skipped ones. Without MySQL a skipped parameterized test counts once, with MySQL every case counts, so 269 cases appear as 144. The ten letter case cases cannot run with `lower_case_table_names=1`, because such a server has no two names that differ only in case.

Classes that need MySQL, 269 cases:

| Class | Cases | Covers |
|-------|-------|--------|
| `MySqlApiIntegrationTest` | 84 | Real HTTP, tokens, authorization matrices, state disclosure, recovery procedure, concurrency, login limit |
| `MySqlPreflightTest` | 34 | Preflight on empty, migrated, half-migrated and altered databases, two databases and two tables that differ only in letter case, and every kind of sufficient or insufficient grant |
| `MembershipApiMySqlTest` | 30 | Project roles, OWNER rules, last owner, ownership transfer, parallel changes |
| `WorkItemApiMySqlTest` | 26 | Who may edit, assign, move and complete items, hierarchy, filters, parallel creation |
| `MySqlAdoptionTest` | 19 | The six cases of "Migration strategy" with real application starts, each followed by two more starts that must change nothing |
| `DashboardApiMySqlTest` | 18 | Figures and lists per role, and what each role must not see |
| `SprintApiMySqlTest` | 17 | Planning, starting, closing and cancelling sprints, reports, parallel closing |
| `CollaborationApiMySqlTest` | 16 | Comments, mentions, notifications and history, and who receives or sees them |
| `ProjectApiMySqlTest` | 16 | Project lifecycle, read-only closed projects, rollback with the history |
| `ReadRoutesApiMySqlTest` | 4 | `GET /me`, sprint, backlog and membership reading, department head removal, health |
| `RollbackApiMySqlTest` | 9 | Every supported action is done and rolled back, the 24 hours, only once, newer changes, who may do it, three attempts at the same moment |
| `DepartmentApiMySqlTest` | 5 | Setting up departments, capacity, resting projects, and the audit entries about people |
| `MySqlMigrationTest` | 3 | The two uniqueness rules and the migrations on MySQL |
| `FilterChainApiMySqlTest` | 2 | Address limits with real accounts: successful requests count once, tokens keep working |

Classes that run without MySQL, 164 cases:

| Class | Cases | Covers |
|-------|-------|--------|
| `EmployeeLifeCyclePoliciesTest` | 35 | Rules for suspending, activating, terminating, approving and changing roles |
| `WorkItemServiceTest` | 17 | Work item rules |
| `ProjectServiceTest` | 15 | Project rules |
| `SprintServiceTest` | 14 | Sprint rules |
| `ProjectMemberServiceTest` | 13 | Membership rules |
| `CollaborationServiceTest` | 11 | Comment, notification and history rules |
| `FilterChainHttpTest` | 9 | Real HTTP: both filters only in the security chain and run once, order CORS, limit, JWT, exact limits, 429 body and `Retry-After`, forged `X-Forwarded-For` |
| `SecurityIntegrationTest` | 9 | JWT filter: missing, invalid, inactive and password-change cases |
| `DashboardServiceTest` | 7 | Dashboard rules |
| `ProjectPermissionServiceTest` | 6 | Permission matrix |
| `IsPrimeNumberTest` | 5 | Not related to WorkTrack, was there before |
| `LoginAttemptLimiterTest` | 4 | Counting and window of the limiter |
| `OpenApiContractTest` | 4 | `openapi.json` against routes, bodies, fields and public access |
| `ClientRateLimitFilterTest` | 3 | Address limit filter on its own, IPv6 networks |
| `DatabaseIntegrityConstraintTest` | 3 | Database constraints on H2 |
| `JWTServiceTest` | 2 | Creating and checking tokens |
| `TrustedProxyHttpTest` | 2 | Real HTTP behind a trusted proxy: clients counted separately, forged values ignored |
| `SprintConcurrencyIntegrationTest` | 1 | Two parallel sprint starts on H2 |
| `StaffDashboardMetricsIntegrationTest` | 1 | Staff figures on H2 |
| `UnknownAccountTimingTest` | 1 | An unknown email costs the same password check |
| `UntrustedProxyHttpTest` | 1 | Real HTTP: forwarded address from an untrusted sender is ignored |
| `WorktrackBackendApplicationTests` | 1 | The application starts |

Earlier branches, with MySQL set. None had a failed or skipped test:

| Branch | Tests run |
|--------|----|
| `review/phase1-migrations-frozen` | 283 |
| `review/phase2-projects` | 260 |
| `review/phase3-membership` | 290 |
| `review/phase4-work-items` | 317 |
| `review/phase5-sprints` | 366 |
| `review/phase6-collaboration` | 382 |
| `review/phase7-dashboards` | 400 |

Phase 2 shows fewer tests than `review/phase1-migrations-frozen`, because that branch received more preflight and adoption tests later.

`OpenApiContractTest` compares `openapi.json` with the routes, bodies, fields and public access of the application, without MySQL. In addition every answer received in the MySQL API tests is checked against it: status, field names, types and allowed values. All operations are called successfully at least once. After adding a route or a field, change `openapi.json` as well.

Not tested: case 1 with a history that grew naturally (the test rewrites the checksums of a real history, because MySQL cannot produce one), macOS (`lower_case_table_names=2`), other MySQL versions and MariaDB. The `mysql --force` step was tried once by hand with the MySQL 8.0.46 client; the tests run the same statements through JDBC.

All 434 tests also pass on a Java 17.0.21 runtime. Not tested: any existing WorkTrack database and a real reverse proxy. On macOS most of `FilterChainHttpTest` is skipped, because it needs more loopback addresses.

---

## PRODUCTION READINESS

Not ready for production until every row is done. Nothing below may be dropped without the owner's decision.

| Requirement | Status |
|-------------|--------|
| A password change ends every earlier token of that account at once | Done in Phase 1. Tokens carry a keyed fingerprint of the password hash, checked on every request |
| Login rate limit per account | Done in Phase 1. 10 attempts per 15 minutes, then 429 `TOO_MANY_LOGIN_ATTEMPTS` with `Retry-After`. Also covers the current password in a password change |
| Login limit shared between instances | Open, **required before running more than one instance**. It needs a new table (a new migration) or a shared cache, which is the owner's choice. Counts are in memory, so each instance has its own and a restart clears them |
| Rate limit per client address, for login and registration | Done in Phase 8. Behind a proxy set `WORKTRACK_FORWARD_HEADERS_STRATEGY` and `SERVER_TOMCAT_REMOTEIP_INTERNALPROXIES`, otherwise all clients count as one |
| Login answers faster for an unknown email than for a known one | Done in Phase 8 |
| Tokens issued before a suspension stay invalid after activation through the API | Open, needs the owner's decision. Today only a password change ends them |
| Health check for a load balancer | Open. `GET /check-health/Health` needs a token, so use a TCP check or decide to make it public |
| Swagger page loads its files from cdn.jsdelivr.net | Open. Block `/swagger-ui*` in production or host the files |
| HTTPS, backups and monitoring | Open. Not part of this repository |
| Migration strategy carried out on every environment | Open. See "Migration strategy" |

Details and limitations are in "Authentication behavior".

---

## RULES CONFIRMED ON 2027-01-01

| Topic | Rule | Status |
|-------|------|--------|
| Admin lifecycle scope | Any Staff in the same workspace. Registration approval and rejection stay limited to workspace and department | Implemented |
| Ineligible HOD | Assignment is kept, approvals are blocked until a Super-Admin appoints an eligible HOD | Implemented |
| Permanent Super-Admin | Cannot be suspended, activated, terminated or given another role by another one. Recovery is described in "Permanent Super-Admin recovery". A leftover permanent record grants nothing without the Active status and Super-Admin role, and blocks promotion to Super-Admin | Implemented |
| Re-registration | Allowed after rejection; history kept; one Pending registration and one account per email | Implemented |
| Project OWNER | Granted or removed by an OWNER, scoped Admin or Super-Admin. Last active OWNER protected, atomic transfer, recorded in activity | Implemented in Phase 3 |
| CONTRIBUTOR | Changes only items assigned to them and submits for review. Completion needs an authorized reviewer | Implemented in Phase 4 |
| Completed and cancelled projects | Read-only, history stays visible | Project details and membership in Phase 2, the rest in Phases 4, 5 and 6 |

## API CHANGES IN PHASE 1 (for the frontend)

- Every error now has the same JSON body: `timestamp`, `status`, `code`, `message`, `path`, `fieldErrors`. Most used to be plain text or an empty 401.
- Inactive workspace or department, full department, and missing or ineligible HOD now return 409 (they were 403 or 404).
- Approving a registration that is no longer Pending returns 409 (it was 403). Someone without authority over it gets 403 whatever its state.
- Suspending, activating or terminating without authority returns the same 403 whatever the state of the employee. An authorized actor still gets 403 "Invalid lifecycle transition" for an invalid change.
- A token of an employee without a login record returns 401 `INVALID_TOKEN`.
- A required password change returns 403 with code `PASSWORD_CHANGE_REQUIRED`.
- After `POST /login/change-password` (still 204) the token used for it stops working. The client must sign in again with the new password. Tokens issued before this release stop working once.
- `POST /login` and `POST /login/change-password` can return 429 with code `TOO_MANY_LOGIN_ATTEMPTS` and a `Retry-After` header in seconds.
- Creating a work item directly in a sprint needs permission to manage sprints, and the sprint must be open and in the same project.

## API CHANGES IN PHASE 2 (for the frontend)

- New: `GET /projects/mine?status=` lists the projects the caller is an active member of, as `{ project, myRole }`, for every system role.
- New: `GET /admin/registrations?status=Pending&workspaceId=&departmentId=` lists applications. An Admin sees their own workspace and department, a Super-Admin sees all, Staff get 403. Birth date and gender are not included.
- `PUT /projects/{id}` now also works for the project's OWNER and MANAGER. A blank name is rejected.
- The target end date must not be before the start date. The actual completion date must not be in the future or before the start date. Both give 400 `INVALID_REQUEST`.
- Completing a project fills `actualCompletionDate` with today, unless a date was entered before. Cancelling clears it.
- Any change to a COMPLETED or CANCELLED project or its members returns 409 `PROJECT_CLOSED`, for everyone.
- Closing a project that has an active sprint returns 409 `PROJECT_HAS_ACTIVE_SPRINT`.
- The activity history now contains `PROJECT_CREATED`, `PROJECT_UPDATED` and `PROJECT_STATUS_CHANGED`. For `_UPDATED` entries `oldValue` and `newValue` are JSON objects with only the changed fields, cut at 500 characters per value. For the others they are plain text.
- An unknown `sort` field returns 400 on every list.

## API CHANGES IN PHASE 3 (for the frontend)

- Granting or removing OWNER needs an OWNER, an Admin in scope or a Super-Admin. Everyone else gets 403, including a MANAGER promoting themselves.
- Removing or demoting the last active OWNER returns 409 `LAST_PROJECT_OWNER`, for everyone. An owner whose account is suspended or terminated does not count as active.
- New: `POST /projects/{id}/members/transfer-ownership` with `{ newOwnerEmpId, currentOwnerEmpId?, previousOwnerRole? }`. Both roles change together or not at all. `currentOwnerEmpId` defaults to the caller, `previousOwnerRole` to MANAGER. The new owner must already be a member. It returns the new and the previous owner.
- New: `GET /projects/{id}/members/me/permissions` returns the caller's role, the granted permissions, `canManageOwners`, `canChangeProjectStatus` and `readOnly`. It also works for an Admin or Super-Admin who is not a member. Use it to decide which buttons to show. The server checks every request again.
- The activity history contains `MEMBER_ADDED`, `MEMBER_ROLE_CHANGED` and `MEMBER_REMOVED` with the old and new role.

Permission matrix. An Admin in the project's department and every Super-Admin have all of them.

| Permission | OWNER | MANAGER | CONTRIBUTOR | VIEWER |
|------------|-------|---------|-------------|--------|
| View project, reports, and comment | Yes | Yes | Yes | Yes |
| Create work items | Yes | Yes | Yes | No |
| Edit project details | Yes | Yes | No | No |
| Add, remove and change other members | Yes | Yes | No | No |
| Grant or remove OWNER, transfer ownership | Yes | No | No | No |
| Assign work items, manage backlog and sprints, review work | Yes | Yes | No | No |
| Change project status | No | No | No | No |

## API CHANGES IN PHASE 4 (for the frontend)

- A CONTRIBUTOR edits and moves only items assigned to them. Having reported an item is no longer enough. Everyone else's items give 403.
- Completing an item, or reopening a completed one, needs the review permission: OWNER, MANAGER, Admin in scope or Super-Admin. The assignee moves it to `IN_REVIEW`. Cancelling needs OWNER, MANAGER or higher.
- An assignee must be an active project member with role CONTRIBUTOR or higher, or an Admin of the department. Anyone else gives 400.
- When a member leaves the project or becomes VIEWER, their open items become unassigned. Finished items keep their assignee.
- Creating items at the same moment no longer fails with 409. Numbers are unique and without gaps.
- `GET /projects/{id}/work-items` has new filters: `q` searches title, key and description, and there are `unassigned=true`, `reporterEmpId` and `overdue=true`.
- `PUT /projects/{id}/work-items/{itemId}` has a new field `clear`, a list of fields to empty: `description`, `estimationPoints`, `parentId`, `acceptanceCriteria`, `startDate`, `dueDate`. Null still means "leave unchanged".
- The due date must not be before the start date. Description and acceptance criteria are limited to 16,000 characters.
- Reopening an item whose sprint is closed moves it back to the backlog.
- Every change in a closed project returns 409 `PROJECT_CLOSED`.
- The activity history contains `ITEM_CREATED`, `ITEM_UPDATED`, `ITEM_STATUS_CHANGED` and `ITEM_ASSIGNED`.

---

## ORIGINAL TESTS CHANGED IN PHASES 2 TO 8

Only where a confirmed rule changed the behavior. New constructor parameters also needed new mocks in some test classes, without touching their assertions.

| Test | Change | Reason |
|------|--------|--------|
| `WorkItemServiceTest.updateWorkItem_byReporter_success` | Now uses the assignee. A new test checks that a reporter who is not assigned is refused | Owner's rule for CONTRIBUTOR |

## API CHANGES IN PHASE 5 (for the frontend)

- New: `GET /projects/{id}/sprints/{sprintId}/report` for everyone who may view reports (all project members, Admin in scope, Super-Admin). It returns `sprint`, `finalFigures` and `figures` with item counts, points and `unfinishedMovedToSprintId`. Of a closed sprint the figures are those stored when it was closed (`finalFigures: true`) and never change. Otherwise they are counted now.
- Cancelling a sprint returns only unfinished items to the backlog. Completed and cancelled items stay in it.
- A completed or cancelled item cannot be added to a sprint (400). If one item of a request is refused, none is added. At most 200 items per request.
- Items cannot be removed from a closed sprint (400).
- Closing a sprint twice, also at the same moment, gives 422 `INVALID_SPRINT_STATE_TRANSITION` for the second call.
- Every sprint change in a closed project returns 409 `PROJECT_CLOSED`.
- The sprint goal is limited to 16,000 characters.
- The activity history contains `SPRINT_CREATED`, `SPRINT_UPDATED`, `SPRINT_STARTED`, `SPRINT_COMPLETED`, `SPRINT_CANCELLED` and, for each item, `ITEM_SPRINT_CHANGED`.

## API CHANGES IN PHASE 6 (for the frontend)

- People are notified about: an item assigned to them or taken from them, every status change of their item by someone else, a review request (OWNER and MANAGER), a comment on their item, a mention, a started or closed sprint (all members), joining a project and a changed project role. Nobody is notified about their own actions. Only active people who can open the project at that moment receive anything.
- Mention someone with `@` and the employee id, for example `@EM000123`, in any letter case. At most 20 people per comment. People without access to the project are ignored without a message.
- Every comment change in a closed project returns 409 `PROJECT_CLOSED`. Comments stay readable.
- An unknown notification, or one of somebody else, gives 404 `NOTIFICATION_NOT_FOUND` (was 400).
- Comments and notifications have a stable order, also within the same second.
- The activity history contains `COMMENT_ADDED`, `COMMENT_EDITED` and `COMMENT_DELETED`, without the text of the comment.

## API CHANGES IN PHASE 7 (for the frontend)

All lists are paged by the database. Existing dashboard fields keep their names.

| Endpoint | For | Content |
|----------|-----|---------|
| `GET /dashboards/staff/work-items?scope=ASSIGNED` (or `REPORTED`, `REVIEW`) | Everyone | Own items over all accessible projects. `REVIEW` are items waiting for a review this person may do |
| `GET /dashboards/staff/activity` | Everyone | History of all projects the person can open |
| `GET /dashboards/department/{workspaceId}/{deptId}/work-items` | Admin of the department, Super-Admin | For example `status=BLOCKED`, `overdue=true`, `status=IN_REVIEW` |
| `GET /dashboards/employees?workspaceId&deptId&q` | Admin, Super-Admin | The page People. Without filters a Super-Admin finds everybody, also those without a department, and an Admin finds the people of their own departments. Each person comes with their departments. An Admin never sees departments or work outside their own |
| `GET /dashboards/department/{workspaceId}/{deptId}/employees` | Same | Open, in review, blocked, overdue and completed items per employee |
| `GET /dashboards/department/{workspaceId}/{deptId}/sprints` | Same | Progress of the active sprints, next end date first |
| `GET /dashboards/department/{workspaceId}/{deptId}/activity` | Same | History of the department's projects |
| `GET /dashboards/super-admin/departments` | Super-Admin | One line per department with its head, open projects, active sprints, blocked, overdue and waiting items |

- The work item lists accept the filters of `GET /projects/{id}/work-items`. They leave out completed and cancelled projects unless `includeClosedProjects=true`.
- New fields: `pendingReviewsCount` on the department and Super-Admin dashboards, `myPendingReviewsCount` on the staff dashboard.
- Blocked and overdue counts no longer include items in completed or cancelled projects.
- Personal counts no longer include items of projects the person cannot open any more.

## API CHANGES IN PHASE 8 (for the frontend)

- `GET /api-docs` now describes all 74 operations with their fields, allowed values, errors and defaults. The tests compare it with the real routes and answers. The guide for the frontend is `docs/FRONTEND_INTEGRATION.md`.
- New: `GET /me` returns the own employee id, role, name and departments. An Admin needs it to open the department dashboard.
- `POST /login` and `POST /register` can return 429 `TOO_MANY_REQUESTS` with `Retry-After`, when too many requests come from one address.

---

## API CHANGES WITH THE NAMES OF COLLEAGUES

- New: `GET /projects/{id}/members/people` returns `{ empId, firstName, lastName }` for everyone whose employee id appears in the project: members, also former ones, its creator, reporters, assignees, authors of comments and whoever is in the history. It needs the same right as the project itself, so nobody learns of a person whose id they could not see already.
- `GET /dashboards/department/{workspaceId}/{deptId}/employees` also returns `firstName` and `lastName`, and `GET /dashboards/super-admin/departments` also returns `departmentHeadFirstName` and `departmentHeadLastName`.
- An account without a registration, such as the first Super-Admin, has no name. The fields are null, and the frontend shows the employee id.
- Nothing else changed. Texts of the history and of notifications still contain employee ids, which the frontend replaces when it shows them. There is no migration.

---

## API CHANGES WITH THE PASSWORD RESET

Chosen by the owner on 2027-01-01 ("option A").

- New: `POST /employee-action/reset-password/{empId}` returns `{ empId, workEmail, temporaryPassword }`. The temporary password appears only in this answer. Only its BCrypt hash is stored, and it is not logged.
- Allowed for the same people as suspending: an Admin for Staff of their own department, a Super-Admin for Staff and Admins, a Permanent Super-Admin also for other Super-Admins who are not permanent. Nobody can reset their own password this way, and nobody that of a Permanent Super-Admin.
- The old password and every token stop working at once. The employee must choose an own password at the next sign-in, and finds a notification that names who did it. Used up sign-in attempts of the account are cleared.
- A suspended account can be reset and stays suspended. This is the way to end its old tokens before it is activated again. A terminated account gives 403.
- `POST /login/change-password` now locks the login row, so that someone who knows the old password cannot undo a reset at the same moment.
- There is no migration and no new dependency. Since "API changes with departments and rollback" every reset is also in the audit log, without the password.

---

## API CHANGES WITH THE DASHBOARD

Asked for by the owner on 2027-01-01. There is no migration: `RETIRED` is a new value in the existing text column `project.status`.

- New: `GET /portfolio/summary` (figures, health of the running projects, work added and finished per week), `GET /portfolio/projects` (projects with lead, team, work done and left, and health, with filters and order) and `GET /audit-log` (every recorded change, with filters). All three show a caller exactly the projects that the caller could already open: everything for a Super-Admin, the own departments for an Admin, the own projects for Staff.
- Health of a running project, the first that fits: `LATE` (target end date passed), `BEHIND` (the finished share of the work is at least 20 points below the share of time that has passed), `AT_RISK` (blocked or overdue items), `ON_TRACK`.
- New project status `RETIRED`, the owner's choice instead of deleting: `ACTIVE` to `RETIRED`, and back to `ACTIVE` or to `CANCELLED`. An Admin in scope or a Super-Admin does it. A retired project can only be read, and its items are not counted as open. Projects are never deleted.
- While a department is not `Active`, its projects rest: every change gives 409, and their items are not counted as open. They can be retired or cancelled, and continue when the department is active again. `GET /projects/{id}/members/me/permissions` names the reason in `departmentInactive`. A Super-Admin changes the state on the page of the department, see below.
- `myItemsByStatus` and `myAssignedItems` of `GET /dashboards/staff` no longer count unfinished items of projects that are not in use. Before, they were higher than the lists next to them.
- Budgets are not shown. Only `department.budget` exists. Warning about a project that runs out of budget needs a budget per project and recorded spending, so a migration.

---

## API CHANGES WITH DEPARTMENTS AND ROLLBACK

Asked for by the owner on 2027-01-01.

**Migration V10** adds five empty columns to `activity_logs`: `ip_address`, `workspace_id`, `dept_id`, `undo_value` (the full earlier values of an edit, when the shown ones were shortened) and `rollback_of` (unique). It is one statement, changes no row and removes nothing. With Flyway enabled it runs at the next start. All columns may stay empty, so nothing has to be filled in.

- New, only for a Super-Admin: `POST /admin/workspaces/{w}/departments`, `PUT .../{deptId}` (name, capacity, budget) and `PATCH .../{deptId}/status` (`Active`, `Inactive`). A department is never deleted and its code never changes. `GET /dashboards/super-admin/departments` also returns `status`, `capacity`, `budget` and `restingProjects`.
- New: `POST /audit-log/{entryId}/rollback` undoes one action. Conditions: less than 24 hours old, not rolled back yet, the thing still has the value that the action gave it, and the caller is an Admin of the department or a Super-Admin who may also do the opposite action. Changes of departments and roles need a Super-Admin. Otherwise 403, 404 `AUDIT_ENTRY_NOT_FOUND` or 409 `ROLLBACK_NOT_POSSIBLE` with the reason.
- A rollback never changes or removes an entry. It writes a new one, whose `rollbackOf` names the entry it undid. Created projects, items and sprints become cancelled and a created department inactive. Closing a sprint is undone with the items that left it (`SPRINT_REOPENED`).
- Not possible: approving (the account exists and its password was handed over) and rejecting an application (final), terminating (final by rule), resetting a password (the old one is not kept), comments (their text is never in the history), reopening a sprint (complete or cancel it again).
- The audit log now also records departments and people: created, changed, active or inactive, head, approved, rejected, suspended, activated, terminated, role, password reset. A Super-Admin sees all, an Admin those of their departments, Staff none. Such an entry has no project. In the table its `project_id` is 0, because that column must not be empty.
- Every entry has the IP address of the request, except entries from before V10. It is `request.getRemoteAddr()`, so the remarks about a trusted proxy under "Production readiness" apply. On a PC that runs the backend itself it is `127.0.0.1` or `::1`. Only an Admin in scope or a Super-Admin sees it. An IP address is personal data; how long entries are kept is not decided.
- The frontend shows audit times in Indian time with seconds, for every reader, and its day filters use Indian days. The API still sends UTC.

---

## API CHANGES WITH WORKSPACES

Asked for by the owner on 2027-01-02: what the application offers comes from the database and is managed on screen. There is no migration.

- New, only for a Super-Admin: `GET` and `POST /admin/workspaces`, `PUT /admin/workspaces/{id}` (name, city, state, country, address, headquarters) and `PATCH .../{id}/status` (`Active`, `Inactive`). A workspace is never deleted. A name that is taken, whatever its capitals, gives 409 `DUPLICATE_WORKSPACE`. Only the service checks this, so two requests at the same moment could both pass.
- **While a workspace is inactive, all its departments and projects rest**, as if each department were inactive. The departments keep their own status, so one that was inactive before stays inactive afterwards.
- **First Admin.** An approval needs a head, and a head must be an Admin of the workspace, so a new workspace could not start without the database. Now `POST /admin/workspaces/{id}/departments/{deptId}/first-admin` (first name, last name, work email) creates the account, makes the person head, and returns the temporary password once. It works only while the workspace has no active Admin, otherwise 409 `WORKSPACE_HAS_ADMIN`. Also, when a Super-Admin approves an application as Admin in such a workspace, that person becomes the head.
- The first-admin form does not ask for gender. `X` is stored.
- `GET /dashboards/super-admin/departments` also returns `workspaceStatus` and `headEligible`.
- The audit log records workspaces, and `EMPLOYEE_ADDED` for a first Admin. Creating, changing and closing a workspace can be rolled back by a Super-Admin. `EMPLOYEE_ADDED` cannot.
- Still fixed in the code, because rules depend on them: the system roles, project roles, statuses and priorities, and the gender options of the registration.

---

## API CHANGES WITH THE BOARD

**Migration V11** adds `work_items.board_position` (`BIGINT NOT NULL DEFAULT 0`). It changes no other value. Items that were never arranged all have 0 and keep the order in which they were created.

- `PUT /projects/{id}/work-items/{itemId}/place` with exactly one of `beforeItemId` and `afterItemId` puts an item directly before or after another one of the project, and answers 204. It needs `MANAGE_BACKLOG`. There is one order per project, used by the board and by the plan. A new item goes to the end.
- The order is not written to the audit log and does not change `updatedAt`. Changes of status and sprint are, as before.
- `GET /projects/{id}/work-items` has the filters `open` and `unplanned`, and returns `partsTotal` and `partsDone` for each item.
- `GET /projects/key-check?workspaceId&deptId&key` returns `projectKey`, `available` and `suggestion` (WEB is followed by WEB2), for those who may create a project there. The database still decides: `uq_project_key_workspace_dept` makes a key unique in one department. Two departments may use the same key, and the key of a closed project stays taken.

The colour of a card is calculated in `frontend/src/work/heat.ts` from priority, deadline and progress. Progress is the share of completed parts, or an estimate from the status for an item without parts. It is not stored.

### The way through a project

- A strip below the tabs of a project shows what comes next: add people, add cards, plan a sprint, assign, start. It is only for who may do all of it, disappears when a sprint with a full team runs, and can be hidden per browser.
- **People of a department get onto a project** in the tab People (the address is still `/members`): several at once from the department of the project. The list comes from `GET /projects/{id}/members/candidates?q=`: active people of the department who are not members, for everyone with `MANAGE_MEMBERS`. So Staff who manage a project see names and open work of that one department, which the owner agreed to.
- **People get onto a sprint through its cards.** There is no table for the team of a sprint: the team is everybody who has a card in it. Cards are assigned on the card, by dragging a person onto it, or for a whole sprint in "Assign people", which can also share out the unassigned cards by points. Requests go one by one through the existing routes, so each is in the audit log and is checked. A separate table would only be needed for a planned capacity per person, or for people without cards.
- Title, assignee, priority, due date and points are edited on the card. Everything else stays on the page of the item, which has a button back to the view it was opened from.
- **Who can be in a project:** only people whose account is active and who belong to exactly the workspace and department of the project. The server checks this when a member is added, gets another role or becomes the owner, and when a card is assigned (`ProjectMemberService.assertEligible`, `WorkItemService.resolveAndValidateAssignee`). Another department of the same workspace is refused too. A Super-Admin, or an Admin of the department, can open and manage the project without being in the list.
- **Who creates a project becomes its owner, also a Super-Admin who belongs to no department.** They manage it and cannot be given cards. `GET /projects/{id}/members` returns `inProjectDepartment` for this, and the board, the filters and "Assign people" leave such a person out (`canTakeWork` in `frontend/src/work/item.ts`). Refusals name people and departments instead of ids, but only people who already appear in the project.
- `GET /projects/{id}/members` also returns `employeeStatus`. Somebody who is suspended or terminated stays in the list with a mark and cannot be chosen for a card. **Their open cards stay with them** until somebody reassigns them or removes the person from the project.
- All project pages use the width of the top bar (`.project-area`). The line with the statuses is on the overview only, above what needs attention.

---

## DECISIONS TO CONFIRM

Made while the owner was away, always the more restrictive option that is easy to undo. None needs a database change to reverse.

| # | Choice | Why | How to reverse |
|---|--------|-----|----------------|
| P2-1 | Only an Admin in scope or a Super-Admin changes a project's status. OWNER and MANAGER edit details only | COMPLETED and CANCELLED are final, and this was already the rule for status changes | In `ProjectService.updateProjectStatus` check a project permission instead of `authorizeProjectWrite` |
| P2-2 | A project cannot be completed or cancelled while a sprint is active | The sprint could never be finished afterwards, because closed projects are read-only | Remove the `existsByProjectProjectIdAndState` check in the same method |
| P2-3 | A project may be completed with unfinished work items | No rule was given, and blocking could stop a legitimate closing | Add a count of unfinished items to the same check |
| P2-4 | History entries are saved in the same transaction as the change. If the entry cannot be written, the change is not made | An audit entry must never describe a change that did not happen, or miss one that did | Use `REQUIRES_NEW` again in `ActivityLogService` and `NotificationService` |
| P3-1 | A MANAGER may still add, remove and appoint other MANAGERs | The confirmed rules restrict only OWNER, and this worked before | In `ProjectMemberService` call `assertCanManageOwners` for MANAGER as well |
| P3-2 | The last-owner rule also holds for Admins and Super-Admins. They transfer the ownership instead | "The last active OWNER cannot be removed" was given without exceptions | Skip `assertNotLastOwner` for them |
| P3-3 | A suspended or terminated owner does not count as the remaining owner. Suspending the only owner is still possible; an Admin then transfers the ownership | Otherwise a project could be left with nobody able to act as owner | Remove the employee status from `countOtherActiveOwners` |
| P4-1 | A reviewer may complete an item assigned to themselves | The rule asks for an authorized reviewer, not for a second person | In `WorkItemService.updateStatus` refuse COMPLETED when the actor is the assignee |
| P4-2 | A reviewer may complete an item straight from IN_PROGRESS. The allowed steps are unchanged | It worked before, and only reviewers can do it now | Remove COMPLETED from the IN_PROGRESS line in `WorkItemStatus` |
| P4-3 | A CONTRIBUTOR cannot assign items, not even to themselves, and cannot edit an unassigned item they just created | Literal reading of "only items assigned to them" | Give CONTRIBUTOR `ASSIGN_WORK_ITEMS`, or allow the reporter in `WorkItemService.lockForChange` |
| P4-4 | Assignees must be project members. Before, anyone in the department was accepted, even without access to the project | The assignee could not open the item | Remove `assertCanWorkOnItems` from `resolveAndValidateAssignee` |
| P4-5 | Open items of someone who leaves are unassigned. Each one is in the history with the former assignee | Otherwise nobody notices that the work has stopped | Remove the `releaseItems` calls in `ProjectMemberService` |
| P4-6 | A parent can be completed while children are open | No rule was given | Check `findByParentId` in `updateStatus` |
| P5-1 | Cancelling a sprint keeps finished items in it. Before, all items went to the backlog | Finished work is not open work, and the sprint keeps its history | In `SprintService.close` move every item when the state is CANCELLED |
| P5-2 | Finished items cannot be planned into a sprint | The specification says "eligible backlog items" | Remove the `isFinished` check in `addWorkItemsToSprint` |
| P5-3 | The report figures of a closed sprint are stored in its history entry, without a new table. Sprints closed before Phase 5 show figures counted now (`finalFigures: false`) | No migration is needed | Add a table in a new migration and store them there |
| P6-1 | The history no longer stores the beginning of a comment. Entries written before this change keep it | A deleted comment stayed readable in the history | Pass the text to `CommentService.record` |
| P6-2 | A review request goes to OWNER and MANAGER members, not to every Admin and Super-Admin | They would be flooded. They find pending reviews on their dashboards | Add them in `ProjectNotifier.statusChanged` |
| P6-3 | Someone removed from a project gets no notification about it | They can no longer open the project | Send it in `ProjectMemberService.removeMember` without the access check |
| P6-4 | A MANAGER or OWNER may delete comments of others but not edit them | Already so before | In `CommentService` |
| P7-1 | Items in completed or cancelled projects are neither blocked nor overdue nor waiting for review | Nobody can change them any more | Remove `OPEN_PROJECT` from the queries in `WorkItemRepo` and `openOnly()` in `DashboardService` |
| P7-2 | `workloadByAssignee` still counts finished items, as before. The new employee list separates open and completed work | The field keeps its meaning for existing users | Change `countWorkloadByDepartment` |
| P8-1 | 100 logins per 15 minutes and 20 registrations per hour from one address | High enough for an office behind one address, low enough to stop trying one password on many accounts | The four `WORKTRACK_CLIENT_...` variables |
| P8-2 | `X-Forwarded-For` is ignored unless `WORKTRACK_FORWARD_HEADERS_STRATEGY=native` is set | Anyone could send that header and avoid the limit | Set the variable once a trusted proxy overwrites the header |
| F-1 | The sign-in lasts until the browser tab is closed, at most 2 hours | Safer on shared computers | Use `localStorage` in `frontend/src/auth/session.ts` |
| F-3 | The theme shows work as a line with stations, one fixed colour per status, in petrol and marigold, light and dark | The owner asked for a look of its own that lasts. Reasons and sources are in `docs/DESIGN.md` | Colours are the variables in `frontend/src/styles/tokens.css`, the line is `frontend/src/components/Track.tsx` |
| F-4 | After an approval the temporary password is shown once, in a dialog that closes only with a button | The API returns it a single time, and a lost one cannot be recovered | `Approve` in `frontend/src/pages/people/Applications.tsx` |
| F-5 | Colleagues appear by name. The id is added where people are chosen or managed, and when two people in a project have the same name | Names are limited to people whose id the viewer already sees, so no access is widened | Remove `/members/people` and the name fields of the two dashboard lists, or only change `frontend/src/work/names.ts` to return the id |
| F-6 | A suspended account can also get a new password, and a reset clears the used up sign-in attempts | It ends old tokens of a compromised account, and someone who forgot a password is often blocked already | In `EmployeeLifecyclePolicies.resetPassword` allow only `Active`, and remove `attemptLimiter.reset` in `EmployeeLifecycleService.resetPassword` |
| F-7 | A project counts as behind when its finished share is 20 points below the elapsed share of time | Smaller gaps are normal, because items finish in groups | `ProjectHealth.of` and the text in `frontend/src/work/health.ts` |
| F-8 | A project with an active sprint cannot be retired | The same rule as for completing and cancelling | `ProjectService.updateProjectStatus` |
| F-9 | Staff can read the audit log of their own projects, but have no entry for it in the navigation | They could already read the history of each of these projects | Refuse Staff in `PortfolioController` |
| F-10 | A rollback is refused when the same thing was changed again. The newer action is rolled back first | Otherwise a rollback could silently remove somebody else's later work | `expect` and `previous` in `RollbackService` |
| F-11 | A rollback can itself be rolled back for 24 hours | It is an ordinary action, and a mistaken rollback must be repairable | Refuse entries with `rollbackOf` in `RollbackService.rollBack` and `state` |
| F-12 | The capacity of a department cannot be set below the number of people who work there | The approval would otherwise meet an impossible state | `DepartmentAdminService.updateDepartment` |
| F-13 | Staff cannot roll back, not even an OWNER of the project, and see no IP addresses | The more restrictive reading. They can still do the opposite action by hand | `RollbackService.authorize` and `PortfolioService.getAuditLog` |
| F-2 | The registration offers Female, Male and Other as gender | The backend stores only the first letter, so free text would be lost | Change the list in `frontend/src/pages/Register.tsx` |
| P8-3 | Misspelled field names of the API stay (`departmantName`, `worspaceId`, `RegistrationUUID`, `Status`) | Renaming them would break an existing frontend | Rename them in the DTOs and `openapi.json` at the same moment as in the frontend |
| W-1 | A Super-Admin creates the first Admin of a workspace directly, without an application | Nobody could be approved there otherwise | Remove the route `first-admin` in `WorkspaceAdminController` |
| W-2 | An inactive workspace makes its departments and projects rest | Otherwise work would continue in a closed location | The workspace checks in `ProjectPermissionService.departmentInactive`, `ProjectScope.openOnly` and the queries of `WorkItemRepo`, `DashboardRepo` and `PortfolioRepo` |

How changes to one project are protected: every change locks the project row first (`ProjectPermissionService.lockOpenProject`), then reads what it depends on. Changes to the same project happen one after the other, other projects are not affected.

---

## FILE INVENTORY BEFORE PHASE 1 CORRECTIONS

### All Java source files confirmed on disk:
**auth/**:
- `Action.java`
- `AuthenticatedEmployeeDetails.java`
- `AuthorizableResource.java`
- `AuthorizationService.java`
- `CurrentEmployee.java`
- `EmployeeLifecyclePolicies.java` *(MODIFIED P3)*
- `JWTAuthFilter.java`
- `JWTService.java`
- `RegistrationApprovalContext.java`

**controller/**:
- `ActivityLogController.java` *(NEW P6)*
- `ApplicationStateController.java`
- `CommentController.java` *(NEW P6)*
- `DashboardController.java` *(NEW P7)*
- `DepartmentAdminController.java` *(NEW P1)*
- `DepartmentController.java`
- `EmployeeLifecycleController.java` *(MODIFIED P1)*
- `Login.java`
- `NotificationController.java` *(NEW P6)*
- `OpenApiController.java` *(NEW P8)*
- `ProjectController.java` *(NEW P2)*
- `ProjectMemberController.java` *(NEW P3)*
- `RegistrationController.java`
- `SprintController.java` *(NEW P5)*
- `WorkItemController.java` *(NEW P4)*
- `WorkspaceController.java`

**dto/**:
- `ActivityLogResponseDTO.java` *(NEW P6)*
- `ActiveDepartmentsWorkspaceDTO.java`
- `ActiveWorkspaceResponseDTO.java`
- `AddProjectMemberRequestDTO.java` *(NEW P3)*
- `AddWorkItemsToSprintRequestDTO.java` *(NEW P5)*
- `ApprovalRequestDTO.java`
- `AssignDeptHeadRequestDTO.java` *(NEW P1)*
- `AssignWorkItemRequestDTO.java` *(NEW P4)*
- `ChangePasswordRequestDTO.java`
- `ChangeRoleRequestDTO.java` *(NEW P1)*
- `ChangeWorkItemStatusRequestDTO.java` *(NEW P4)*
- `CommentResponseDTO.java` *(NEW P6)*
- `CompleteSprintRequestDTO.java` *(NEW P5)*
- `CreateCommentRequestDTO.java` *(NEW P6)*
- `CreateProjectRequestDTO.java` *(NEW P2)*
- `CreateSprintRequestDTO.java` *(NEW P5)*
- `CreateWorkItemRequestDTO.java` *(NEW P4)*
- `DepartmentDashboardDTO.java` *(NEW P7)*
- `DepartmentResponseDTO.java` *(NEW P1)*
- `EmployeeCreationDTO.java`
- `InAppNotificationResponseDTO.java` *(NEW P6)*
- `LoginRequestDTO.java`
- `LoginResponseDTO.java`
- `ProjectMemberResponseDTO.java` *(NEW P3)*
- `ProjectMetricsDTO.java` *(NEW P7)*
- `ProjectResponseDTO.java` *(NEW P2)*
- `ProjectStatusUpdateDTO.java` *(NEW P2)*
- `RegistrationDTO.java`
- `RegistrationResponseDTO.java`
- `RegistrationTrackingResponseDTO.java`
- `SprintResponseDTO.java` *(NEW P5)*
- `StaffDashboardDTO.java` *(NEW P7)*
- `SuperAdminDashboardDTO.java` *(NEW P7)*
- `UpdateCommentRequestDTO.java` *(NEW P6)*
- `UpdateMemberRoleRequestDTO.java` *(NEW P3)*
- `UpdateProjectRequestDTO.java` *(NEW P2)*
- `UpdateSprintRequestDTO.java` *(NEW P5)*
- `UpdateWorkItemRequestDTO.java` *(NEW P4)*
- `WorkItemResponseDTO.java` *(NEW P4)*

**entity/**:
- `ActivityLog.java` *(NEW P6)*
- `ApproveRegistrationDTO.java`
- `Department.java`
- `DepartmentWorkspace.java`
- `Employee.java`
- `EmployeeActionDTO.java`
- `EmpWorkspace.java`
- `EmpWorkspaceId.java`
- `InAppNotification.java` *(NEW P6)*
- `Login.java`
- `PermanentSuperAdmin.java`
- `Project.java` *(NEW P2)*
- `ProjectMember.java` *(NEW P3)*
- `ProjectMemberRole.java` *(NEW P3)*
- `ProjectPermission.java` *(NEW P3)*
- `Registration.java`
- `Sprint.java` *(NEW P5)*
- `SprintState.java` *(NEW P5)*
- `WorkItem.java` *(NEW P4)*
- `WorkItemComment.java` *(NEW P6)*
- `WorkItemPriority.java` *(NEW P4)*
- `WorkItemStatus.java` *(NEW P4)*
- `WorkItemType.java` *(NEW P4)*
- `Workspace.java`

**event/**:
- `ProjectActivityEvent.java` *(NEW P6 — Domain Event)*

**exceptionhandler/**:
- `AccountDeactivated.java`
- `ActiveSprintExistsException.java` *(NEW P5)*
- `ApiError.java`
- `CommentNotFoundException.java` *(NEW P6)*
- `DepartmentCapacityExceeded.java`
- `DepartmentHeadInEligible.java`
- `DepartmentHeadNotDefined.java`
- `DepartmentIsInactiveException.java`
- `DepartmentNotFoundException.java`
- `DuplicateMembershipException.java` *(NEW P3)*
- `DuplicateProjectKeyException.java` *(NEW P2)*
- `DuplicateRegistrationException.java`
- `EmployeeExpiredException.java`
- `EmployeeNotFoundException.java`
- `GlobalExceptionHandler.java` *(MODIFIED P1, P2, P3, P4, P5, P6)*
- `IncorrectPassword.java`
- `InvalidHierarchyException.java` *(NEW P4)*
- `InvalidProjectStatusTransitionException.java` *(NEW P2)*
- `InvalidRegistrationStateException.java`
- `InvalidRoleException.java`
- `InvalidSprintStateTransitionException.java` *(NEW P5)*
- `InvalidWorkItemStatusTransitionException.java` *(NEW P4)*
- `LoginNotFound.java`
- `ProjectMemberNotFoundException.java` *(NEW P3)*
- `ProjectNotFoundException.java` *(NEW P2)*
- `RegistrationNumberNotFoundException.java`
- `SprintNotFoundException.java` *(NEW P5)*
- `WorkItemNotFoundException.java` *(NEW P4)*
- `WorkspaceIsInactiveException.java`
- `WorkspaceNotFound.java`

**repository/**:
- `ActivityLogRepo.java` *(NEW P6)*
- `DepartmentRepo.java`
- `EmployeeRepo.java`
- `EmployeeWorkspaceRepo.java`
- `InAppNotificationRepo.java` *(NEW P6)*
- `LoginRepo.java`
- `PermanentSuperAdminRepo.java`
- `ProjectMemberRepo.java` *(NEW P3)*
- `ProjectRepo.java` *(NEW P2, MODIFIED Review P2)*
- `RegistrationRepo.java`
- `SprintRepo.java` *(NEW P5)*
- `WorkItemCommentRepo.java` *(NEW P6)*
- `WorkItemRepo.java` *(NEW P4, MODIFIED P7 & Review P4)*
- `WorkspaceRepo.java`
- `projection/AssigneeCountProjection.java` *(NEW P7)*
- `projection/StatusCountProjection.java` *(NEW P7)*
- `projection/TypeCountProjection.java` *(NEW P7)*

**security/**:
- `SpringSecurity.java` *(MODIFIED P1, P8, Review P5)*
- `TemporaryPasswordGenerator.java`

**service/**:
- `ActivityLogService.java` *(NEW P6)*
- `ApplicationStateService.java`
- `CommentService.java` *(NEW P6)*
- `DashboardService.java` *(NEW P7, MODIFIED Review P4)*
- `DepartmentAdminService.java` *(NEW P1)*
- `DepartmentService.java`
- `EmployeeLifecycleService.java` *(MODIFIED P1 — changeRole + save fix)*
- `LoginService.java`
- `NotificationService.java` *(NEW P6)*
- `ProjectMemberService.java` *(NEW P3)*
- `ProjectPermissionService.java` *(NEW P3)*
- `ProjectService.java` *(NEW P2, MODIFIED P3)*
- `RegistrationService.java`
- `SprintService.java` *(NEW P5, MODIFIED Review P2)*
- `WorkItemService.java` *(NEW P4)*
- `WorkspaceService.java`

**resources/**:
- `application.properties` *(uses `WORKTRACK_DB_URL`, `WORKTRACK_DB_USERNAME`, `WORKTRACK_DB_PASSWORD`, `WORKTRACK_JWT_SECRET`, `WORKTRACK_CORS_ORIGINS`; Flyway enabled)*
- `static/openapi.json` *(NEW P8)*
- `db/migration/V1__initial_schema.sql` *(NEW P1)*
- `db/migration/V2__add_project_table.sql` *(NEW P2)*
- `db/migration/V3__add_project_member_table.sql` *(NEW P3)*
- `db/migration/V4__add_work_item_table.sql` *(NEW P4)*
- `db/migration/V5__add_sprint_table.sql` *(NEW P5)*
- `db/migration/V6__add_collaboration_tables.sql` *(NEW P6)*
- `db/migration/V7__add_composite_foreign_keys.sql` *(NEW Review P1)*
- `db/migration/V8__add_active_sprint_constraint.sql` *(NEW Review P2)*

**test/** (14 test classes):
- `authorization/EmployeeLifeCyclePoliciesTest.java` *(MODIFIED P1, Review P3 — 19 unit tests)*
- `collaboration/CollaborationServiceTest.java` *(NEW P6 — 11 unit tests)*
- `dashboard/DashboardServiceTest.java` *(NEW P7, MODIFIED Review P4 — 7 unit tests)*
- `dashboard/StaffDashboardMetricsIntegrationTest.java` *(NEW Review P4)*
- `integrity/DatabaseIntegrityConstraintTest.java` *(NEW Review P1)*
- `isprimenumbertest/IsPrimeNumberTest.java`
- `project/ProjectMemberServiceTest.java` *(NEW P3 — 13 unit tests)*
- `project/ProjectPermissionServiceTest.java` *(NEW P3 — 6 unit tests)*
- `project/ProjectServiceTest.java` *(NEW P2 — 15 unit tests)*
- `security/SecurityIntegrationTest.java` *(NEW P8, MODIFIED Review P5 — 8 integration tests)*
- `sprint/SprintConcurrencyIntegrationTest.java` *(NEW Review P2)*
- `sprint/SprintServiceTest.java` *(NEW P5 — 14 unit tests)*
- `workitem/WorkItemServiceTest.java` *(NEW P4 — 16 unit tests)*
- `WorktrackBackendApplicationTests.java`
- `test/resources/application.properties` *(H2 `MODE=MySQL`, `spring.flyway.enabled=false`)*

---

## PHASE 1 & 2 SUMMARY (COMPLETED ✅)

### Phase 1 Live Endpoints:
| Method | Path | Auth | Notes |
|--------|------|------|-------|
| POST | `/employee-action/change-role/{empId}` | JWT | Body: `{"requestedRole":"Admin"}` |
| PUT | `/admin/workspaces/{wId}/departments/{deptId}/head` | JWT | Assign HOD — Super-Admin only |
| DELETE | `/admin/workspaces/{wId}/departments/{deptId}/head` | JWT | Clear HOD — Super-Admin only |

### Phase 2 Live Endpoints:
| Method | Path | Auth | Notes |
|--------|------|------|-------|
| POST | `/projects` | JWT | Create project — Admin(scoped) or Super-Admin |
| GET | `/projects/{projectId}` | JWT | Get one project |
| GET | `/workspaces/{wId}/departments/{deptId}/projects` | JWT | List by dept (paginated) |
| GET | `/workspaces/{wId}/projects` | JWT | List all in workspace — Super-Admin only |
| PUT | `/projects/{projectId}` | JWT | Update metadata |
| PATCH | `/projects/{projectId}/status` | JWT | Status transition (DRAFT->ACTIVE->COMPLETED/CANCELLED) |

---

## PHASE 3 — PROJECT MEMBERSHIP & PERMISSION ENGINE (NEXT)

### Business Rules (Spec Section 11)
- Do not rely solely on global Employee roles for project access; introduce explicit Project Membership.
- ProjectMember relationship attributes:
  - `project` (ManyToOne to Project)
  - `employee` (ManyToOne to Employee numeric PK)
  - `role`: Project-scoped role (`OWNER`, `MANAGER`, `CONTRIBUTOR`, `VIEWER`)
  - `status`: `ACTIVE`, `REMOVED` (soft delete to preserve audit history)
  - `addedByEmpId`: String (business empId of the actor)
  - `createdAt`, `updatedAt`: Timestamps
- Uniqueness constraint: `(project_id, employee_id)` to prevent duplicate active memberships.
- Eligibility: Only active employees belonging to the **same workspace and department** as the project can be added.
- Permission Matrix:
  - **OWNER**: Full control (view, edit metadata, manage members, work items, sprints, reports, delete/archive).
  - **MANAGER**: Manage members, create/update all work items, sprints, view reports, comment.
  - **CONTRIBUTOR**: View project, create work items, update own work items, change status, comment.
  - **VIEWER**: View project, view work items, comment.
- Centralized Project Permission Evaluation:
  - Super-Admin: Bypasses project-level membership checks.
  - Admin: Scoped by authorized department; has managerial authority within that department.
  - Staff: MUST have an active `ProjectMember` record granting the specific required permission.
  - Staff permissions NEVER elevate to global Admin/Super-Admin actions.

### Phase 3 Step Tracker (COMPLETED ✅ — Build: 55/55 Tests Passing)

| Step | What | Target File | Status |
|------|------|-------------|--------|
| 3.1 | `ProjectMemberRole` enum | `registration/entity/ProjectMemberRole.java` | ✅ Done |
| 3.2 | `ProjectPermission` enum | `registration/entity/ProjectPermission.java` | ✅ Done |
| 3.3 | `ProjectMember` entity | `registration/entity/ProjectMember.java` | ✅ Done |
| 3.4 | `ProjectMemberRepo` repository | `registration/repository/ProjectMemberRepo.java` | ✅ Done |
| 3.5 | `ProjectPermissionService` engine | `registration/service/ProjectPermissionService.java` | ✅ Done |
| 3.6 | DTOs (AddMember, UpdateRole, Response) | `registration/dto/ProjectMemberDTOs...` | ✅ Done |
| 3.7 | Exceptions (`DuplicateMembershipException`, etc.) | `registration/exceptionhandler/...` | ✅ Done |
| 3.8 | `ProjectMemberService` implementation | `registration/service/ProjectMemberService.java` | ✅ Done |
| 3.9 | `ProjectMemberController` REST APIs | `registration/controller/ProjectMemberController.java` | ✅ Done |
| 3.10 | Update `ProjectService` to enforce permissions | `registration/service/ProjectService.java` | ✅ Done |
| 3.11 | Flyway migration `V3__add_project_member_table.sql` | `src/main/resources/db/migration/V3...` | ✅ Done |
| 3.12 | `ProjectMemberServiceTest` unit tests & build verify | `src/test/java/.../ProjectMemberServiceTest.java` | ✅ Done (55/55 Tests Passing) |

### Endpoints live after Phase 3:
| Method | Path | Auth | Purpose |
|--------|------|------|---------|
| POST | `/projects/{projectId}/members` | JWT | Add member to project |
| GET | `/projects/{projectId}/members` | JWT | List project members (paginated) |
| GET | `/projects/{projectId}/members/me` | JWT | Get current user's membership in project |
| PUT | `/projects/{projectId}/members/{memberId}/role` | JWT | Update member project role |
| DELETE | `/projects/{projectId}/members/{memberId}` | JWT | Soft remove member from project |

---

## PHASE 4 — WORK MANAGEMENT / WORKITEMS & BACKLOG (NEXT)

### Business Rules (Spec Section 12)
- Generic hierarchical WorkItem entity covering:
  - `MISSION` (Level 1 - top level)
  - `CAPABILITY` (Level 2 - under Mission)
  - `USER_OUTCOME` (Level 3 - under Capability)
  - `WORK_ITEM` (Level 4 - standard story/task under User Outcome)
  - `ACTION_STEP` (Level 5 - granular sub-task under Work Item)
  - Standalone/cross-cutting types: `DEFECT`, `DISCOVERY`, `ENHANCEMENT`, `CHECKPOINT`
- Parent-child hierarchy constraints strictly validated on create/update.
- Status workflow:
  - `BACKLOG` → `READY` → `IN_PROGRESS` → `IN_REVIEW` → `BLOCKED` → `COMPLETED`
  - Any non-terminal state → `CANCELLED`
  - Valid transitions strictly enforced.
- Priority: `CRITICAL`, `HIGH`, `MEDIUM`, `LOW`.
- Fields: id, project (FK), itemKey (e.g. "PROJ-101"), title, description, type, status, priority, estimationPoints, parent (nullable FK self-reference), assignee (nullable FK to Employee), reporterEmpId, sprint (nullable FK), tags, createdAt, updatedAt.
- Authorization:
  - Creating/updating work items requires appropriate project permission (`CREATE_WORK_ITEMS`, `UPDATE_OWN_WORK_ITEMS`, `UPDATE_ANY_WORK_ITEMS`, `ASSIGN_WORK_ITEMS`, `CHANGE_WORK_ITEM_STATUS`).
  - Assignee must belong to same workspace and department.
- Backlog endpoint: filter by project, sprint (e.g. unassigned to active sprint = backlog), status, type, assignee, priority with pagination.

### Phase 4 Step Tracker (HANDOFF updates this BEFORE each step's code is written)

| Step | What | Target File | Status |
|------|------|-------------|--------|
| 4.1 | `WorkItemType` enum | `registration/entity/WorkItemType.java` | ✅ Done |
| 4.2 | `WorkItemStatus` enum | `registration/entity/WorkItemStatus.java` | ✅ Done |
| 4.3 | `WorkItemPriority` enum | `registration/entity/WorkItemPriority.java` | ✅ Done |
| 4.4 | `WorkItem` entity | `registration/entity/WorkItem.java` | ✅ Done |
| 4.5 | `WorkItemRepo` repository | `registration/repository/WorkItemRepo.java` | ✅ Done |
| 4.6 | DTOs (Create, Update, StatusChange, Assign, Response) | `registration/dto/WorkItemDTOs...` | ✅ Done |
| 4.7 | Exceptions (`WorkItemNotFoundException`, `InvalidHierarchyException`, etc.) | `registration/exceptionhandler/...` | ✅ Done |
| 4.8 | `WorkItemService` implementation | `registration/service/WorkItemService.java` | ✅ Done |
| 4.9 | `WorkItemController` REST APIs | `registration/controller/WorkItemController.java` | ✅ Done |
| 4.10 | Flyway migration `V4__add_work_item_table.sql` | `src/main/resources/db/migration/V4...` | ✅ Done |
| 4.11 | `WorkItemServiceTest` unit tests & build verify | `src/test/java/.../WorkItemServiceTest.java` | ✅ Done (71/71 Tests Passing) |

### Endpoints live after Phase 4:
| Method | Path | Auth | Purpose |
|--------|------|------|---------|
| POST | `/projects/{projectId}/work-items` | JWT | Create work item (with hierarchy check) |
| GET | `/projects/{projectId}/work-items/{itemId}` | JWT | Get one work item |
| GET | `/projects/{projectId}/work-items` | JWT | List/filter work items (paginated) |
| GET | `/projects/{projectId}/backlog` | JWT | List backlog items (unassigned to sprint) |
| GET | `/projects/{projectId}/work-items/{itemId}/children` | JWT | Get child work items |
| PUT | `/projects/{projectId}/work-items/{itemId}` | JWT | Update work item metadata |
| PATCH | `/projects/{projectId}/work-items/{itemId}/status` | JWT | Validated workflow status transition |
| PATCH | `/projects/{projectId}/work-items/{itemId}/assignee` | JWT | Assign/unassign employee |

---

## PHASE 5 — SPRINT MANAGEMENT (NEXT)

### Business Rules (Spec Section 14)
- Each Project owns its backlog and sprints.
- Sprint entity fields:
  - `id` (Long, auto PK)
  - `project` (ManyToOne to Project)
  - `name` (String, required)
  - `goal` (String, text, optional)
  - `startDate`, `endDate` (LocalDate, required)
  - `state`: `PLANNED`, `ACTIVE`, `COMPLETED`, `CANCELLED`
  - `createdByEmpId` (String, business empId)
  - `createdAt`, `updatedAt` (LocalDateTime)
- Invariants:
  - Exactly **ONE ACTIVE sprint per project** at any time.
  - Sprints can only be started (`PLANNED` → `ACTIVE`) if no other sprint is currently `ACTIVE` for that project.
  - Sprint completion (`ACTIVE` → `COMPLETED`):
    - Items completed remain in the sprint.
    - Unfinished items are handled according to user action: moved back to `BACKLOG` (sprintId set to null) or transferred to a target planned sprint.
- Authorization:
  - Actor must have `MANAGE_SPRINTS` permission on the project to create, start, complete, or cancel sprints.
  - Anyone with `VIEW_PROJECT` can view sprints.

### Phase 5 Step Tracker (HANDOFF updates this BEFORE each step's code is written)

| Step | What | Target File | Status |
|------|------|-------------|--------|
| 5.1 | `SprintState` enum | `registration/entity/SprintState.java` | ✅ Done |
| 5.2 | `Sprint` entity | `registration/entity/Sprint.java` | ✅ Done |
| 5.3 | `SprintRepo` repository | `registration/repository/SprintRepo.java` | ✅ Done |
| 5.4 | DTOs (Create, Update, Complete, Response) | `registration/dto/SprintDTOs...` | ✅ Done |
| 5.5 | Exceptions (`SprintNotFoundException`, `ActiveSprintExistsException`, etc.) | `registration/exceptionhandler/...` | ✅ Done |
| 5.6 | `SprintService` implementation | `registration/service/SprintService.java` | ✅ Done |
| 5.7 | `SprintController` REST APIs | `registration/controller/SprintController.java` | ✅ Done |
| 5.8 | Flyway migration `V5__add_sprint_table.sql` | `src/main/resources/db/migration/V5...` | ✅ Done |
| 5.9 | `SprintServiceTest` unit tests & build verify | `src/test/java/.../SprintServiceTest.java` | ✅ Done (85/85 Tests Passing) |

### Endpoints live after Phase 5:
| Method | Path | Auth | Purpose |
|--------|------|------|---------|
| POST | `/projects/{projectId}/sprints` | JWT | Create sprint (PLANNED) |
| GET | `/projects/{projectId}/sprints/{sprintId}` | JWT | Get sprint details |
| GET | `/projects/{projectId}/sprints/active` | JWT | Get current active sprint |
| GET | `/projects/{projectId}/sprints` | JWT | List sprints by state (paginated) |
| PUT | `/projects/{projectId}/sprints/{sprintId}` | JWT | Update sprint name, goal, dates |
| POST | `/projects/{projectId}/sprints/{sprintId}/start` | JWT | Start sprint (enforces 1-active-sprint) |
| POST | `/projects/{projectId}/sprints/{sprintId}/complete` | JWT | Complete sprint & roll over unfinished items |
| POST | `/projects/{projectId}/sprints/{sprintId}/cancel` | JWT | Cancel sprint & return items to backlog |
| GET | `/projects/{projectId}/sprints/{sprintId}/work-items` | JWT | Get all work items in sprint |
| POST | `/projects/{projectId}/sprints/{sprintId}/work-items` | JWT | Add work items to sprint |
| DELETE | `/projects/{projectId}/sprints/{sprintId}/work-items/{itemId}` | JWT | Remove work item from sprint |

---

## PHASE 6 — COLLABORATION: COMMENTS & ACTIVITY AUDIT (NEXT)

### Business Rules (Spec Section 15 & 16)
- **Work-Item Comments**:
  - Entity `WorkItemComment`:
    - `id` (Long, auto PK)
    - `workItem` (ManyToOne to WorkItem)
    - `author` (ManyToOne to Employee)
    - `content` (TEXT, required)
    - `isEdited` (boolean, default false)
    - `isDeleted` (boolean, default false - soft delete to preserve thread continuity)
    - `createdAt`, `updatedAt` (LocalDateTime)
  - Rules:
    - Author of comment can edit their own comment.
    - Author or project admin/manager can soft-delete comment.
    - Anyone with `VIEW_PROJECT` can read comments on accessible work items.
    - Anyone with `COMMENT` permission can post comments.
- **Activity / Change History Audit Log**:
  - Entity `ActivityLog`:
    - `id` (Long, auto PK)
    - `projectId` (Long, required for fast project scoping)
    - `entityType` (String, e.g. "PROJECT", "WORK_ITEM", "SPRINT", "PROJECT_MEMBER")
    - `entityId` (Long, ID of affected entity)
    - `action` (String, e.g. "CREATE", "UPDATE", "STATUS_CHANGE", "ASSIGN", "MEMBER_ADD", "SPRINT_START", "SPRINT_COMPLETE")
    - `actorEmpId` (String, business empId of the actor)
    - `description` (String, human-readable summary of the change)
    - `oldValue` (TEXT, optional JSON/string representation of previous state)
    - `newValue` (TEXT, optional JSON/string representation of new state)
    - `timestamp` (LocalDateTime)
  - Rules:
    - Every important action across the system generates an immutable audit record.
    - Activity logs are append-only.
    - Visible to project members with `VIEW_PROJECT`.
- **In-App Notification Foundation**:
  - Entity `InAppNotification`:
    - `id` (Long, auto PK)
    - `recipient` (ManyToOne to Employee)
    - `title` (String)
    - `message` (String)
    - `link` (String, relative resource path e.g. "/projects/1/work-items/5")
    - `isRead` (boolean, default false)
    - `createdAt` (LocalDateTime)
  - Endpoints to fetch unread notifications, mark notification as read, mark all as read.

### Phase 6 Step Tracker (HANDOFF updates this BEFORE each step's code is written)

| Step | What | Target File | Status |
|------|------|-------------|--------|
| 6.1 | `WorkItemComment` entity | `registration/entity/WorkItemComment.java` | ✅ Done |
| 6.2 | `ActivityLog` entity | `registration/entity/ActivityLog.java` | ✅ Done |
| 6.3 | `InAppNotification` entity | `registration/entity/InAppNotification.java` | ✅ Done |
| 6.4 | Repositories (Comment, Activity, Notification) | `registration/repository/...` | ✅ Done |
| 6.5 | DTOs (Comment, Activity, Notification) | `registration/dto/...` | ✅ Done |
| 6.6 | Services (`CommentService`, `ActivityLogService`, `NotificationService`) | `registration/service/...` | ✅ Done |
| 6.7 | Controllers (`CommentController`, `ActivityLogController`, `NotificationController`) | `registration/controller/...` | ✅ Done |
| 6.8 | Flyway migration `V6__add_collaboration_tables.sql` | `src/main/resources/db/migration/V6...` | ✅ Done |
| 6.9 | Unit tests & build verify | `src/test/java/.../CollaborationServiceTest.java` | ✅ Done (96/96 Tests Passing) |

### Endpoints live after Phase 6:
| Method | Path | Auth | Purpose |
|--------|------|------|---------|
| POST | `/projects/{projectId}/work-items/{itemId}/comments` | JWT | Add comment (fires activity & notification) |
| GET | `/projects/{projectId}/work-items/{itemId}/comments` | JWT | List work-item comments (paginated) |
| PUT | `/projects/{projectId}/work-items/{itemId}/comments/{commentId}` | JWT | Edit own comment |
| DELETE | `/projects/{projectId}/work-items/{itemId}/comments/{commentId}` | JWT | Soft delete comment |
| GET | `/projects/{projectId}/activity` | JWT | Get project activity audit log |
| GET | `/projects/{projectId}/activity/{entityType}/{entityId}` | JWT | Get entity-specific audit trail |
| GET | `/notifications` | JWT | Get employee notifications (all/unread) |
| GET | `/notifications/unread-count` | JWT | Get unread notifications badge count |
| PATCH | `/notifications/{id}/read` | JWT | Mark notification as read |
| PATCH | `/notifications/read-all` | JWT | Mark all notifications as read |

---

## PHASE 7 — DASHBOARDS & SCOPED ANALYTICS (NEXT)

### Business Rules (Spec Section 16)
- **Super-Admin Dashboard (`GET /dashboards/super-admin`)**:
  - Global overview across workspaces and departments.
  - Employee counts by status (Active, Suspended, Expired, Terminated).
  - Global project counts by status (DRAFT, ACTIVE, COMPLETED, CANCELLED).
  - Global sprint metrics (active vs planned).
  - Cross-workspace blocked and overdue work counts.
  - Access: Super-Admin only.
- **Admin/HOD Dashboard (`GET /dashboards/department/{workspaceId}/{deptId}`)**:
  - Department employee count and HOD details.
  - Department project portfolio breakdown.
  - Active sprint progress in department.
  - Workload distribution (work items assigned per team member).
  - Department blocked items and overdue count.
  - Access: Admin assigned to that workspace+dept OR Super-Admin.
- **Staff Personal Dashboard (`GET /dashboards/staff`)**:
  - My assigned work items (grouped by status, priority).
  - Items created/reported by me.
  - My accessible projects count.
  - Current sprint work items assigned to me.
  - My overdue and blocked items.
  - Access: Authenticated employee.
- **Project Metrics & Health (`GET /projects/{projectId}/metrics`)**:
  - Item status distribution (Backlog, Ready, In Progress, In Review, Blocked, Completed).
  - Item type distribution (Defects, Features, Stories, Tasks).
  - Story point completion velocity (Total vs Completed estimation points).
  - Access: Anyone with `VIEW_PROJECT`.

### 🔥 HOT Enterprise Concepts & Patterns Used (Interview Gold)
1. **Event-Driven Architecture with Domain Events (`ProjectActivityEvent`)**:
   - Decoupled transactional core logic from side-effects (audit logging, notifications) using Spring's `ApplicationEventPublisher`.
2. **Database Aggregations & Projections (Zero In-Memory Table Scanning)**:
   - Aggregated metric queries using SQL `GROUP BY`, `COUNT`, `SUM`, and JPA interface-based projections rather than loading full entities into heap memory.
3. **Soft-Delete with Audit Preservation**:
   - Comments and project members maintain referential integrity with boolean flags and event trails.
4. **Strict Scope-Enforced Security Barrier**:
   - Department isolation and project membership guards at the database query level to prevent horizontal privilege escalation.

### Phase 7 Step Tracker (HANDOFF updates this BEFORE each step's code is written)

| Step | What | Target File | Status |
|------|------|-------------|--------|
| 7.1 | Aggregation Projections & Repositories | `registration/repository/...` | ✅ Done |
| 7.2 | DTOs (SuperAdmin, Department, Staff, Project Metrics) | `registration/dto/DashboardDTOs...` | ✅ Done |
| 7.3 | `DashboardService` implementation | `registration/service/DashboardService.java` | ✅ Done |
| 7.4 | `DashboardController` REST APIs | `registration/controller/DashboardController.java` | ✅ Done |
| 7.5 | Unit tests & build verify | `src/test/java/.../DashboardServiceTest.java` | ✅ Done (103/103 Tests Passing) |

### Phase 8 Step Tracker (HANDOFF updates this BEFORE each step's code is written)

| Step | What | Target File | Status |
|------|------|-------------|--------|
| 8.1 | Configure Swagger/OpenAPI in `SpringSecurity.java` | `registration/security/SpringSecurity.java` | ✅ Done |
| 8.2 | Complete OpenAPI 3.0 Specification JSON | `src/main/resources/static/openapi.json` | ✅ Done |
| 8.3 | `OpenApiController` & Swagger UI viewer | `registration/controller/OpenApiController.java` | ✅ Done |
| 8.4 | Security & Lifecycle Integration Test suite | `src/test/java/.../SecurityIntegrationTest.java` | ✅ Done |
| 8.5 | Final full verification build & test run | All test suites | ✅ Done (110/110 Tests Passing) |

### Endpoints live after Phase 8:
| Method | Path | Auth | Purpose |
|--------|------|------|---------|
| GET | `/api-docs` | Public | Complete OpenAPI 3.0.3 specification JSON |
| GET | `/swagger-ui.html` | Public | Interactive Swagger UI (CDN bundle) |
| GET | `/swagger-ui` | Public | Swagger UI redirect alias |

---

## POST-REVIEW DEFECT CORRECTION TRACKER (history, H2 only)

| Step | Priority | What | Target File | Status |
|------|----------|------|-------------|--------|
| 9.1 | P1 - Data Integrity | Composite FKs & DB relationships (`V7__add_composite_foreign_keys.sql`, entity mappings) | `src/main/resources/db/migration/V7...`, `registration/entity/...` | ✅ Done |
| 9.2 | P2 - Concurrency | Pessimistic Locking on Project & DB constraint for 1-active-sprint | `registration/repository/ProjectRepo.java`, `registration/service/SprintService.java` | ✅ Done |
| 9.3 | P3 - Authorization | Registration rejection scope check (Department & Workspace, role hierarchy) | `registration/auth/EmployeeLifecyclePolicies.java` | ✅ Done |
| 9.4 | P4 - Reporting | Staff dashboard active sprint metric (scope-aware DB aggregation) | `registration/repository/WorkItemRepo.java`, `registration/service/DashboardService.java` | ✅ Done |
| 9.5 | P5 - Security | Secure `/login/change-password` (remove permitAll, verify principal) | `registration/security/SpringSecurity.java`, `registration/controller/Login.java` | ✅ Done |
| 9.6 | P6 - Verification | Regression test suite additions & full Maven verification | `src/test/java/...` | ✅ Done (120/120 Tests Passing) |

### Detailed Defect Correction & Reconciliation Summary (GitHub Review)
1. **Priority 1 (Data Integrity):**
   - Created `V7__add_composite_foreign_keys.sql` enforcing composite FKs at MySQL engine level:
     - `emp_workspace(emp_id) -> employee(emp_id)`
     - `emp_workspace(dept_id, work_id) -> department(dept_id, w_id)`
     - `registration(department_id, workspace_id) -> department(dept_id, w_id)`
     - `project(dept_id, workspace_id) -> department(dept_id, w_id)`
   - Verified via `DatabaseIntegrityConstraintTest`: database engine directly rejects invalid organizational cross-department/workspace insertions.
2. **Priority 2 (Concurrency):**
   - Created `V8__add_active_sprint_constraint.sql`: added `active_sprint_guard` virtual generated column with unique constraint `(project_id, active_sprint_guard)` ensuring only 1 ACTIVE sprint per project in database.
   - Added pessimistic write lock `projectRepo.findByIdForUpdate(projectId)` in `SprintService.startSprint()` to serialize concurrent invocations.
   - Verified via `SprintConcurrencyIntegrationTest`: 2 concurrent threads executing `startSprint()` on the same project result in exactly 1 success and 1 clean rejection, preserving the 1-active-sprint invariant.
3. **Priority 3 (Authorization):**
   - Updated `EmployeeLifecyclePolicies.rejectRegistration()`:
     - Admin can only reject `Staff` registrations within their assigned `(workspace, dept)` scope (`isAssignedToWorkspaceAndDepartment > 0`).
     - Admin is strictly denied from rejecting `Admin` registrations (Super-Admin authority required).
     - Super-Admin applicant rejection strictly requires `PermanentSuperAdmin` authority.
   - Added 4 unit regression test cases in `EmployeeLifeCyclePoliciesTest` (all 19 tests passing).
4. **Priority 4 (Reporting Correctness):**
   - Added `workItemRepo.countActiveSprintItemsForStaff(empId, employeeId)` executing native SQL join between `WorkItem`, `Sprint` (`state = 'ACTIVE'`), and `ProjectMember` (`status = 'ACTIVE'`).
   - Updated `DashboardService.getStaffDashboard()` to use real database-level active sprint count rather than heuristic status sums.
   - Verified via `StaffDashboardMetricsIntegrationTest`: correctly counts items only in active sprints on member projects, ignoring planned/completed sprints, backlog items, and non-member projects.
5. **Priority 5 (Security):**
   - Removed `.requestMatchers(HttpMethod.POST, "/login/change-password").permitAll()` from `SpringSecurity.java`.
   - `/login/change-password` now strictly requires JWT authentication.
   - `JWTAuthFilter` safely allows authenticated users with `mustChangePassword = true` to access `/login/change-password` while blocking access to all other endpoints.
   - Verified via `SecurityIntegrationTest` (8 tests passing): anonymous requests cannot access password change.
6. **Priority 6 (Documentation & Reconciliation):**
   - **Test Count Reconciliation:**
     - Baseline after Phase 7: **103 tests** across 10 classes.
     - Baseline after Phase 8: **110 tests** across 11 classes (+7 tests in `SecurityIntegrationTest`).
     - Post-Review Corrections: **120 tests** across 14 classes (+4 in `EmployeeLifeCyclePoliciesTest`, +1 in `SecurityIntegrationTest`, +1 in `SprintConcurrencyIntegrationTest`, +3 in `DatabaseIntegrityConstraintTest`, +1 in `StaffDashboardMetricsIntegrationTest`).
   - **Latest Code Commit on Remote (`origin/main`):** `78e8e49a2533ae3019c7c9302a47b6d587aa3123`
   - **Remote Repository:** `https://github.com/Animesh292/WorktrackDB.git` (branch `main`).
   - **Verification Command:** `.\mvnw.cmd test` (with unsandboxed execution `BypassSandbox: true` on Windows).
   - **Execution Result:** `Tests run: 120, Failures: 0, Errors: 0, Skipped: 0` — BUILD SUCCESS in 27.4s.
   - **Database & Verification Note:** Automated tests run against H2 in MySQL compatibility mode with Flyway disabled (`src/test/resources/application.properties`). Production/runtime database configuration uses environment variables (`WORKTRACK_DB_URL`, `WORKTRACK_DB_USERNAME`, `WORKTRACK_DB_PASSWORD`), so running the application once against the target local or cloud MySQL instance validates Flyway `V1`–`V8` execution end-to-end.

---

## CONFIRMED BUSINESS DECISIONS
| Decision | Answer |
|----------|--------|
| Registration dept check | Active only — code is correct as-is |
| changeRole endpoint | `POST /employee-action/change-role/{empId}` — DONE ✅ |
| HOD assignment | Dedicated endpoint — DONE ✅ |
| Flyway | See "Migration status" |
| Workspace/Dept CRUD | In the application, by a Super-Admin. Nothing is deleted, only made inactive |
| Project cross-dept in V1 | NO — one project = one dept = one workspace |
| Project membership | Explicit `ProjectMember` table with roles (OWNER, MANAGER, CONTRIBUTOR, VIEWER) |
| Staff project visibility | Staff can only see projects they belong to |

---

## KEY ARCHITECTURE FACTS (always valid)
- Root package: `com.myapp.worktrack_backend`
- `Employee.employeeId` = numeric DB PK (long) — JWT subject
- `Employee.empId` = string business ID e.g. `EM000003`
- `EmpWorkspaceId` composite: (empId String, workSpaceId int)
- `DepartmentWorkspace` composite: (deptId String len 5, wId int)
- `Department.departmentHead` → FK to `employee.employee_id` (numeric)
- Authorization always via `AuthorizationService.authorize(action, target, role, context)`
- Project authorization via centralized `ProjectPermissionService`
- Actor always resolved from SecurityContext via `AuthenticatedEmployeeDetails.getAuthEmployeeDetails()`
- Never trust role/identity from request body — always from DB via JWT

---
*HANDOFF RULE: Update this file BEFORE writing any code. Mark steps 🟡 when starting, and ✅ as each file is saved to disk. Never mark ✅ until the file is physically written.*
