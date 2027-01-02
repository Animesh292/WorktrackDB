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

/** Phase 3: who may give and take project roles, the OWNER rules, and the permission matrix. */
@EnabledIfEnvironmentVariable(named = ScratchMySqlDatabase.ENV_URL, matches = ".+")
class MembershipApiMySqlTest extends MySqlApiTestBase {

    private static final long OTHER = 11, THIRD = 12;
    private long p;

    /** ADMIN_D1 creates the project, so that account is its first OWNER. */
    @BeforeEach
    void projectWithMembers() {
        employee(OTHER, "Staff", 1, "D1");
        employee(THIRD, "Staff", 1, "D1");
        p = project(ADMIN_D1, "A", "D1");
    }

    private Reply add(long actor, long employee, String role) {
        return as(actor, "POST", "/projects/" + p + "/members", "{\"empId\":\"%s\",\"role\":\"%s\"}".formatted(emp(employee), role));
    }

    private Reply role(long actor, long employee, String role) {
        return as(actor, "PUT", "/projects/" + p + "/members/" + id(employee) + "/role", "{\"role\":\"" + role + "\"}");
    }

    private Reply remove(long actor, long employee) {
        return as(actor, "DELETE", "/projects/" + p + "/members/" + id(employee), null);
    }

    private Reply transfer(long actor, String body) {
        return as(actor, "POST", "/projects/" + p + "/members/transfer-ownership", body);
    }

    private long id(long employee) {
        return jdbc.queryForObject("select id from project_members where project_id = ? and employee_id = ?", Long.class, p, employee);
    }

    private String roleOf(long employee) {
        return jdbc.queryForObject("select case when status = 'ACTIVE' then role else status end from project_members where project_id = ? and employee_id = ?", String.class, p, employee);
    }

    private int owners() {
        return count("select count(*) from project_members where project_id = ? and role = 'OWNER' and status = 'ACTIVE'", p);
    }

    /** Only STAFF_D1 is left as OWNER. */
    private void staffOwnsTheProject() {
        member(ADMIN_D1, p, STAFF_D1, "OWNER");
        assertEquals(200, remove(ADMIN_D1, ADMIN_D1).status());
    }

    @ParameterizedTest
    @CsvSource({"OWNER,201", "MANAGER,403", "CONTRIBUTOR,403", "VIEWER,403"})
    void onlyAnOwnerAmongMembersGrantsAndRemovesOwner(String actorRole, int grant) {
        member(ADMIN_D1, p, STAFF_D1, actorRole);
        member(ADMIN_D1, p, OTHER, "CONTRIBUTOR");
        assertEquals(grant, add(STAFF_D1, STAFF2_D1, "OWNER").status());
        assertEquals(grant == 201 ? 200 : 403, role(STAFF_D1, OTHER, "OWNER").status());
        assertEquals(grant == 201 ? 200 : 403, role(STAFF_D1, ADMIN_D1, "VIEWER").status());
        assertEquals(grant == 201 ? 200 : 403, remove(STAFF_D1, ADMIN_D1).status());
    }

    @ParameterizedTest
    @CsvSource({"1,201", "2,201", "3,201", "7,403", "9,403", "6,403", "5,403"})
    void oversightRolesGrantOwnerOnlyInTheirScope(long actor, int expected) {
        assertEquals(expected, add(actor, STAFF_D1, "OWNER").status());
    }

    @ParameterizedTest
    @CsvSource({"MANAGER", "CONTRIBUTOR", "VIEWER"})
    void nobodyPromotesThemselvesToOwner(String from) {
        member(ADMIN_D1, p, STAFF_D1, from);
        assertEquals(403, role(STAFF_D1, STAFF_D1, "OWNER").status());
        assertEquals(403, transfer(STAFF_D1, "{\"newOwnerEmpId\":\"%s\",\"currentOwnerEmpId\":\"%s\"}".formatted(emp(STAFF_D1), emp(ADMIN_D1))).status());
        assertEquals(from, roleOf(STAFF_D1));
        assertEquals("OWNER", roleOf(ADMIN_D1));
    }

    @Test
    void managerStillManagesTheOtherRoles() {
        member(ADMIN_D1, p, STAFF_D1, "MANAGER");
        assertEquals(201, add(STAFF_D1, STAFF2_D1, "VIEWER").status());
        assertEquals(200, role(STAFF_D1, STAFF2_D1, "CONTRIBUTOR").status());
        assertEquals(409, add(STAFF_D1, STAFF2_D1, "VIEWER").status());
        assertEquals(200, remove(STAFF_D1, STAFF2_D1).status());
        assertEquals(201, add(STAFF_D1, STAFF2_D1, "VIEWER").status(), "a removed member can come back");
    }

    @Test
    void theLastActiveOwnerIsProtectedFromEveryone() {
        staffOwnsTheProject();
        for (long actor : List.of(STAFF_D1, ADMIN_D1, TEMP_SA, PSA)) {
            for (Reply r : List.of(remove(actor, STAFF_D1), role(actor, STAFF_D1, "MANAGER"))) {
                assertEquals(409, r.status(), r.toString());
                assertEquals("LAST_PROJECT_OWNER", r.code());
            }
        }
        assertEquals("OWNER", roleOf(STAFF_D1));
    }

    @Test
    void anOwnerWhoCannotSignInDoesNotCountAsTheRemainingOwner() {
        member(ADMIN_D1, p, STAFF_D1, "OWNER");
        jdbc.update("update employee set employee_status = 'Suspended' where employee_id = ?", STAFF_D1);
        assertEquals("LAST_PROJECT_OWNER", remove(PSA, ADMIN_D1).code());
        assertEquals(200, remove(PSA, STAFF_D1).status(), "the suspended one can go, an active owner remains");
    }

    @Test
    void transferSwapsBothRolesAtOnce() {
        staffOwnsTheProject();
        member(ADMIN_D1, p, OTHER, "CONTRIBUTOR");
        Reply r = transfer(STAFF_D1, "{\"newOwnerEmpId\":\"%s\"}".formatted(emp(OTHER)));
        assertEquals(200, r.status(), r.toString());
        assertEquals("OWNER", roleOf(OTHER));
        assertEquals("MANAGER", roleOf(STAFF_D1));
        assertEquals(403, transfer(STAFF_D1, "{\"newOwnerEmpId\":\"%s\"}".formatted(emp(STAFF_D1))).status(), "no longer an owner");

        assertEquals(200, transfer(ADMIN_D1, "{\"newOwnerEmpId\":\"%s\",\"currentOwnerEmpId\":\"%s\",\"previousOwnerRole\":\"VIEWER\"}".formatted(emp(STAFF_D1), emp(OTHER))).status());
        assertEquals("OWNER", roleOf(STAFF_D1));
        assertEquals("VIEWER", roleOf(OTHER));
    }

    @Test
    void refusedTransfersChangeNothing() {
        staffOwnsTheProject();
        member(ADMIN_D1, p, OTHER, "CONTRIBUTOR");
        String to = "{\"newOwnerEmpId\":\"%s\"}";
        assertEquals(404, transfer(STAFF_D1, to.formatted(emp(THIRD))).status(), "not a member");
        assertEquals(400, transfer(STAFF_D1, to.formatted(emp(STAFF_D1))).status());
        assertEquals(400, transfer(STAFF_D1, "{}").status());
        assertEquals(400, transfer(STAFF_D1, "{\"newOwnerEmpId\":\"%s\",\"previousOwnerRole\":\"OWNER\"}".formatted(emp(OTHER))).status());
        assertEquals(404, transfer(ADMIN_D1, to.formatted(emp(OTHER))).status(), "an Admin who is no member must name the current owner");
        jdbc.update("update employee set employee_status = 'Suspended' where employee_id = ?", OTHER);
        assertEquals(400, transfer(STAFF_D1, to.formatted(emp(OTHER))).status());
        assertEquals("OWNER", roleOf(STAFF_D1));
        assertEquals("CONTRIBUTOR", roleOf(OTHER));
    }

    @Test
    void aFailedTransferIsRolledBackCompletely() {
        staffOwnsTheProject();
        member(ADMIN_D1, p, OTHER, "CONTRIBUTOR");
        jdbc.execute("create trigger fail_demotion before update on project_members for each row if old.role = 'OWNER' and new.role <> 'OWNER' then signal sqlstate '45000' set message_text = 'test'; end if");
        try {
            assertTrue(transfer(STAFF_D1, "{\"newOwnerEmpId\":\"%s\"}".formatted(emp(OTHER))).status() >= 400);
        } finally {
            jdbc.execute("drop trigger fail_demotion");
        }
        assertEquals("OWNER", roleOf(STAFF_D1));
        assertEquals("CONTRIBUTOR", roleOf(OTHER));
    }

    @Test
    void ownersRemovingEachOtherAtTheSameMomentLeaveOne() throws Exception {
        for (int round = 0; round < 8; round++) {
            p = project(ADMIN_D1, "R" + round, "D1");
            member(ADMIN_D1, p, STAFF_D1, "OWNER");
            member(ADMIN_D1, p, OTHER, "OWNER");
            remove(ADMIN_D1, ADMIN_D1);
            long staff = id(STAFF_D1), other = id(OTHER);
            boolean byRole = round % 2 == 0;
            List<Reply> replies = together(List.of(
                    () -> byRole ? role(STAFF_D1, OTHER, "VIEWER") : remove(STAFF_D1, OTHER),
                    () -> byRole ? role(OTHER, STAFF_D1, "VIEWER") : remove(OTHER, STAFF_D1),
                    () -> remove(ADMIN_D1, STAFF_D1),
                    () -> remove(ADMIN_D1, OTHER)));
            assertEquals(1, owners(), "round " + round + ": " + replies + staff + other);
        }
    }

    @Test
    void parallelAddsCreateOneMembership() throws Exception {
        List<Reply> replies = together(List.of(() -> add(ADMIN_D1, STAFF_D1, "VIEWER"), () -> add(PSA, STAFF_D1, "MANAGER"),
                () -> add(ADMIN_D1, STAFF_D1, "CONTRIBUTOR"), () -> add(TEMP_SA, STAFF_D1, "VIEWER")));
        assertEquals(1, having(replies, 201), replies.toString());
        assertEquals(3, having(replies, 409), replies.toString());
        assertEquals(1, count("select count(*) from activity_logs where project_id = ? and action = 'MEMBER_ADDED'", p));
    }

    @Test
    void membersMustBeActiveAndFromTheSameWorkspaceAndDepartment() {
        assertEquals(400, add(ADMIN_D1, STAFF_D2, "VIEWER").status());
        assertEquals(400, add(PSA, ADMIN_W2, "VIEWER").status(), "same department id in another workspace");
        assertEquals(404, as(ADMIN_D1, "POST", "/projects/" + p + "/members", "{\"empId\":\"EM999999\",\"role\":\"VIEWER\"}").status());
        jdbc.update("update employee set employee_status = 'Terminated' where employee_id = ?", STAFF_D1);
        assertEquals(400, add(ADMIN_D1, STAFF_D1, "VIEWER").status());
        long foreign = project(ADMIN_D2, "B", "D2");
        assertEquals(404, as(ADMIN_D1, "DELETE", "/projects/" + p + "/members/" + jdbc.queryForObject(
                "select id from project_members where project_id = ?", Long.class, foreign), null).status());
    }

    /** Somebody whose account is suspended or terminated stays in the list, and the list says so. */
    @Test
    void theListTellsWhoCanNoLongerWork() {
        assertEquals(201, add(ADMIN_D1, STAFF_D1, "CONTRIBUTOR").status());
        jdbc.update("update employee set employee_status = 'Terminated' where employee_id = ?", STAFF_D1);
        var states = new java.util.HashMap<String, String>();
        as(ADMIN_D1, "GET", "/projects/" + p + "/members", null).json().get("content").forEach(m -> states.put(m.get("empId").asString(), m.get("employeeStatus").asString()));
        assertEquals(java.util.Map.of(emp(ADMIN_D1), "Active", emp(STAFF_D1), "Terminated"), states);
    }

    /** A Super-Admin who creates a project manages it, but belongs to no department and is refused as assignee, by name. */
    @Test
    void theListTellsWhoManagesWithoutBelongingToTheDepartment() {
        long theirs = project(PSA, "SA", "D1");
        as(PSA, "POST", "/projects/" + theirs + "/members", "{\"empId\":\"%s\",\"role\":\"CONTRIBUTOR\"}".formatted(emp(STAFF_D1)));
        var belongs = new java.util.HashMap<String, Boolean>();
        as(PSA, "GET", "/projects/" + theirs + "/members", null).json().get("content").forEach(m -> belongs.put(m.get("empId").asString(), m.get("inProjectDepartment").asBoolean()));
        assertEquals(java.util.Map.of(emp(PSA), false, emp(STAFF_D1), true), belongs);
        Reply refused = as(PSA, "POST", "/projects/" + theirs + "/work-items", "{\"title\":\"x\",\"type\":\"WORK_ITEM\",\"assigneeEmpId\":\"%s\"}".formatted(emp(PSA)));
        assertEquals(400, refused.status());
        assertTrue(refused.json().get("message").asString().contains("does not belong to Dev, W1"), refused.toString());
    }

    @Test
    void whoeverManagesMembersFindsColleaguesToAdd() {
        assertEquals(201, add(ADMIN_D1, OTHER, "MANAGER").status());
        assertEquals(201, add(ADMIN_D1, THIRD, "CONTRIBUTOR").status());
        jdbc.update("update employee set employee_status = 'Suspended' where employee_id = ?", STAFF2_D1);
        var found = new java.util.ArrayList<String>();
        as(OTHER, "GET", "/projects/" + p + "/members/candidates", null).json().get("content").forEach(c -> found.add(c.get("empId").asString()));
        assertEquals(java.util.List.of(emp(STAFF_D1)), found, "active, in the department and not a member");
        assertEquals(0, as(OTHER, "GET", "/projects/" + p + "/members/candidates?q=nobody", null).json().get("totalElements").asInt());
        assertEquals(403, as(THIRD, "GET", "/projects/" + p + "/members/candidates", null).status(), "a CONTRIBUTOR adds nobody");
        assertEquals(403, as(STAFF_D2, "GET", "/projects/" + p + "/members/candidates", null).status());
    }

    @Test
    void everyMembershipChangeIsInTheHistory() {
        add(ADMIN_D1, STAFF_D1, "VIEWER");
        role(ADMIN_D1, STAFF_D1, "VIEWER");
        role(ADMIN_D1, STAFF_D1, "MANAGER");
        transfer(ADMIN_D1, "{\"newOwnerEmpId\":\"%s\"}".formatted(emp(STAFF_D1)));
        remove(ADMIN_D1, ADMIN_D1);
        remove(ADMIN_D1, ADMIN_D1);
        assertEquals(List.of("MEMBER_ADDED:null>VIEWER", "MEMBER_ROLE_CHANGED:VIEWER>MANAGER", "MEMBER_ROLE_CHANGED:MANAGER>OWNER",
                        "MEMBER_ROLE_CHANGED:OWNER>MANAGER", "MEMBER_REMOVED:MANAGER>null"),
                jdbc.query("select action, old_value, new_value from activity_logs where entity_type = 'PROJECT_MEMBER' order by id",
                        (rs, i) -> rs.getString(1) + ":" + rs.getString(2) + ">" + rs.getString(3)));
    }

    // ── Permission matrix over real requests ──────────────────────────────────

    /** Expected status of each call for each project role. 2xx means allowed. */
    @ParameterizedTest
    @CsvSource({
            "OWNER,       200, 200, 200, 201, 201, 201, 201",
            "MANAGER,     200, 200, 200, 201, 201, 201, 201",
            "CONTRIBUTOR, 200, 200, 403, 403, 201, 403, 201",
            "VIEWER,      200, 200, 403, 403, 403, 403, 201"})
    void permissionMatrix(String role, int view, int metrics, int edit, int addMember, int createItem, int createSprint, int comment) {
        member(ADMIN_D1, p, STAFF_D1, role);
        long existing = item(ADMIN_D1, p, null).json().get("id").asLong();
        String base = "/projects/" + p;
        assertEquals(view, as(STAFF_D1, "GET", base, null).status());
        assertEquals(metrics, as(STAFF_D1, "GET", base + "/metrics", null).status());
        assertEquals(edit, as(STAFF_D1, "PUT", base, "{\"name\":\"n\"}").status());
        assertEquals(addMember, add(STAFF_D1, STAFF2_D1, "VIEWER").status());
        assertEquals(createItem, item(STAFF_D1, p, null).status());
        assertEquals(createSprint, as(STAFF_D1, "POST", base + "/sprints", "{\"name\":\"s\",\"startDate\":\"2027-01-01\",\"endDate\":\"2027-01-14\"}").status());
        assertEquals(comment, as(STAFF_D1, "POST", base + "/work-items/" + existing + "/comments", "{\"content\":\"c\"}").status());
    }

    @Test
    void removedMembersAndOutsidersLoseEverything() {
        member(ADMIN_D1, p, STAFF_D1, "OWNER");
        remove(ADMIN_D1, STAFF_D1);
        for (long actor : List.of(STAFF_D1, STAFF2_D1, STAFF_D2, ADMIN_D2, ADMIN_W2)) {
            for (String path : List.of("", "/members", "/members/people", "/work-items", "/backlog", "/sprints", "/activity", "/metrics", "/members/me/permissions")) {
                assertEquals(403, as(actor, "GET", "/projects/" + p + path, null).status(), actor + path);
            }
            assertEquals(403, add(actor, OTHER, "VIEWER").status());
        }
    }

    @Test
    void myPermissionsMatchWhatTheServerAllows() {
        member(ADMIN_D1, p, STAFF_D1, "VIEWER");
        JsonNode viewer = as(STAFF_D1, "GET", "/projects/" + p + "/members/me/permissions", null).json();
        assertEquals("VIEWER", viewer.get("role").asString());
        assertEquals(List.of("VIEW_PROJECT", "VIEW_REPORTS", "COMMENT"), names(viewer.get("permissions")));
        assertFalse(viewer.get("canManageOwners").asBoolean());
        assertFalse(viewer.get("readOnly").asBoolean());

        as(ADMIN_D1, "PATCH", "/projects/" + p + "/status", "{\"newStatus\":\"CANCELLED\"}");
        JsonNode superAdmin = as(TEMP_SA, "GET", "/projects/" + p + "/members/me/permissions", null).json();
        assertTrue(superAdmin.get("role").isNull());
        assertEquals(14, superAdmin.get("permissions").size());
        assertTrue(superAdmin.get("canManageOwners").asBoolean());
        assertTrue(superAdmin.get("canChangeProjectStatus").asBoolean());
        assertTrue(superAdmin.get("readOnly").asBoolean());
    }

    private static List<String> names(JsonNode array) {
        return StreamSupport.stream(array.spliterator(), false).map(JsonNode::asString).toList();
    }
}
