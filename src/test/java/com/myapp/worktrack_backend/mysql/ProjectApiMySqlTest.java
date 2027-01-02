package com.myapp.worktrack_backend.mysql;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import tools.jackson.databind.JsonNode;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;

import static org.junit.jupiter.api.Assertions.*;

/** Phase 2: project details, lifecycle, lists and history. */
@EnabledIfEnvironmentVariable(named = ScratchMySqlDatabase.ENV_URL, matches = ".+")
class ProjectApiMySqlTest extends MySqlApiTestBase {

    private Reply edit(long actor, long project, String body) {
        return as(actor, "PUT", "/projects/" + project, body);
    }

    private Reply status(long actor, long project, String status) {
        return as(actor, "PATCH", "/projects/" + project + "/status", "{\"newStatus\":\"" + status + "\"}");
    }

    private JsonNode history(long actor, long project) {
        return as(actor, "GET", "/projects/" + project + "/activity", null).json().get("content");
    }

    @ParameterizedTest
    @CsvSource({"OWNER,200", "MANAGER,200", "CONTRIBUTOR,403", "VIEWER,403"})
    void projectRoleDecidesWhoEditsDetails(String role, int expected) {
        long p = project(ADMIN_D1, "A", "D1");
        member(ADMIN_D1, p, STAFF_D1, role);
        assertEquals(expected, edit(STAFF_D1, p, "{\"name\":\"New\"}").status());
        assertEquals(403, status(STAFF_D1, p, "ACTIVE").status(), "the status stays with Admin and Super-Admin");
    }

    @Test
    void outsidersCanNeitherReadNorEdit() {
        long p = project(ADMIN_D1, "A", "D1");
        for (long actor : List.of(STAFF_D1, STAFF_D2, ADMIN_D2, ADMIN_W2)) {
            assertEquals(403, as(actor, "GET", "/projects/" + p, null).status());
            assertEquals(403, edit(actor, p, "{\"name\":\"x\"}").status());
            assertEquals(403, status(actor, p, "ACTIVE").status());
            assertEquals(403, as(actor, "GET", "/projects/" + p + "/activity", null).status());
        }
        assertEquals(200, edit(TEMP_SA, p, "{\"name\":\"x\"}").status());
    }

    @Test
    void datesAreCheckedAgainstEachOtherAndCompletionIsRecorded() {
        String create = "{\"projectKey\":\"D\",\"name\":\"n\",\"workspaceId\":1,\"deptId\":\"D1\",\"startDate\":\"2026-03-01\",\"targetEndDate\":\"%s\"}";
        assertEquals(400, as(ADMIN_D1, "POST", "/projects", create.formatted("2026-02-28")).status());
        long p = as(ADMIN_D1, "POST", "/projects", create.formatted("2026-04-01")).json().get("projectId").asLong();
        assertEquals(400, edit(ADMIN_D1, p, "{\"targetEndDate\":\"2026-02-01\"}").status());
        assertEquals(400, edit(ADMIN_D1, p, "{\"startDate\":\"2026-05-01\"}").status());
        assertEquals(400, edit(ADMIN_D1, p, "{\"actualCompletionDate\":\"2026-02-01\"}").status());
        assertEquals(400, edit(ADMIN_D1, p, "{\"actualCompletionDate\":\"2999-01-01\"}").status());
        assertEquals(400, edit(ADMIN_D1, p, "{\"name\":\"  \"}").status());

        assertEquals(200, status(ADMIN_D1, p, "ACTIVE").status());
        Reply done = status(ADMIN_D1, p, "COMPLETED");
        assertEquals(200, done.status(), done.toString());
        assertEquals(LocalDate.now().toString(), done.json().get("actualCompletionDate").asString());
    }

    @Test
    void aCompletionDateEnteredBeforehandIsKeptAndACancelledProjectHasNone() {
        long p = project(ADMIN_D1, "A", "D1");
        long q = project(ADMIN_D1, "B", "D1");
        for (long id : List.of(p, q)) {
            assertEquals(200, edit(ADMIN_D1, id, "{\"actualCompletionDate\":\"2026-06-01\"}").status());
            assertEquals(200, status(ADMIN_D1, id, "ACTIVE").status());
        }
        assertEquals("2026-06-01", status(ADMIN_D1, p, "COMPLETED").json().get("actualCompletionDate").asString());
        assertTrue(status(ADMIN_D1, q, "CANCELLED").json().get("actualCompletionDate").isNull());
    }

    @ParameterizedTest
    @ValueSource(strings = {"COMPLETED", "CANCELLED"})
    void closedProjectsAreReadOnlyForEveryoneButStayVisible(String closed) {
        long p = project(ADMIN_D1, "A", "D1");
        member(ADMIN_D1, p, STAFF_D1, "VIEWER");
        long membership = jdbc.queryForObject("select id from project_members where project_id = ? and employee_id = ?", Long.class, p, STAFF_D1);
        status(ADMIN_D1, p, "ACTIVE");
        assertEquals(200, status(ADMIN_D1, p, closed).status());

        String members = "/projects/" + p + "/members";
        for (long actor : List.of(ADMIN_D1, PSA)) {
            for (Reply r : List.of(
                    edit(actor, p, "{\"name\":\"x\"}"),
                    as(actor, "POST", members, "{\"empId\":\"%s\",\"role\":\"VIEWER\"}".formatted(emp(STAFF2_D1))),
                    as(actor, "PUT", members + "/" + membership + "/role", "{\"role\":\"CONTRIBUTOR\"}"),
                    as(actor, "DELETE", members + "/" + membership, null))) {
                assertEquals(409, r.status(), r.toString());
                assertEquals("PROJECT_CLOSED", r.code());
            }
            assertEquals(422, status(actor, p, "ACTIVE").status());
        }
        assertEquals(403, edit(STAFF_D2, p, "{\"name\":\"x\"}").status(), "an outsider does not learn that it is closed");
        assertEquals(200, as(STAFF_D1, "GET", "/projects/" + p, null).status());
        assertEquals(200, as(STAFF_D1, "GET", members, null).status());
        assertFalse(history(STAFF_D1, p).isEmpty());
    }

    @Test
    void anActiveSprintBlocksClosing() {
        long p = project(ADMIN_D1, "A", "D1");
        status(ADMIN_D1, p, "ACTIVE");
        long s = sprint(ADMIN_D1, p);
        assertEquals(200, as(ADMIN_D1, "POST", "/projects/" + p + "/sprints/" + s + "/start", null).status());
        for (String closed : List.of("COMPLETED", "CANCELLED")) {
            Reply r = status(ADMIN_D1, p, closed);
            assertEquals(409, r.status());
            assertEquals("PROJECT_HAS_ACTIVE_SPRINT", r.code());
        }
        assertEquals(200, as(ADMIN_D1, "POST", "/projects/" + p + "/sprints/" + s + "/cancel", null).status());
        assertEquals(200, status(ADMIN_D1, p, "COMPLETED").status());
    }

    @Test
    void parallelStatusChangesApplyOnce() throws Exception {
        for (int round = 0; round < 5; round++) {
            long p = project(ADMIN_D1, "R" + round, "D1");
            status(ADMIN_D1, p, "ACTIVE");
            List<Callable<Reply>> calls = new ArrayList<>();
            for (String to : List.of("COMPLETED", "CANCELLED", "COMPLETED", "CANCELLED")) {
                calls.add(() -> status(ADMIN_D1, p, to));
            }
            List<Reply> replies = together(calls);
            assertEquals(1, having(replies, 200), replies.toString());
            assertEquals(3, having(replies, 422), replies.toString());
            assertEquals(2, count("select count(*) from activity_logs where project_id = ? and action = 'PROJECT_STATUS_CHANGED'", p));
        }
    }

    @Test
    void noEditSlipsInWhileTheProjectIsBeingClosed() throws Exception {
        for (int round = 0; round < 5; round++) {
            long p = project(ADMIN_D1, "R" + round, "D1");
            List<Reply> replies = together(List.of(
                    () -> status(ADMIN_D1, p, "CANCELLED"),
                    () -> edit(ADMIN_D1, p, "{\"name\":\"late\"}"),
                    () -> as(ADMIN_D1, "POST", "/projects/" + p + "/members", "{\"empId\":\"%s\",\"role\":\"VIEWER\"}".formatted(emp(STAFF_D1)))));
            assertEquals(200, replies.get(0).status());
            assertEquals("CANCELLED", jdbc.queryForObject("select status from project where project_id = ?", String.class, p), "the edit must not write the old status back");
            // whatever was accepted must be older than the closing entry
            Long closing = jdbc.queryForObject("select id from activity_logs where project_id = ? and action = 'PROJECT_STATUS_CHANGED'", Long.class, p);
            assertEquals(0, count("select count(*) from activity_logs where project_id = ? and id > ?", p, closing));
        }
    }

    @Test
    void changesAreRecordedWithActorAndOldAndNewValues() {
        long p = project(ADMIN_D1, "A", "D1");
        edit(ADMIN_D1, p, "{\"name\":\"Renamed\",\"description\":\"d\"}");
        edit(ADMIN_D1, p, "{\"name\":\"Renamed\"}");
        status(ADMIN_D1, p, "ACTIVE");
        assertEquals(400, edit(ADMIN_D1, p, "{\"actualCompletionDate\":\"2999-01-01\"}").status());

        JsonNode log = history(ADMIN_D1, p);
        assertEquals(3, log.size(), "an edit that changes nothing and a rejected edit leave no entry: " + log);
        assertEquals("PROJECT_STATUS_CHANGED", log.get(0).get("action").asString());
        assertEquals("DRAFT", log.get(0).get("oldValue").asString());
        assertEquals("ACTIVE", log.get(0).get("newValue").asString());
        JsonNode edit = log.get(1);
        assertEquals("PROJECT_UPDATED", edit.get("action").asString());
        assertEquals(emp(ADMIN_D1), edit.get("actorEmpId").asString());
        JsonNode before = JSON.readTree(edit.get("oldValue").asString());
        JsonNode after = JSON.readTree(edit.get("newValue").asString());
        assertEquals("Secret A", before.get("name").asString());
        assertEquals("Renamed", after.get("name").asString());
        assertTrue(before.get("description").isNull());
        assertEquals("PROJECT_CREATED", log.get(2).get("action").asString());
    }

    @Test
    void aChangeIsRolledBackWhenItsHistoryCannotBeWritten() {
        long p = project(ADMIN_D1, "A", "D1");
        jdbc.execute("create trigger fail_activity before insert on activity_logs for each row signal sqlstate '45000' set message_text = 'test'");
        try {
            assertTrue(edit(ADMIN_D1, p, "{\"name\":\"unrecorded\"}").status() >= 400);
        } finally {
            jdbc.execute("drop trigger fail_activity");
        }
        assertEquals("Secret A", jdbc.queryForObject("select name from project where project_id = ?", String.class, p));
    }

    @Test
    void myProjectsShowsOnlyActiveMembershipsWithMyRole() {
        long a = project(ADMIN_D1, "A", "D1");
        long b = project(ADMIN_D1, "B", "D1");
        project(ADMIN_D1, "C", "D1");
        long d = project(ADMIN_D1, "D", "D1");
        member(ADMIN_D1, a, STAFF_D1, "CONTRIBUTOR");
        member(ADMIN_D1, b, STAFF_D1, "MANAGER");
        member(ADMIN_D1, d, STAFF_D1, "VIEWER");
        long membership = jdbc.queryForObject("select id from project_members where project_id = ? and employee_id = ?", Long.class, d, STAFF_D1);
        as(ADMIN_D1, "DELETE", "/projects/" + d + "/members/" + membership, null);
        status(ADMIN_D1, b, "ACTIVE");

        JsonNode mine = as(STAFF_D1, "GET", "/projects/mine?sort=projectKey,desc", null).json().get("content");
        assertEquals(2, mine.size(), mine.toString());
        assertEquals("B", mine.get(0).get("project").get("projectKey").asString());
        assertEquals("MANAGER", mine.get(0).get("myRole").asString());
        assertEquals(1, as(STAFF_D1, "GET", "/projects/mine?status=ACTIVE", null).json().get("content").size());
        assertEquals(400, as(STAFF_D1, "GET", "/projects/mine?status=NOPE", null).status());
        assertEquals(400, as(STAFF_D1, "GET", "/projects/mine?sort=nope", null).status());
        assertEquals(0, as(STAFF_D2, "GET", "/projects/mine", null).json().get("content").size());
        assertEquals(401, send("GET", "/projects/mine", null, null).status());
    }

    @Test
    void approversSeeOnlyApplicationsInTheirScope() {
        registered("one@example.com");
        String rejected = registered("two@example.com");
        as(ADMIN_D1, "POST", "/admin/reject/" + rejected, null);
        String path = "/admin/registrations";

        JsonNode pending = as(ADMIN_D1, "GET", path, null).json().get("content");
        assertEquals(1, pending.size());
        assertEquals("one@example.com", pending.get(0).get("workEmail").asString());
        assertFalse(pending.get(0).has("birthDate"));
        assertEquals(1, as(ADMIN_D1, "GET", path + "?status=Rejected", null).json().get("content").size());
        assertEquals(0, as(ADMIN_D2, "GET", path, null).json().get("content").size());
        assertEquals(0, as(ADMIN_D2, "GET", path + "?workspaceId=1&departmentId=D1", null).json().get("content").size());
        assertEquals(0, as(ADMIN_W2, "GET", path, null).json().get("content").size());
        assertEquals(1, as(TEMP_SA, "GET", path, null).json().get("content").size());
        assertEquals(0, as(TEMP_SA, "GET", path + "?workspaceId=2", null).json().get("content").size());
        assertEquals(403, as(STAFF_D1, "GET", path, null).status());
        assertEquals(400, as(ADMIN_D1, "GET", path + "?status=x", null).status());
        assertEquals(401, send("GET", path, null, null).status());
    }

    @Test
    void aKeyIsCheckedBeforeTheProjectIsCreated() {
        String check = "/projects/key-check?workspaceId=1&deptId=D1&key=";
        assertTrue(as(ADMIN_D1, "GET", check + "web", null).json().get("available").asBoolean());
        project(ADMIN_D1, "WEB", "D1");
        project(ADMIN_D1, "WEB2", "D1");
        project(ADMIN_D1, "WEB3-X", "D1");
        var taken = as(ADMIN_D1, "GET", check + "web", null).json();
        assertFalse(taken.get("available").asBoolean());
        assertEquals("WEB", taken.get("projectKey").asString());
        assertEquals("WEB3", taken.get("suggestion").asString());
        assertEquals("WEB3", as(ADMIN_D1, "GET", check + "WEB2", null).json().get("suggestion").asString());
        assertTrue(as(PSA, "GET", check.replace("D1", "D2") + "WEB", null).json().get("available").asBoolean(), "another department may use the same key");
        assertEquals(400, as(ADMIN_D1, "GET", check + "a%20b", null).status());
        assertEquals(403, as(STAFF_D1, "GET", check + "WEB", null).status());
        assertEquals(403, as(ADMIN_D2, "GET", check + "WEB", null).status());
        // Whoever is faster gets the key, whatever the check said before
        Reply second = as(ADMIN_D1, "POST", "/projects", "{\"projectKey\":\"web\",\"name\":\"n\",\"workspaceId\":1,\"deptId\":\"D1\"}");
        assertEquals(409, second.status(), second.toString());
    }
}
