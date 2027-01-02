package com.myapp.worktrack_backend.mysql;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import tools.jackson.databind.JsonNode;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** Workspaces from an empty one to one in which people work, without touching the database by hand. */
@EnabledIfEnvironmentVariable(named = ScratchMySqlDatabase.ENV_URL, matches = ".+")
class WorkspaceApiMySqlTest extends MySqlApiTestBase {
    private static final String ALL = "/admin/workspaces";
    private static final String ANNA = "{\"firstName\":\"Anna\",\"lastName\":\"Roy\",\"workEmail\":\"anna@example.com\"}";

    private JsonNode ok(Reply r) {
        assertTrue(r.status() < 300, r.toString());
        return r.json();
    }

    private int created(String name) {
        return ok(as(TEMP_SA, "POST", ALL, "{\"workspaceName\":\"" + name + "\"}")).get("workspaceId").asInt();
    }

    private void department(int workspace, String id) {
        ok(as(PSA, "POST", ALL + "/" + workspace + "/departments", "{\"deptId\":\"" + id + "\",\"settings\":{\"deptName\":\"" + id + "\",\"capacity\":5}}"));
    }

    private String applied(int workspace, String email) {
        return ok(send("POST", "/register", null, """
                {"firstName":"A","lastName":"B","workEmail":"%s","phoneNumber":"1","gender":"F","workspaceId":%d,"departmentId":"QA","experience":1,"birthDate":"1990-01-01"}""".formatted(email, workspace))).get("registrationUUID").asString();
    }

    private Reply approveIn(int workspace, String uuid, String role) {
        return as(PSA, "POST", "/admin/approve/" + uuid, "{\"role\":\"" + role + "\",\"departmentId\":\"QA\",\"workspaceId\":" + workspace + "}");
    }

    private JsonNode workspace(int id) {
        return ok(as(PSA, "GET", ALL, null)).valueStream().filter(w -> w.get("workspaceId").asInt() == id).findFirst().orElseThrow();
    }

    private JsonNode head(int workspace) {
        return ok(as(PSA, "GET", "/dashboards/super-admin/departments?size=50", null)).get("content").valueStream()
                .filter(d -> d.get("workspaceId").asInt() == workspace).findFirst().orElseThrow();
    }

    @Test
    void aSuperAdminCreatesAndChangesAWorkspace() {
        JsonNode w = ok(as(PSA, "POST", ALL, "{\"workspaceName\":\" Delhi \",\"city\":\"Delhi\",\"country\":\" India \",\"state\":\" \"}"));
        int id = w.get("workspaceId").asInt();
        assertEquals("Delhi Active India", w.get("workspaceName").asString() + " " + w.get("status").asString() + " " + w.get("country").asString());
        assertTrue(w.path("state").isMissingNode() || w.get("state").isNull());
        assertTrue(send("GET", "/workspaces/active", null, null).json().toString().contains("Delhi"), "people can choose it when they register");

        assertEquals("DUPLICATE_WORKSPACE", as(PSA, "POST", ALL, "{\"workspaceName\":\"delhi\"}").code());
        assertEquals("DUPLICATE_WORKSPACE", as(PSA, "PUT", ALL + "/" + id, "{\"workspaceName\":\"W1\"}").code());
        assertEquals(200, as(PSA, "PUT", ALL + "/" + id, "{\"workspaceName\":\"DELHI\",\"city\":\"New Delhi\"}").status(), "its own name is free");
        assertEquals("New Delhi", workspace(id).get("city").asString());
        for (String bad : List.of("{}", "{\"workspaceName\":\" \"}", "{\"workspaceName\":\"" + "x".repeat(256) + "\"}")) {
            assertEquals(400, as(PSA, "POST", ALL, bad).status());
        }
        assertEquals(404, as(PSA, "PUT", ALL + "/99", "{\"workspaceName\":\"X\"}").status());
        assertEquals(404, as(PSA, "PATCH", ALL + "/99/status", "{\"newStatus\":\"Active\"}").status());
        assertEquals(400, as(PSA, "PATCH", ALL + "/1/status", "{\"newStatus\":\"Closed\"}").status());
    }

    @Test
    void onlyASuperAdminManagesWorkspaces() {
        for (long actor : List.of(ADMIN_D1, STAFF_D1)) {
            assertEquals(403, as(actor, "GET", ALL, null).status());
            assertEquals(403, as(actor, "POST", ALL, "{\"workspaceName\":\"X\"}").status());
            assertEquals(403, as(actor, "PUT", ALL + "/1", "{\"workspaceName\":\"X\"}").status());
            assertEquals(403, as(actor, "PATCH", ALL + "/1/status", "{\"newStatus\":\"Inactive\"}").status());
            assertEquals(403, as(actor, "POST", ALL + "/1/departments/D1/first-admin", ANNA).status());
        }
        assertEquals(401, send("GET", ALL, null, null).status());
        assertEquals(0, count("select count(*) from activity_logs"));
    }

    @Test
    void theFirstAdminIsAddedAndCanApprovePeople() {
        int id = created("Delhi");
        department(id, "QA");
        String add = ALL + "/" + id + "/departments/QA/first-admin";
        assertEquals("DUPLICATE_REGISTRATION", dup(add, "seed4@example.com"), "already has an account");
        assertEquals(0, count("select count(*) from registration where work_email = 'seed4@example.com'"), "nothing is left of the attempt");
        assertEquals(400, as(PSA, "POST", add, ANNA.replace("anna@example.com", "anna")).status());

        JsonNode account = ok(as(TEMP_SA, "POST", add, ANNA));
        long anna = Long.parseLong(account.get("empId").asString().substring(2));
        assertEquals(account.get("empId").asString(), head(id).get("departmentHeadEmpId").asString());
        assertTrue(head(id).get("headEligible").asBoolean());
        assertEquals(1, workspace(id).get("activeAdmins").asInt());
        assertEquals(200, login("anna@example.com", account.get("password").asString()).status());

        assertEquals("WORKSPACE_HAS_ADMIN", as(PSA, "POST", add, ANNA.replace("anna@", "other@")).code());
        jdbc.update("update login set must_change_password = false where employee_id = ?", anna);
        String staff = applied(id, "staff@example.com");
        assertEquals(202, as(anna, "POST", "/admin/approve/" + staff, "{\"role\":\"Staff\",\"departmentId\":\"QA\",\"workspaceId\":" + id + "}").status());
        assertTrue(ok(as(anna, "GET", "/audit-log", null)).toString().contains("EMPLOYEE_ADDED"));
    }

    private String dup(String path, String email) {
        return as(PSA, "POST", path, ANNA.replace("anna@example.com", email)).code();
    }

    @Test
    void somebodyWhoAppliedBecomesTheFirstAdmin() {
        int id = created("Delhi");
        department(id, "QA");
        String boss = applied(id, "boss@example.com");
        String staff = applied(id, "staff@example.com");
        assertEquals(409, approveIn(id, staff, "Staff").status(), "there is no head yet");
        assertEquals("DUPLICATE_REGISTRATION", dup(ALL + "/" + id + "/departments/QA/first-admin", "boss@example.com"));
        assertEquals(202, approveIn(id, boss, "Admin").status());
        assertTrue(head(id).get("headEligible").asBoolean());
        assertEquals(202, approveIn(id, staff, "Staff").status());
        jdbc.update("update employee set employee_status = 'Terminated' where emp_id = ?", head(id).get("departmentHeadEmpId").asString());
        assertFalse(head(id).get("headEligible").asBoolean());
        assertEquals(201, as(PSA, "POST", ALL + "/" + id + "/departments/QA/first-admin", ANNA).status(), "the only Admin left, so a new one may follow");
    }

    @Test
    void twoRequestsAtTheSameMomentAddOneFirstAdmin() throws Exception {
        int id = created("Delhi");
        department(id, "QA");
        department(id, "OPS");
        List<Reply> replies = together(List.of(
                () -> as(PSA, "POST", ALL + "/" + id + "/departments/QA/first-admin", ANNA),
                () -> as(PSA2, "POST", ALL + "/" + id + "/departments/OPS/first-admin", ANNA.replace("anna@", "ben@"))));
        assertEquals("1 1", having(replies, 201) + " " + having(replies, 409));
        assertEquals(1, workspace(id).get("activeAdmins").asInt());
    }

    @Test
    void everythingInAnInactiveWorkspaceRestsAndContinues() {
        long project = project(ADMIN_D1, "APP", "D1");
        String path = "/projects/" + project;
        ok(as(ADMIN_D1, "PATCH", path + "/status", "{\"newStatus\":\"ACTIVE\"}"));
        long late = ok(as(ADMIN_D1, "POST", path + "/work-items", "{\"title\":\"t\",\"type\":\"WORK_ITEM\",\"dueDate\":\"2020-01-01\"}")).get("id").asLong();
        assertEquals(1, ok(as(ADMIN_D1, "GET", "/portfolio/summary", null)).get("overdueItems").asInt());

        ok(as(PSA, "PATCH", ALL + "/1/status", "{\"newStatus\":\"Inactive\"}"));
        JsonNode d = ok(as(PSA, "GET", "/dashboards/super-admin/departments?size=50", null)).at("/content/0");
        assertEquals("Active Inactive 0 1 0", d.get("status").asString() + " " + d.get("workspaceStatus").asString() + " " + d.get("openProjects").asInt() + " " + d.get("restingProjects").asInt() + " " + d.get("overdueItems").asInt());
        assertEquals(0, ok(as(ADMIN_D1, "GET", "/portfolio/summary", null)).get("overdueItems").asInt());
        JsonNode listed = ok(as(ADMIN_D1, "GET", "/portfolio/projects", null)).at("/content/0");
        assertTrue(listed.path("health").isMissingNode() || listed.get("health").isNull());
        assertEquals(409, as(ADMIN_D1, "PUT", path, "{\"name\":\"New\"}").status());
        assertEquals(409, as(ADMIN_D1, "PUT", path + "/work-items/" + late, "{\"title\":\"New\"}").status());
        assertTrue(ok(as(ADMIN_D1, "GET", path + "/members/me/permissions", null)).get("departmentInactive").asBoolean());
        assertTrue(register("new@example.com").status() >= 400, "nobody can apply");
        assertFalse(send("GET", "/workspaces/active", null, null).json().toString().contains("W1"));
        assertEquals(409, as(PSA, "POST", ALL + "/1/departments", "{\"deptId\":\"X\",\"settings\":{\"deptName\":\"X\",\"capacity\":1}}").status());
        assertEquals(200, as(STAFF_D1, "GET", "/me", null).status(), "people can still sign in");

        ok(as(PSA, "PATCH", ALL + "/1/status", "{\"newStatus\":\"Active\"}"));
        ok(as(ADMIN_D1, "PUT", path, "{\"name\":\"New\"}"));
        assertEquals(1, ok(as(ADMIN_D1, "GET", "/portfolio/summary", null)).get("overdueItems").asInt());
    }

    private JsonNode newest() {
        return ok(as(PSA, "GET", "/audit-log?entityType=WORKSPACE", null)).at("/content/0");
    }

    private Reply undo(long actor, JsonNode entry) {
        return as(actor, "POST", "/audit-log/" + entry.at("/entry/id").asLong() + "/rollback", null);
    }

    @Test
    void changesAreInTheAuditLogAndCanBeRolledBack() {
        int id = created("Delhi");
        JsonNode made = newest();
        assertEquals("WORKSPACE_CREATED " + id, made.at("/entry/action").asString() + " " + made.get("workspaceId").asInt());

        ok(as(PSA, "PUT", ALL + "/" + id, "{\"workspaceName\":\"Mumbai\",\"city\":\"Mumbai\"}"));
        JsonNode edit = newest();
        ok(as(PSA, "PUT", ALL + "/" + id, "{\"workspaceName\":\"Mumbai\",\"city\":\"Mumbai\",\"address\":\"1 Road\"}"));
        assertEquals(204, undo(PSA, edit).status(), "another field was changed afterwards, which stays");
        JsonNode w = workspace(id);
        assertEquals("Delhi 1 Road", w.get("workspaceName").asString() + " " + w.get("address").asString());
        assertTrue(w.path("city").isMissingNode() || w.get("city").isNull());
        assertEquals("ROLLBACK_NOT_POSSIBLE", undo(PSA, edit).code());

        ok(as(PSA, "PATCH", ALL + "/" + id + "/status", "{\"newStatus\":\"Inactive\"}"));
        JsonNode off = newest();
        assertEquals(403, undo(ADMIN_D1, off).status());
        assertEquals(204, undo(PSA, off).status());
        assertEquals("Active", workspace(id).get("status").asString());
        assertEquals(204, undo(PSA, made).status(), "a created workspace becomes inactive");
        assertEquals("Inactive", workspace(id).get("status").asString());
        assertEquals(0, ok(as(ADMIN_D1, "GET", "/audit-log", null)).get("totalElements").asInt(), "an Admin does not see it");
        assertTrue(ok(as(PSA, "GET", "/audit-log?workspaceId=" + id, null)).get("totalElements").asInt() >= 6);
    }
}
