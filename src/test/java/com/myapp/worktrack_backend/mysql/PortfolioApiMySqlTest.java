package com.myapp.worktrack_backend.mysql;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import tools.jackson.databind.JsonNode;

import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** Overviews across projects, the audit log, retiring projects and inactive departments. */
@EnabledIfEnvironmentVariable(named = ScratchMySqlDatabase.ENV_URL, matches = ".+")
class PortfolioApiMySqlTest extends MySqlApiTestBase {
    private static final String ALL = "/portfolio/projects?order=NAME";
    private final LocalDate today = LocalDate.now();
    private long good, late, behind, risk, draft;

    @BeforeEach
    void projectsInEveryState() {
        good = active("GOOD", "D1", -10, 10);
        items(good, 2, "COMPLETED", 1);
        items(good, 1, "READY", 1);
        late = active("LATE", "D1", -30, -1);
        behind = active("BEHIND", "D1", -50, 50); // half of the time, 30 percent of the work
        items(behind, 3, "COMPLETED", 1);
        items(behind, 7, "READY", 1);
        items(behind, 5, "CANCELLED", -1);
        risk = active("RISK", "D2", null, null);
        items(risk, 1, "BLOCKED", 1);
        items(risk, 1, "IN_PROGRESS", -1);
        draft = project(ADMIN_D1, "DRAFT", "D1");
    }

    private long active(String key, String dept, Integer start, Integer target) {
        long id = project(dept.equals("D1") ? ADMIN_D1 : ADMIN_D2, key, dept);
        jdbc.update("update project set status = 'ACTIVE', start_date = ?, target_end_date = ? where project_id = ?",
                start == null ? null : today.plusDays(start), target == null ? null : today.plusDays(target), id);
        return id;
    }

    private void items(long project, int count, String status, int dueInDays) {
        for (int i = 0; i < count; i++) {
            jdbc.update("insert into work_items(project_id, item_key, item_number, title, type, status, priority, reporter_emp_id, due_date, created_at, updated_at)"
                    + " select ?, uuid(), coalesce(max(item_number), 0) + 1, 't', 'WORK_ITEM', ?, 'MEDIUM', 'EM000003', ?, now(), now() from work_items where project_id = ?",
                    project, status, today.plusDays(dueInDays), project);
        }
    }

    private JsonNode get(long actor, String path) {
        Reply r = as(actor, "GET", path, null);
        assertEquals(200, r.status(), path + " " + r);
        return r.json();
    }

    private String keys(long actor, String path) {
        return String.join(" ", get(actor, path).get("content").valueStream().map(p -> p.get("projectKey").asString()).toList());
    }

    private int move(long actor, long project, String status) {
        return as(actor, "PATCH", "/projects/" + project + "/status", "{\"newStatus\":\"" + status + "\"}").status();
    }

    @Test
    void healthFollowsDatesAndWorkAndTheWorstComesFirst() {
        assertEquals("LATE BEHIND RISK GOOD DRAFT", keys(PSA, "/portfolio/projects"));
        for (JsonNode p : get(PSA, "/portfolio/projects").get("content")) {
            String expected = switch (p.get("projectKey").asString()) {
                case "GOOD" -> "ON_TRACK"; case "RISK" -> "AT_RISK"; case "DRAFT" -> null; default -> p.get("projectKey").asString();
            };
            assertEquals(expected, p.get("health").isNull() ? null : p.get("health").asString());
            if (expected != null) { // the filter agrees
                assertTrue(keys(PSA, "/portfolio/projects?health=" + expected).contains(p.get("projectKey").asString()));
            }
        }
        assertEquals("LATE BEHIND", keys(PSA, "/portfolio/projects?health=LATE&health=BEHIND"));
        JsonNode b = get(PSA, "/portfolio/projects?q=behi").get("content").get(0);
        assertEquals("10 3 0 0 1", "%d %d %d %d %d".formatted(b.get("totalItems").asInt(), b.get("completedItems").asInt(), b.get("blockedItems").asInt(), b.get("overdueItems").asInt(), b.get("members").asInt()));
    }

    /** Exactly 20 points behind counts, a little less does not. */
    @ParameterizedTest
    @CsvSource({"3,BEHIND", "4,ON_TRACK"})
    void theGapStartsAtTwentyPoints(int completed, String expected) {
        long p = active("EDGE", "D1", -50, 50);
        items(p, completed, "COMPLETED", 1);
        items(p, 10 - completed, "READY", 1);
        assertEquals(expected, get(PSA, "/portfolio/projects?q=EDGE").at("/content/0/health").asString());
        assertEquals("EDGE", keys(PSA, "/portfolio/projects?q=EDGE&health=" + expected));
    }

    @Test
    void everyoneSeesOnlyProjectsTheyCanOpen() {
        member(ADMIN_D1, good, STAFF_D1, "VIEWER");
        assertEquals("BEHIND DRAFT GOOD LATE RISK", keys(PSA, ALL));
        assertEquals("BEHIND DRAFT GOOD LATE", keys(ADMIN_D1, ALL));
        assertEquals("RISK", keys(ADMIN_D2, ALL));
        assertEquals("GOOD", keys(STAFF_D1, ALL));
        assertEquals("VIEWER", get(STAFF_D1, ALL).at("/content/0/myRole").asString());
        assertTrue(get(PSA, ALL).at("/content/0/myRole").isNull());
        assertEquals("", keys(PSA, ALL + "&mine=true"));
        assertEquals("RISK", keys(ADMIN_D2, ALL + "&mine=true"));
        assertEquals(1, get(PSA, "/dashboards/staff/work-items?scope=ALL&status=BLOCKED").get("totalElements").asInt());
        assertEquals(0, get(ADMIN_D1, "/dashboards/staff/work-items?scope=ALL&status=BLOCKED").get("totalElements").asInt());
        assertEquals("", keys(STAFF_D2, ALL));
        assertEquals("", keys(ADMIN_D1, ALL + "&workspaceId=1&deptId=D2"), "a filter never widens the scope");
        assertEquals("RISK", keys(PSA, ALL + "&workspaceId=1&deptId=D2"));
        assertEquals("GOOD", keys(PSA, "/portfolio/projects?order=DEADLINE&inUse=true&dueWithinDays=30"));
        assertEquals(400, as(PSA, "GET", "/portfolio/projects?health=NICE", null).status());
        assertEquals(400, as(PSA, "GET", "/portfolio/projects?dueWithinDays=-1", null).status());
        assertEquals(400, as(PSA, "GET", "/portfolio/projects?order=x", null).status());
        assertEquals(400, as(PSA, "GET", "/audit-log?from=yesterday", null).status());
    }

    @Test
    void theLeadIsTheFirstActiveOwner() {
        named(ADMIN_D1, "Kiran", "Shah");
        named(STAFF_D1, "Ravi", "Iyer");
        member(ADMIN_D1, good, STAFF_D1, "OWNER");
        assertEquals("Kiran", get(PSA, "/portfolio/projects?q=GOOD").at("/content/0/leadFirstName").asString());
        jdbc.update("update project_members set status = 'REMOVED' where project_id = ? and employee_id = ?", good, ADMIN_D1);
        assertEquals("Ravi", get(PSA, "/portfolio/projects?q=GOOD").at("/content/0/leadFirstName").asString());
        jdbc.update("update project_members set status = 'REMOVED' where project_id = ?", good);
        assertTrue(get(PSA, "/portfolio/projects?q=GOOD").at("/content/0/leadEmpId").isNull());
    }

    @Test
    void theSummaryAgreesWithTheLists() {
        long item = item(ADMIN_D1, good, null).json().get("id").asLong();
        for (String status : List.of("IN_PROGRESS", "COMPLETED", "IN_PROGRESS", "COMPLETED")) {
            assertEquals(200, as(ADMIN_D1, "PATCH", "/projects/" + good + "/work-items/" + item + "/status", "{\"newStatus\":\"" + status + "\"}").status());
        }
        JsonNode s = get(PSA, "/portfolio/summary");
        assertEquals("{\"AT_RISK\":1,\"BEHIND\":1,\"LATE\":1,\"ON_TRACK\":1}", s.get("projectsByHealth").toString());
        assertEquals(4, s.at("/projectsByStatus/ACTIVE").asInt());
        assertEquals(1, s.at("/workItemsByStatus/BLOCKED").asInt());
        assertEquals(1, s.get("overdueItems").asInt());
        assertEquals(2, s.get("teamMembers").asInt());
        assertEquals(12, s.get("weeks").size());
        assertEquals(21, s.at("/weeks/11/created").asInt());
        assertEquals(1, s.at("/weeks/11/completed").asInt(), "completed twice, one item");
        assertEquals(0, get(STAFF_D2, "/portfolio/summary").at("/weeks/11/created").asInt());
        assertEquals(1, get(ADMIN_D2, "/portfolio/summary").at("/projectsByHealth/AT_RISK").asInt());
        assertEquals(0, get(ADMIN_D2, "/portfolio/summary?workspaceId=1&deptId=D1").at("/projectsByHealth/LATE").asInt());
    }

    @Test
    void aRetiredProjectRestsUntilItIsRestored() {
        member(ADMIN_D1, good, STAFF_D1, "OWNER");
        assertEquals(403, move(STAFF_D1, good, "RETIRED"));
        assertEquals(403, move(ADMIN_D2, good, "RETIRED"));
        assertEquals(422, move(ADMIN_D1, draft, "RETIRED"));
        long sprint = sprint(ADMIN_D1, good);
        as(ADMIN_D1, "POST", "/projects/" + good + "/sprints/" + sprint + "/start", null);
        assertEquals(409, move(ADMIN_D1, good, "RETIRED"), "an active sprint");
        as(ADMIN_D1, "POST", "/projects/" + good + "/sprints/" + sprint + "/cancel", null);

        long assigned = item(ADMIN_D1, good, null).json().get("id").asLong();
        assertEquals(200, as(ADMIN_D1, "PATCH", "/projects/" + good + "/work-items/" + assigned + "/assignee", "{\"assigneeEmpId\":\"" + emp(STAFF_D1) + "\"}").status());
        int backlog = get(STAFF_D1, "/dashboards/staff").at("/myItemsByStatus/BACKLOG").asInt();

        assertEquals(200, move(ADMIN_D1, good, "RETIRED"));
        assertEquals(backlog - 1, get(STAFF_D1, "/dashboards/staff").at("/myItemsByStatus/BACKLOG").asInt(), "nobody can work on it now");
        assertEquals(409, item(ADMIN_D1, good, null).status());
        JsonNode mine = get(ADMIN_D1, "/projects/" + good + "/members/me/permissions");
        assertTrue(mine.get("readOnly").asBoolean());
        assertFalse(mine.get("departmentInactive").asBoolean());
        assertEquals("BEHIND DRAFT LATE", keys(ADMIN_D1, ALL + "&inUse=true"));
        assertEquals("GOOD", keys(ADMIN_D1, ALL + "&status=RETIRED"));
        assertTrue(get(ADMIN_D1, ALL + "&status=RETIRED").at("/content/0/health").isNull());
        assertEquals(422, move(ADMIN_D1, good, "COMPLETED"));
        assertEquals(200, move(ADMIN_D1, good, "ACTIVE"));
        assertEquals(201, item(ADMIN_D1, good, null).status());

        JsonNode log = get(ADMIN_D1, "/audit-log?projectId=" + good + "&entityType=PROJECT").get("content");
        assertEquals("RETIRED>ACTIVE", log.get(0).at("/entry/oldValue").asString() + ">" + log.get(0).at("/entry/newValue").asString());
        assertEquals("ACTIVE>RETIRED", log.get(1).at("/entry/oldValue").asString() + ">" + log.get(1).at("/entry/newValue").asString());
    }

    @Test
    void projectsRestWhileTheirDepartmentIsInactive() {
        jdbc.update("update department set status = 'Inactive' where dept_id = 'D2' and w_id = 1");
        JsonNode mine = get(ADMIN_D2, "/projects/" + risk + "/members/me/permissions");
        assertTrue(mine.get("readOnly").asBoolean() && mine.get("departmentInactive").asBoolean());
        assertEquals(409, item(ADMIN_D2, risk, null).status());
        assertEquals("", keys(ADMIN_D2, ALL + "&inUse=true"));
        assertEquals("", keys(PSA, "/portfolio/projects?health=AT_RISK"));
        assertTrue(get(PSA, "/portfolio/projects?q=RISK").at("/content/0/health").isNull());
        assertEquals("LATE BEHIND GOOD RISK DRAFT", keys(PSA, "/portfolio/projects"), "RISK has no health now");
        assertEquals(0, get(ADMIN_D2, "/dashboards/department/1/D2").get("blockedItemsCount").asInt());
        assertEquals(0, get(PSA, "/dashboards/super-admin").get("blockedWorkItemsCount").asInt());
        assertEquals(200, move(ADMIN_D2, risk, "RETIRED"), "it can still be retired");
        assertTrue(move(ADMIN_D2, risk, "ACTIVE") >= 400, "but not started again");

        jdbc.update("update department set status = 'Active' where dept_id = 'D2' and w_id = 1");
        assertEquals(200, move(ADMIN_D2, risk, "ACTIVE"));
        assertEquals(201, item(ADMIN_D2, risk, null).status());
    }

    @Test
    void theAuditLogNamesProjectsAndPeopleWithinTheScope() {
        named(ADMIN_D1, "Kiran", "Shah");
        named(STAFF_D1, "Ravi", "Iyer");
        member(ADMIN_D1, good, STAFF_D1, "VIEWER");
        JsonNode first = get(PSA, "/audit-log?entityType=PROJECT_MEMBER").at("/content/0");
        assertEquals("GOOD Secret GOOD", first.get("projectKey").asString() + " " + first.get("projectName").asString());
        assertEquals("Kiran Ravi", String.join(" ", first.get("people").valueStream().map(p -> p.get("firstName").asString()).toList()));

        assertEquals(count("select count(*) from activity_logs"), get(PSA, "/audit-log").get("totalElements").asInt());
        assertEquals(count("select count(*) from activity_logs where project_id = ?", risk), get(ADMIN_D2, "/audit-log").get("totalElements").asInt());
        assertEquals(0, get(ADMIN_D2, "/audit-log?projectId=" + good).get("totalElements").asInt());
        assertEquals(0, get(STAFF_D2, "/audit-log").get("totalElements").asInt());
        assertTrue(get(STAFF_D1, "/audit-log").get("content").valueStream().allMatch(e -> e.get("projectKey").asString().equals("GOOD")));
        assertEquals(1, get(PSA, "/audit-log?q=secret+late").get("totalElements").asInt());
        jdbc.update("update activity_logs set timestamp = ? where project_id = ?", today.minusDays(3).atTime(23, 59), late);
        assertEquals(1, get(PSA, "/audit-log?from=" + today.minusDays(3) + "T00:00:00&before=" + today.minusDays(2) + "T00:00:00").get("totalElements").asInt());
    }
}
