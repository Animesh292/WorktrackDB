package com.myapp.worktrack_backend.mysql;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import tools.jackson.databind.JsonNode;

import java.util.List;
import java.util.stream.StreamSupport;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Phase 7: figures and lists, and that nobody sees another department, workspace or project in them.
 * Projects: A and CLOSED in workspace 1 department D1, B in D2, C in workspace 2 department D1.
 */
@EnabledIfEnvironmentVariable(named = ScratchMySqlDatabase.ENV_URL, matches = ".+")
class DashboardApiMySqlTest extends MySqlApiTestBase {

    private static final long MANAGER = 11, OUTSIDER = 13;
    private static final String DEPARTMENT = "/dashboards/department/1/D1";
    private long a, sprint;

    @BeforeEach
    void projectsInSeveralDepartments() {
        employee(MANAGER, "Staff", 1, "D1");
        employee(OUTSIDER, "Staff", 1, "D1");
        a = project(ADMIN_D1, "A", "D1");
        member(ADMIN_D1, a, MANAGER, "MANAGER");
        member(ADMIN_D1, a, STAFF_D1, "CONTRIBUTOR");
        sprint = sprint(MANAGER, a);
        as(MANAGER, "POST", "/projects/" + a + "/sprints/" + sprint + "/start", null);
        add(a, "a-open", "READY", STAFF_D1, MANAGER, 1, sprint);
        add(a, "a-late", "IN_PROGRESS", STAFF_D1, MANAGER, -1, sprint);
        add(a, "a-blocked", "BLOCKED", MANAGER, STAFF_D1, 1, null);
        add(a, "a-review", "IN_REVIEW", STAFF_D1, MANAGER, 1, null);
        add(a, "a-done", "COMPLETED", STAFF_D1, MANAGER, -1, sprint);

        long b = project(ADMIN_D2, "B", "D2");
        add(b, "b-review", "IN_REVIEW", STAFF_D2, STAFF_D1, -1, null);
        long c = as(ADMIN_W2, "POST", "/projects", "{\"projectKey\":\"C\",\"name\":\"C\",\"workspaceId\":2,\"deptId\":\"D1\"}").json().get("projectId").asLong();
        add(c, "c-blocked", "BLOCKED", ADMIN_W2, ADMIN_W2, -1, null);
        long closed = project(ADMIN_D1, "CLOSED", "D1");
        for (String status : List.of("BLOCKED", "IN_REVIEW")) {
            add(closed, "closed-" + status, status, ADMIN_D1, ADMIN_D1, -1, null);
        }
        jdbc.update("update project set status = 'CANCELLED' where project_id = ?", closed);
    }

    private void add(long project, String title, String status, long assignee, long reporter, int dueInDays, Long sprint) {
        jdbc.update("""
                insert into work_items(project_id, item_key, item_number, title, type, status, priority, estimation_points, assignee_id, reporter_emp_id, sprint_id, due_date, created_at, updated_at)
                select ?, ?, coalesce(max(item_number), 0) + 1, ?, 'WORK_ITEM', ?, 'MEDIUM', 2, ?, ?, ?, ?, now(), now() from work_items where project_id = ?""",
                project, title, title, status, assignee, emp(reporter), sprint, java.time.LocalDate.now().plusDays(dueInDays), project);
    }

    private JsonNode get(long actor, String path) {
        Reply r = as(actor, "GET", path, null);
        assertEquals(200, r.status(), path + " " + r);
        return r.json();
    }

    private List<String> titles(long actor, String path) {
        return StreamSupport.stream(get(actor, path).get("content").spliterator(), false).map(n -> n.get("title").asString()).sorted().toList();
    }

    private static List<Integer> numbers(JsonNode node, String... fields) {
        return java.util.Arrays.stream(fields).map(f -> node.get(f).asInt()).toList();
    }

    private List<String> people(long actor, String query) {
        return StreamSupport.stream(get(actor, "/dashboards/employees?size=100" + query).get("content").spliterator(), false).map(n -> n.get("empId").asString()).toList();
    }

    private List<String> emps(long... ids) {
        return java.util.Arrays.stream(ids).mapToObj(MySqlApiTestBase::emp).sorted().toList();
    }

    @Test
    void aSuperAdminFindsEverybodyAndAnAdminOnlyTheirDepartments() {
        assertEquals(emps(PSA, TEMP_SA, ADMIN_D1, STAFF_D1, STAFF2_D1, STAFF_D2, ADMIN_D2, PSA2, ADMIN_W2, TEMP_SA2, MANAGER, OUTSIDER), people(PSA, ""));
        assertEquals(emps(ADMIN_D1, STAFF_D1, STAFF2_D1, STAFF_D2, ADMIN_D2, MANAGER, OUTSIDER), people(PSA, "&workspaceId=1"));
        assertEquals(emps(STAFF_D2, ADMIN_D2), people(PSA, "&workspaceId=1&deptId=D2"));
        assertEquals(emps(STAFF_D1), people(PSA, "&q=" + emp(STAFF_D1).toLowerCase()));
        List<String> own = emps(ADMIN_D1, STAFF_D1, STAFF2_D1, MANAGER, OUTSIDER);
        assertEquals(own, people(ADMIN_D1, ""));
        assertEquals(own, people(ADMIN_D1, "&workspaceId=1"));
        assertEquals(List.of(), people(ADMIN_D1, "&workspaceId=1&deptId=D2"));
        assertEquals(List.of(), people(ADMIN_D1, "&workspaceId=2"));
        assertEquals(403, as(STAFF_D1, "GET", "/dashboards/employees", null).status());
        assertEquals(400, as(PSA, "GET", "/dashboards/employees?deptId=D1", null).status());

        JsonNode staff = get(PSA, "/dashboards/employees?q=" + emp(STAFF_D1)).get("content").get(0);
        assertEquals(List.of(3, 1, 0, 1, 1), numbers(staff, "openItems", "inReviewItems", "blockedItems", "overdueItems", "completedItems"));
        assertEquals("Dev", staff.get("departments").get(0).get("deptName").asString());
        // Somebody who is also in another workspace: an Admin sees neither that department nor the work there
        jdbc.update("insert into emp_workspace(emp_id, work_id, dept_id) values (?, 2, 'D1')", emp(STAFF_D1));
        assertEquals(2, get(PSA, "/dashboards/employees?q=" + emp(STAFF_D1)).get("content").get(0).get("departments").size());
        assertEquals(1, get(ADMIN_D1, "/dashboards/employees?q=" + emp(STAFF_D1)).get("content").get(0).get("departments").size());
    }

    @Test
    void personalFiguresMatchThePersonalLists() {
        JsonNode mine = get(STAFF_D1, "/dashboards/staff");
        assertEquals(List.of(1, 4, 1, 3, 0, 1, 0), numbers(mine, "myAccessibleProjectsCount", "myAssignedItemsCount", "myReportedItemsCount",
                "myActiveSprintItemsCount", "myBlockedItemsCount", "myOverdueItemsCount", "myPendingReviewsCount"));
        assertEquals(List.of("a-done", "a-late", "a-open", "a-review"), titles(STAFF_D1, "/dashboards/staff/work-items"));
        assertEquals(List.of("a-late"), titles(STAFF_D1, "/dashboards/staff/work-items?overdue=true"));
        assertEquals(List.of("a-blocked"), titles(STAFF_D1, "/dashboards/staff/work-items?scope=REPORTED"), "b-review is in a project they cannot open");
        assertEquals(List.of(), titles(STAFF_D1, "/dashboards/staff/work-items?scope=REVIEW"), "a CONTRIBUTOR does not review");
        assertEquals(List.of("a-late"), titles(STAFF_D1, "/dashboards/staff/work-items?q=LATE&status=IN_PROGRESS"));
        assertEquals("a-late", get(STAFF_D1, "/dashboards/staff/work-items?sort=dueDate&status=IN_PROGRESS").get("content").get(0).get("title").asString());
        assertEquals(1, get(MANAGER, "/dashboards/staff").get("myPendingReviewsCount").asInt());
        assertEquals(1, get(MANAGER, "/dashboards/staff").get("myBlockedItemsCount").asInt());
    }

    /** 11 MANAGER in A, 3 Admin of D1, 7 Admin of D2, 9 Admin in workspace 2, 2 Super-Admin, 13 without a project. */
    @ParameterizedTest
    @CsvSource({"11,a-review", "3,a-review", "7,b-review", "9,''", "2,a-review b-review", "13,''"})
    void pendingReviewsAreLimitedToTheReviewersScope(long actor, String expected) {
        List<String> found = titles(actor, "/dashboards/staff/work-items?scope=REVIEW");
        assertEquals(expected, String.join(" ", found));
        assertEquals(found.size(), get(actor, "/dashboards/staff").get("myPendingReviewsCount").asInt());
    }

    @Test
    void leavingAProjectHidesItsItemsAndActivity() {
        assertTrue(get(STAFF_D1, "/dashboards/staff/activity").get("totalElements").asInt() > 0);
        jdbc.update("update project_members set status = 'REMOVED' where employee_id = ?", STAFF_D1);
        for (String scope : List.of("ASSIGNED", "REPORTED", "REVIEW")) {
            assertEquals(List.of(), titles(STAFF_D1, "/dashboards/staff/work-items?includeClosedProjects=true&scope=" + scope));
        }
        assertEquals(0, get(STAFF_D1, "/dashboards/staff/activity").get("totalElements").asInt());
        JsonNode mine = get(STAFF_D1, "/dashboards/staff");
        assertEquals(List.of(0, 0, 0, 0, 0), numbers(mine, "myAssignedItemsCount", "myReportedItemsCount", "myActiveSprintItemsCount", "myOverdueItemsCount", "myPendingReviewsCount"));
    }

    @Test
    void activityShowsOnlyAccessibleProjects() {
        long all = count("select count(*) from activity_logs");
        long inA = count("select count(*) from activity_logs where project_id = ?", a);
        long inD1 = count("select count(*) from activity_logs l join project p on p.project_id = l.project_id where p.workspace_id = 1 and p.dept_id = 'D1'");
        assertTrue(inA < inD1 && inD1 < all);
        assertEquals(all, get(TEMP_SA, "/dashboards/staff/activity").get("totalElements").asLong());
        assertEquals(inD1, get(ADMIN_D1, "/dashboards/staff/activity").get("totalElements").asLong());
        assertEquals(inA, get(MANAGER, "/dashboards/staff/activity").get("totalElements").asLong());
        assertEquals(0, get(OUTSIDER, "/dashboards/staff/activity").get("totalElements").asLong());
        assertEquals(inD1, get(ADMIN_D1, DEPARTMENT + "/activity").get("totalElements").asLong());
    }

    @Test
    void departmentFiguresMatchTheDepartmentLists() {
        JsonNode d = get(ADMIN_D1, DEPARTMENT);
        assertEquals(List.of(2, 1, 1, 1, 1), numbers(d, "totalProjects", "activeSprintsCount", "blockedItemsCount", "overdueItemsCount", "pendingReviewsCount"));
        assertEquals(List.of("a-blocked"), titles(ADMIN_D1, DEPARTMENT + "/work-items?status=BLOCKED"));
        assertEquals(List.of("a-late"), titles(ADMIN_D1, DEPARTMENT + "/work-items?overdue=true"));
        assertEquals(List.of("a-review"), titles(ADMIN_D1, DEPARTMENT + "/work-items?status=IN_REVIEW"));
        assertEquals(List.of("a-review", "closed-IN_REVIEW"), titles(ADMIN_D1, DEPARTMENT + "/work-items?status=IN_REVIEW&includeClosedProjects=true"));

        JsonNode sprints = get(ADMIN_D1, DEPARTMENT + "/sprints").get("content");
        assertEquals(1, sprints.size());
        assertEquals(List.of((int) sprint, (int) a, 3, 1, 0, 0, 6, 2), numbers(sprints.get(0), "sprintId", "projectId", "totalItems", "completedItems",
                "cancelledItems", "blockedItems", "totalPoints", "completedPoints"));

        named(STAFF_D1, "Ravi", "Kumar");
        JsonNode employees = get(ADMIN_D1, DEPARTMENT + "/employees?sort=nonsense");
        assertEquals("Ravi Kumar", employees.get("content").get(1).get("firstName").asString() + " " + employees.get("content").get(1).get("lastName").asString());
        assertTrue(employees.get("content").get(0).get("firstName").isNull());
        assertEquals(List.of(emp(ADMIN_D1), emp(STAFF_D1), emp(STAFF2_D1), emp(MANAGER), emp(OUTSIDER)),
                StreamSupport.stream(employees.get("content").spliterator(), false).map(n -> n.get("empId").asString()).toList());
        assertEquals(List.of(3, 1, 0, 1, 1), numbers(employees.get("content").get(1), "openItems", "inReviewItems", "blockedItems", "overdueItems", "completedItems"));
        assertEquals(List.of(0, 0, 0, 0, 0), numbers(employees.get("content").get(0), "openItems", "inReviewItems", "blockedItems", "overdueItems", "completedItems"));
    }

    @ParameterizedTest
    @CsvSource({"3,200", "2,200", "7,403", "9,403", "11,403", "4,403"})
    void departmentListsAreForItsAdminAndSuperAdmins(long actor, int expected) {
        for (String list : List.of("", "/work-items", "/employees", "/sprints", "/activity")) {
            assertEquals(expected, as(actor, "GET", DEPARTMENT + list, null).status(), list);
        }
        assertEquals(actor == TEMP_SA ? 404 : 403, as(actor, "GET", "/dashboards/department/1/NOPE/employees", null).status());
        int global = actor == TEMP_SA ? 200 : 403;
        assertEquals(global, as(actor, "GET", "/dashboards/super-admin", null).status());
        assertEquals(global, as(actor, "GET", "/dashboards/super-admin/departments", null).status());
    }

    @Test
    void superAdminSeesEveryDepartment() {
        JsonNode all = get(TEMP_SA, "/dashboards/super-admin");
        assertEquals(List.of(2, 3, 2, 1), numbers(all, "blockedWorkItemsCount", "overdueWorkItemsCount", "pendingReviewsCount", "activeSprintsCount"));
        named(ADMIN_D1, "Kiran", "Rao");
        JsonNode rows = get(TEMP_SA, "/dashboards/super-admin/departments").get("content");
        assertEquals("Kiran Rao", rows.get(0).get("departmentHeadFirstName").asString() + " " + rows.get(0).get("departmentHeadLastName").asString());
        assertEquals(List.of("1 D1", "1 D2", "2 D1"), StreamSupport.stream(rows.spliterator(), false)
                .map(n -> n.get("workspaceId").asInt() + " " + n.get("deptId").asString()).toList());
        String[] fields = {"employees", "openProjects", "activeSprints", "blockedItems", "overdueItems", "pendingReviews"};
        assertEquals(List.of(5, 1, 1, 1, 1, 1), numbers(rows.get(0), fields));
        assertEquals(List.of(2, 1, 0, 0, 1, 1), numbers(rows.get(1), fields));
        assertEquals(List.of(1, 1, 0, 1, 1, 0), numbers(rows.get(2), fields));
        assertEquals(emp(ADMIN_D1), rows.get(0).get("departmentHeadEmpId").asString());
        assertTrue(rows.get(2).get("departmentHeadEmpId").isNull());
    }

    @Test
    void unknownFilterValuesAreRefused() {
        for (String query : List.of("scope=NOPE", "status=NOPE", "overdue=maybe", "sprintId=x", "sort=nonsense")) {
            assertEquals(400, as(STAFF_D1, "GET", "/dashboards/staff/work-items?" + query, null).status(), query);
        }
    }
}
