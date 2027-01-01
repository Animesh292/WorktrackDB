package com.myapp.worktrack_backend.mysql;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import tools.jackson.databind.JsonNode;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** Every kind of action is done through the API, rolled back from the audit log, and compared with the state before it. */
@EnabledIfEnvironmentVariable(named = ScratchMySqlDatabase.ENV_URL, matches = ".+")
class RollbackApiMySqlTest extends MySqlApiTestBase {
    private long project;
    private String path;

    @BeforeEach
    void runningProject() {
        project = project(ADMIN_D1, "APP", "D1");
        path = "/projects/" + project;
        ok(ADMIN_D1, "PATCH", path + "/status", "{\"newStatus\":\"ACTIVE\"}");
        member(ADMIN_D1, project, STAFF_D1, "CONTRIBUTOR");
    }

    private JsonNode ok(long actor, String method, String where, String body) {
        Reply r = as(actor, method, where, body);
        assertTrue(r.status() < 300, method + " " + where + " " + r);
        return r.json();
    }

    private JsonNode newest(long actor) {
        return ok(actor, "GET", "/audit-log?size=1", null).at("/content/0");
    }

    private JsonNode entry(long id) {
        return ok(PSA, "GET", "/audit-log?size=100", null).get("content").valueStream().filter(e -> e.at("/entry/id").asLong() == id).findFirst().orElseThrow();
    }

    private Reply rollBack(long actor, long entry) {
        return as(actor, "POST", "/audit-log/" + entry + "/rollback", null);
    }

    private static long id(JsonNode audit) {
        return audit.at("/entry/id").asLong();
    }

    /** Everything about one table that a change may touch, without the times. */
    private String rows(String table, String columns) {
        return jdbc.queryForList("select " + columns + " from " + table + " order by 1").toString();
    }

    private String everything() {
        return rows("project", "project_id, name, description, status, start_date, target_end_date, actual_completion_date")
                + rows("project_members", "id, role, status") + rows("sprints", "id, name, goal, state, start_date, end_date")
                + rows("work_items", "id, title, description, status, priority, estimation_points, parent_id, assignee_id, sprint_id, due_date, acceptance_criteria")
                + rows("department", "dept_id, w_id, dept_name, capacity, budget, status, dept_head_employee_id") + rows("employee", "employee_id, role, employee_status");
    }

    /** Does something, rolls the newest entry back, and expects that nothing is left of it but two entries. */
    private void undoes(long actor, String action, String method, String where, String body) {
        String before = everything();
        ok(actor, method, where, body);
        assertNotEquals(before, everything(), "the action changed something");
        JsonNode done = newest(actor);
        assertEquals(action, done.at("/entry/action").asString());
        assertEquals("POSSIBLE", done.at("/rollback/state").asString(), action);

        Reply r = rollBack(actor, id(done));

        assertEquals(204, r.status(), action + " " + r);
        assertEquals(before, everything(), action);
        JsonNode undone = entry(id(done));
        assertEquals("DONE", undone.at("/rollback/state").asString());
        assertEquals(emp(actor), undone.at("/rollback/doneByEmpId").asString());
        assertEquals(1, count("select count(*) from activity_logs where rollback_of = ? and actor_emp_id = ? and ip_address is not null", id(done), emp(actor)), "the rollback is logged");
        assertEquals("ROLLBACK_NOT_POSSIBLE", rollBack(actor, id(done)).code(), "only once");
    }

    @Test
    void projects() {
        ok(ADMIN_D1, "PUT", path, "{\"description\":\"" + "x".repeat(1900) + "\"}"); // longer than the history shows
        undoes(ADMIN_D1, "PROJECT_UPDATED", "PUT", path, "{\"name\":\"New\",\"description\":\"" + "y".repeat(1900) + "\",\"startDate\":\"2026-01-01\",\"targetEndDate\":\"2026-02-01\"}");
        for (String status : List.of("COMPLETED", "CANCELLED", "RETIRED")) {
            undoes(ADMIN_D1, "PROJECT_STATUS_CHANGED", "PATCH", path + "/status", "{\"newStatus\":\"" + status + "\"}");
        }
        undoes(PSA, "MEMBER_ADDED", "POST", path + "/members", "{\"empId\":\"EM000005\",\"role\":\"VIEWER\"}".replace("EM000005", emp(STAFF2_D1)), true);
        long member = jdbc.queryForObject("select id from project_members where employee_id = ?", Long.class, STAFF_D1);
        undoes(ADMIN_D1, "MEMBER_ROLE_CHANGED", "PUT", path + "/members/" + member + "/role", "{\"role\":\"MANAGER\"}");
        undoes(ADMIN_D1, "MEMBER_REMOVED", "DELETE", path + "/members/" + member, null);

        long draft = project(ADMIN_D1, "DRAFT", "D1"); // creating something is undone by cancelling it
        assertEquals(204, rollBack(ADMIN_D1, id(newest(ADMIN_D1))).status());
        assertEquals("CANCELLED", ok(ADMIN_D1, "GET", "/projects/" + draft, null).get("status").asString());
    }

    /** As undoes(), but what was added stays in the database as removed. */
    private void undoes(long actor, String action, String method, String where, String body, boolean leavesRow) {
        ok(actor, method, where, body);
        JsonNode done = newest(actor);
        assertEquals(action, done.at("/entry/action").asString());
        assertEquals(204, rollBack(actor, id(done)).status());
        assertEquals("REMOVED", jdbc.queryForObject("select status from project_members order by id desc limit 1", String.class));
    }

    @Test
    void workItems() {
        long parent = ok(ADMIN_D1, "POST", path + "/work-items", "{\"title\":\"Parent\",\"type\":\"CAPABILITY\"}").get("id").asLong();
        long item = ok(ADMIN_D1, "POST", path + "/work-items", "{\"title\":\"One\",\"type\":\"WORK_ITEM\",\"dueDate\":\"2030-01-01\",\"parentId\":" + parent + "}").get("id").asLong();
        String one = path + "/work-items/" + item;
        undoes(ADMIN_D1, "ITEM_UPDATED", "PUT", one, "{\"title\":\"Two\",\"description\":\"d\",\"priority\":\"HIGH\",\"estimationPoints\":5,\"acceptanceCriteria\":\"c\",\"clear\":[\"parentId\",\"dueDate\"]}");
        undoes(ADMIN_D1, "ITEM_ASSIGNED", "PATCH", one + "/assignee", "{\"assigneeEmpId\":\"" + emp(STAFF_D1) + "\"}");
        for (String status : List.of("IN_PROGRESS", "CANCELLED")) {
            undoes(ADMIN_D1, "ITEM_STATUS_CHANGED", "PATCH", one + "/status", "{\"newStatus\":\"" + status + "\"}");
        }
        ok(ADMIN_D1, "PATCH", one + "/status", "{\"newStatus\":\"IN_PROGRESS\"}");
        undoes(ADMIN_D1, "ITEM_STATUS_CHANGED", "PATCH", one + "/status", "{\"newStatus\":\"COMPLETED\"}");
        assertEquals(0, ok(ADMIN_D1, "GET", "/portfolio/summary", null).at("/weeks/11/completed").asInt(), "work whose completion was rolled back is not finished");

        ok(ADMIN_D1, "POST", path + "/work-items", "{\"title\":\"Three\",\"type\":\"DEFECT\"}");
        assertEquals(204, rollBack(ADMIN_D1, id(newest(ADMIN_D1))).status());
        assertEquals("CANCELLED", jdbc.queryForObject("select status from work_items where title = 'Three'", String.class));
    }

    @Test
    void sprints() {
        long sprint = sprint(ADMIN_D1, project);
        String one = path + "/sprints/" + sprint;
        long item = item(ADMIN_D1, project, null).json().get("id").asLong();
        undoes(ADMIN_D1, "SPRINT_UPDATED", "PUT", one, "{\"name\":\"Other\",\"goal\":\"" + "g".repeat(2000) + "\",\"endDate\":\"2027-02-01\"}");
        undoes(ADMIN_D1, "ITEM_SPRINT_CHANGED", "POST", one + "/work-items", "{\"workItemIds\":[" + item + "]}");
        ok(ADMIN_D1, "POST", one + "/work-items", "{\"workItemIds\":[" + item + "]}");
        undoes(ADMIN_D1, "SPRINT_CANCELLED", "POST", one + "/cancel", null); // from PLANNED, with its item
        undoes(ADMIN_D1, "SPRINT_STARTED", "POST", one + "/start", null);
        ok(ADMIN_D1, "POST", one + "/start", null);
        undoes(ADMIN_D1, "SPRINT_COMPLETED", "POST", one + "/complete", null); // from ACTIVE, with its item
        undoes(ADMIN_D1, "SPRINT_CANCELLED", "POST", one + "/cancel", null);

        // Only one sprint can run, and an item that was moved again stays where it is
        ok(ADMIN_D1, "POST", one + "/complete", null);
        JsonNode closing = newest(ADMIN_D1);
        long next = sprint(ADMIN_D1, project);
        ok(ADMIN_D1, "POST", path + "/sprints/" + next + "/work-items", "{\"workItemIds\":[" + item + "]}");
        ok(ADMIN_D1, "POST", path + "/sprints/" + next + "/start", null);
        assertEquals("ACTIVE_SPRINT_EXISTS", rollBack(ADMIN_D1, id(closing)).code());
        ok(ADMIN_D1, "POST", path + "/sprints/" + next + "/complete", null);
        assertEquals(204, rollBack(ADMIN_D1, id(closing)).status());
        assertEquals(1, count("select count(*) from sprints where id = ? and state = 'ACTIVE'", sprint));
    }

    @Test
    void departmentsAndPeople() {
        String ops = "/admin/workspaces/1/departments/D2";
        undoes(PSA, "DEPARTMENT_UPDATED", "PUT", ops, "{\"deptName\":\"Operations\",\"capacity\":50,\"budget\":1000.5}");
        undoes(PSA, "DEPARTMENT_STATUS_CHANGED", "PATCH", ops + "/status", "{\"newStatus\":\"Inactive\"}");
        undoes(PSA, "DEPARTMENT_HEAD_CHANGED", "PUT", ops + "/head", "{\"empId\":\"" + emp(ADMIN_D2) + "\"}");
        undoes(PSA, "DEPARTMENT_HEAD_CHANGED", "DELETE", ops + "/head", null);
        undoes(ADMIN_D1, "EMPLOYEE_SUSPENDED", "POST", "/employee-action/suspend/" + emp(STAFF_D1), null);
        ok(ADMIN_D1, "POST", "/employee-action/suspend/" + emp(STAFF_D1), null);
        undoes(ADMIN_D1, "EMPLOYEE_ACTIVATED", "POST", "/employee-action/activate/" + emp(STAFF_D1), null);
        undoes(PSA, "EMPLOYEE_ROLE_CHANGED", "POST", "/employee-action/change-role/" + emp(STAFF_D2), "{\"requestedRole\":\"Admin\"}");

        ok(PSA, "POST", "/admin/workspaces/1/departments", "{\"deptId\":\"NEW\",\"settings\":{\"deptName\":\"New\",\"capacity\":5}}");
        assertEquals(204, rollBack(PSA, id(newest(PSA))).status());
        assertEquals("Inactive", jdbc.queryForObject("select status from department where dept_id = 'NEW'", String.class));
    }

    @Test
    void someActionsCannotBeRolledBack() {
        ok(ADMIN_D1, "POST", "/employee-action/terminate/" + emp(STAFF2_D1), null);
        ok(ADMIN_D1, "POST", "/employee-action/reset-password/" + emp(STAFF_D1), null);
        for (JsonNode e : ok(ADMIN_D1, "GET", "/audit-log?entityType=EMPLOYEE", null).get("content")) {
            assertEquals("NOT_SUPPORTED", e.at("/rollback/state").asString(), e.toString());
            assertEquals("ROLLBACK_NOT_POSSIBLE", rollBack(ADMIN_D1, id(e)).code());
        }
        assertFalse(jdbc.queryForList("select * from activity_logs").toString().contains("$2a$"), "no password or hash in the log");
    }

    @Test
    void anActionIsLockedAfter24Hours() {
        ok(ADMIN_D1, "PUT", path, "{\"name\":\"New\"}");
        long entry = id(newest(ADMIN_D1));
        jdbc.update("update activity_logs set timestamp = ? where id = ?", java.time.LocalDateTime.now().minusHours(24).plusMinutes(1), entry);
        assertEquals("POSSIBLE", entry(entry).at("/rollback/state").asString());
        jdbc.update("update activity_logs set timestamp = ? where id = ?", java.time.LocalDateTime.now().minusHours(24).minusSeconds(1), entry);
        assertEquals("LOCKED", entry(entry).at("/rollback/state").asString());
        Reply r = rollBack(ADMIN_D1, entry);
        assertEquals(409, r.status());
        assertTrue(r.json().get("message").asString().contains("24 hours"), r.toString());
        assertEquals("New", ok(ADMIN_D1, "GET", path, null).get("name").asString());
    }

    @Test
    void aNewerChangeIsNeverOverwritten() {
        ok(ADMIN_D1, "PUT", path, "{\"name\":\"Second\"}");
        long first = id(newest(ADMIN_D1));
        ok(ADMIN_D1, "PUT", path, "{\"name\":\"Third\"}");
        long second = id(newest(ADMIN_D1));
        assertEquals("ROLLBACK_NOT_POSSIBLE", rollBack(ADMIN_D1, first).code());
        assertEquals("Third", ok(ADMIN_D1, "GET", path, null).get("name").asString());
        assertEquals(204, rollBack(ADMIN_D1, second).status());
        assertEquals(204, rollBack(ADMIN_D1, first).status(), "step by step it works");
        assertEquals("Secret APP", ok(ADMIN_D1, "GET", path, null).get("name").asString());
        assertEquals(204, rollBack(ADMIN_D1, id(newest(ADMIN_D1))).status(), "a rollback can be rolled back too");
        assertEquals("Second", ok(ADMIN_D1, "GET", path, null).get("name").asString());

        ok(ADMIN_D1, "PUT", path, "{\"description\":\"d\"}");
        long edit = id(newest(ADMIN_D1));
        ok(ADMIN_D1, "PATCH", path + "/status", "{\"newStatus\":\"RETIRED\"}");
        assertEquals("PROJECT_CLOSED", rollBack(ADMIN_D1, edit).code(), "a resting project stays as it is");
    }

    @Test
    void onlyAnAdminInScopeOrASuperAdminRollsBackAndSeesAddresses() {
        member(ADMIN_D1, project, STAFF2_D1, "OWNER");
        ok(ADMIN_D1, "PUT", path, "{\"name\":\"New\"}");
        long entry = id(newest(ADMIN_D1));
        JsonNode asOwner = newest(STAFF2_D1);
        assertEquals(entry, id(asOwner));
        assertEquals("NOT_ALLOWED", asOwner.at("/rollback/state").asString());
        assertTrue(asOwner.get("ipAddress").isNull());
        assertFalse(newest(ADMIN_D1).get("ipAddress").asString().isBlank());
        for (long actor : List.of(STAFF2_D1, STAFF_D2, ADMIN_D2, ADMIN_W2)) {
            assertEquals(403, rollBack(actor, entry).status(), "actor " + actor);
        }
        assertEquals(401, send("POST", "/audit-log/" + entry + "/rollback", null, null).status());
        assertEquals("AUDIT_ENTRY_NOT_FOUND", rollBack(PSA, 999999999).code());
        assertEquals("New", ok(ADMIN_D1, "GET", path, null).get("name").asString());

        // An Admin reads what happened to the own department, but only a Super-Admin changes departments and roles
        ok(PSA, "PATCH", "/admin/workspaces/1/departments/D1/status", "{\"newStatus\":\"Inactive\"}");
        JsonNode inactive = newest(ADMIN_D1);
        assertEquals("DEPARTMENT_STATUS_CHANGED", inactive.at("/entry/action").asString());
        assertEquals("NOT_ALLOWED", inactive.at("/rollback/state").asString());
        assertEquals(403, rollBack(ADMIN_D1, id(inactive)).status());
        assertNotEquals(id(inactive), id(newest(STAFF2_D1)));
        assertEquals(0, ok(ADMIN_D2, "GET", "/audit-log", null).get("totalElements").asInt());
        assertEquals(0, ok(PSA, "GET", "/audit-log?entityType=DEPARTMENT&workspaceId=1&deptId=D2", null).get("totalElements").asInt());
        assertEquals(1, ok(PSA, "GET", "/audit-log?entityType=DEPARTMENT&workspaceId=1&deptId=D1", null).get("totalElements").asInt());
    }

    @Test
    void twoRollbacksAtTheSameMomentUndoOnce() throws Exception {
        ok(ADMIN_D1, "PATCH", path + "/status", "{\"newStatus\":\"RETIRED\"}");
        long entry = id(newest(ADMIN_D1));
        List<Reply> replies = together(java.util.stream.Stream.of(ADMIN_D1, PSA, TEMP_SA).<java.util.concurrent.Callable<Reply>>map(actor -> () -> rollBack(actor, entry)).toList());
        assertEquals(1, having(replies, 204), replies.toString());
        assertEquals(2, having(replies, 409), replies.toString());
        assertEquals(1, count("select count(*) from activity_logs where rollback_of = ?", entry));
    }
}
