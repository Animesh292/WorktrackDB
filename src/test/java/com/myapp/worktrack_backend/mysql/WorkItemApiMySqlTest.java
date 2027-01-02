package com.myapp.worktrack_backend.mysql;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import tools.jackson.databind.JsonNode;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.stream.IntStream;
import java.util.stream.StreamSupport;

import static org.junit.jupiter.api.Assertions.*;

/** Phase 4: numbering, CONTRIBUTOR limits, review, assignment, search and read-only projects. */
@EnabledIfEnvironmentVariable(named = ScratchMySqlDatabase.ENV_URL, matches = ".+")
class WorkItemApiMySqlTest extends MySqlApiTestBase {

    private static final long MANAGER = 11, VIEWER = 12, OUTSIDER = 13;
    private long p;

    /** STAFF_D1 and STAFF2_D1 are contributors. */
    @BeforeEach
    void projectWithMembers() {
        employee(MANAGER, "Staff", 1, "D1");
        employee(VIEWER, "Staff", 1, "D1");
        employee(OUTSIDER, "Staff", 1, "D1");
        p = project(ADMIN_D1, "A", "D1");
        member(ADMIN_D1, p, MANAGER, "MANAGER");
        member(ADMIN_D1, p, STAFF_D1, "CONTRIBUTOR");
        member(ADMIN_D1, p, STAFF2_D1, "CONTRIBUTOR");
        member(ADMIN_D1, p, VIEWER, "VIEWER");
    }

    private String items() {
        return "/projects/" + p + "/work-items";
    }

    private Reply create(long actor, String fields) {
        return as(actor, "POST", items(), "{\"title\":\"t\",\"type\":\"WORK_ITEM\"" + (fields.isEmpty() ? "" : "," + fields) + "}");
    }

    private long created(long actor, String fields) {
        Reply r = create(actor, fields);
        assertEquals(201, r.status(), r.toString());
        return r.json().get("id").asLong();
    }

    private long assignedTo(long employee) {
        return created(MANAGER, "\"assigneeEmpId\":\"" + emp(employee) + "\"");
    }

    private Reply edit(long actor, long item, String body) {
        return as(actor, "PUT", items() + "/" + item, body);
    }

    private Reply status(long actor, long item, String status) {
        return as(actor, "PATCH", items() + "/" + item + "/status", "{\"newStatus\":\"" + status + "\"}");
    }

    private Reply assign(long actor, long item, Long employee) {
        return as(actor, "PATCH", items() + "/" + item + "/assignee", "{\"assigneeEmpId\":" + (employee == null ? "null" : "\"" + emp(employee) + "\"") + "}");
    }

    private void force(long item, String status) {
        jdbc.update("update work_items set status = ? where id = ?", status, item);
    }

    private List<String> titles(long actor, String query) {
        Reply r = as(actor, "GET", items() + query, null);
        assertEquals(200, r.status(), r.toString());
        return StreamSupport.stream(r.json().get("content").spliterator(), false).map(n -> n.get("title").asString()).sorted().toList();
    }

    @Test
    void parallelCreationGivesEveryItemItsOwnNumber() throws Exception {
        List<Callable<Reply>> calls = new ArrayList<>();
        for (int i = 0; i < 16; i++) {
            long actor = i % 2 == 0 ? STAFF_D1 : MANAGER;
            calls.add(() -> create(actor, ""));
        }
        List<Reply> replies = together(calls);
        assertEquals(16, having(replies, 201), replies.toString());
        assertEquals(IntStream.rangeClosed(1, 16).boxed().toList(),
                replies.stream().map(r -> r.json().get("itemNumber").asInt()).sorted().toList());
        long other = project(ADMIN_D1, "B", "D1");
        assertEquals("B-1", item(ADMIN_D1, other, null).json().get("itemKey").asString());
    }

    @Test
    void contributorChangesOnlyItemsAssignedToThem() {
        long own = assignedTo(STAFF_D1);
        long foreign = assignedTo(STAFF2_D1);
        long reported = created(STAFF_D1, "");
        for (long denied : List.of(foreign, reported)) {
            assertEquals(403, edit(STAFF_D1, denied, "{\"title\":\"x\"}").status());
            assertEquals(403, status(STAFF_D1, denied, "READY").status());
        }
        assertEquals(200, edit(STAFF_D1, own, "{\"title\":\"x\"}").status());
        assertEquals(200, status(STAFF_D1, own, "READY").status());
        assertEquals(403, assign(STAFF_D1, reported, STAFF_D1).status(), "no self-assignment");
        assertEquals(403, create(STAFF_D1, "\"assigneeEmpId\":\"" + emp(STAFF_D1) + "\"").status());
        assertEquals(200, edit(MANAGER, foreign, "{\"title\":\"x\"}").status());
    }

    @Test
    void contributorSubmitsForReviewAndOnlyAReviewerCompletes() {
        long id = assignedTo(STAFF_D1);
        assertEquals(200, status(STAFF_D1, id, "IN_PROGRESS").status());
        assertEquals(403, status(STAFF_D1, id, "COMPLETED").status(), "not around the review");
        assertEquals(403, status(STAFF_D1, id, "CANCELLED").status());
        assertEquals(200, status(STAFF_D1, id, "IN_REVIEW").status());
        assertEquals(403, status(STAFF_D1, id, "COMPLETED").status());
        assertEquals(403, status(STAFF2_D1, id, "COMPLETED").status());
        assertEquals(200, status(MANAGER, id, "IN_PROGRESS").status(), "sent back");
        assertEquals(200, status(STAFF_D1, id, "IN_REVIEW").status());
        assertEquals(200, status(MANAGER, id, "COMPLETED").status());
        assertEquals(403, status(STAFF_D1, id, "IN_PROGRESS").status(), "reopening needs a reviewer");
        assertEquals(200, status(MANAGER, id, "IN_PROGRESS").status());
    }

    /** Actors: 3 Admin in scope, 11 MANAGER, 4 assigned CONTRIBUTOR, 12 VIEWER, 13 no member, 7 other department, 2 Super-Admin. */
    @ParameterizedTest
    @CsvSource({"3,200", "2,200", "11,200", "4,403", "12,403", "13,403", "7,403", "9,403"})
    void whoMayComplete(long actor, int expected) {
        long id = assignedTo(STAFF_D1);
        force(id, "IN_REVIEW");
        assertEquals(expected, status(actor, id, "COMPLETED").status());
    }

    @ParameterizedTest
    @CsvSource({"BACKLOG,COMPLETED", "BACKLOG,IN_REVIEW", "BACKLOG,BLOCKED", "READY,COMPLETED", "BLOCKED,COMPLETED", "COMPLETED,BACKLOG", "CANCELLED,IN_PROGRESS", "CANCELLED,COMPLETED"})
    void invalidTransitionsAreRejectedEvenForManagers(String from, String to) {
        long id = created(MANAGER, "");
        force(id, from);
        Reply r = status(MANAGER, id, to);
        assertEquals(422, r.status(), r.toString());
        assertEquals("INVALID_WORK_ITEM_STATUS_TRANSITION", r.code());
    }

    @Test
    void parallelDecisionsOnOneReviewApplyOnce() throws Exception {
        long id = assignedTo(STAFF_D1);
        for (int round = 0; round < 5; round++) {
            force(id, "IN_REVIEW");
            jdbc.update("delete from activity_logs");
            List<Reply> replies = together(List.of(() -> status(MANAGER, id, "COMPLETED"), () -> status(ADMIN_D1, id, "BLOCKED"), () -> status(PSA, id, "BLOCKED")));
            String now = jdbc.queryForObject("select status from work_items where id = ?", String.class, id);
            List<String> steps = jdbc.queryForList("select concat(old_value, '>', new_value) from activity_logs order by id", String.class);
            assertEquals(1, steps.size(), steps + " " + replies);
            assertEquals("IN_REVIEW>" + now, steps.get(0));
        }
    }

    @Test
    void assigneesMustBeAbleToWorkInTheProject() {
        long id = created(MANAGER, "");
        assertEquals(400, assign(MANAGER, id, OUTSIDER).status(), "same department but not a member");
        assertEquals(400, assign(MANAGER, id, VIEWER).status());
        assertEquals(400, assign(MANAGER, id, STAFF_D2).status());
        assertEquals(400, create(MANAGER, "\"assigneeEmpId\":\"" + emp(OUTSIDER) + "\"").status());
        assertEquals(200, assign(MANAGER, id, STAFF_D1).status());
        assertEquals(200, assign(MANAGER, id, ADMIN_D1).status());
        assertEquals(200, assign(MANAGER, id, null).status());
        jdbc.update("update employee set employee_status = 'Suspended' where employee_id = ?", STAFF_D1);
        assertEquals(400, assign(MANAGER, id, STAFF_D1).status());
    }

    @Test
    void leavingTheProjectOrBecomingViewerReleasesOpenItemsOnly() {
        long open1 = assignedTo(STAFF_D1), done1 = assignedTo(STAFF_D1), open2 = assignedTo(STAFF2_D1);
        force(done1, "COMPLETED");
        String members = "/projects/" + p + "/members/";
        String id = "select id from project_members where project_id = ? and employee_id = ?";
        assertEquals(200, as(MANAGER, "DELETE", members + jdbc.queryForObject(id, Long.class, p, STAFF_D1), null).status());
        assertEquals(200, as(MANAGER, "PUT", members + jdbc.queryForObject(id, Long.class, p, STAFF2_D1) + "/role", "{\"role\":\"VIEWER\"}").status());
        for (long released : List.of(open1, open2)) {
            assertEquals(1, count("select count(*) from work_items where id = ? and assignee_id is null", released));
            assertEquals(1, count("select count(*) from activity_logs where entity_type = 'WORK_ITEM' and entity_id = ? and action = 'ITEM_ASSIGNED' and new_value is null", released));
        }
        assertEquals(1, count("select count(*) from work_items where id = ? and assignee_id = ?", done1, STAFF_D1));
    }

    @Test
    void datesParentAndClearing() {
        assertEquals(400, create(MANAGER, "\"startDate\":\"2027-02-02\",\"dueDate\":\"2027-02-01\"").status());
        long id = created(MANAGER, "\"startDate\":\"2027-02-02\",\"dueDate\":\"2027-02-03\",\"estimationPoints\":3,\"description\":\"d\"");
        assertEquals(400, edit(MANAGER, id, "{\"dueDate\":\"2027-02-01\"}").status());
        long outcome = as(MANAGER, "POST", items(), "{\"title\":\"o\",\"type\":\"USER_OUTCOME\"}").json().get("id").asLong();
        assertEquals(outcome, edit(MANAGER, id, "{\"parentId\":" + outcome + "}").json().get("parentId").asLong());
        assertEquals(1, as(VIEWER, "GET", items() + "/" + outcome + "/children", null).json().size());

        long foreign = item(ADMIN_D2, project(ADMIN_D2, "B", "D2"), null).json().get("id").asLong();
        assertEquals(404, edit(MANAGER, id, "{\"parentId\":" + foreign + "}").status(), "parent from another project");
        assertEquals(422, edit(MANAGER, outcome, "{\"parentId\":" + id + "}").status(), "no cycles");
        assertEquals(404, as(MANAGER, "GET", items() + "/" + foreign, null).status());

        JsonNode cleared = edit(MANAGER, id, "{\"clear\":[\"parentId\",\"dueDate\",\"estimationPoints\",\"description\"]}").json();
        for (String field : List.of("parentId", "dueDate", "estimationPoints", "description")) {
            assertTrue(cleared.get(field).isNull(), field);
        }
        assertEquals("2027-02-02", cleared.get("startDate").asString());
        assertEquals(400, edit(MANAGER, id, "{\"clear\":[\"title\"]}").status());
        assertEquals(400, create(MANAGER, "\"priority\":\"NOPE\"").status());
    }

    @Test
    void searchAndFilters() {
        as(MANAGER, "POST", items(), "{\"title\":\"Fix Login page\",\"type\":\"DEFECT\",\"priority\":\"HIGH\",\"dueDate\":\"2020-01-01\"}");
        as(MANAGER, "POST", items(), "{\"title\":\"100% coverage\",\"type\":\"WORK_ITEM\",\"assigneeEmpId\":\"%s\"}".replace("%s", emp(STAFF_D1)));
        as(STAFF_D1, "POST", items(), "{\"title\":\"Docs\",\"type\":\"WORK_ITEM\",\"description\":\"explain the LOGIN\"}");

        assertEquals(List.of("Docs", "Fix Login page"), titles(VIEWER, "?q=login"));
        assertEquals(List.of("100% coverage"), titles(VIEWER, "?q=100%25"));
        assertEquals(List.of(), titles(VIEWER, "?q=100_"), "wildcards are ordinary characters");
        assertEquals(List.of("Fix Login page"), titles(VIEWER, "?q=a-1"), "by key");
        assertEquals(List.of(), titles(VIEWER, "?q=x%27%20or%201%3D1"));
        assertEquals(List.of("Fix Login page"), titles(VIEWER, "?q=login&type=DEFECT&priority=HIGH"));
        assertEquals(List.of("Fix Login page"), titles(VIEWER, "?overdue=true"));
        assertEquals(List.of("Docs", "Fix Login page"), titles(VIEWER, "?unassigned=true"));
        assertEquals(List.of("100% coverage"), titles(VIEWER, "?assigneeEmpId=" + emp(STAFF_D1)));
        assertEquals(List.of("Docs"), titles(VIEWER, "?reporterEmpId=" + emp(STAFF_D1)));
        assertEquals(1, as(VIEWER, "GET", items() + "?size=1&page=1&sort=title", null).json().get("content").size());
        jdbc.update("update work_items set status = 'COMPLETED' where title = 'Fix Login page'");
        assertEquals(List.of(), titles(VIEWER, "?overdue=true"), "finished work is not overdue");
    }

    @Test
    void closedProjectsAcceptNoWorkItemChanges() {
        long id = assignedTo(STAFF_D1);
        assertEquals(200, as(ADMIN_D1, "PATCH", "/projects/" + p + "/status", "{\"newStatus\":\"CANCELLED\"}").status());
        for (Reply r : List.of(create(ADMIN_D1, ""), edit(STAFF_D1, id, "{\"title\":\"x\"}"), status(STAFF_D1, id, "READY"), assign(PSA, id, null))) {
            assertEquals(409, r.status(), r.toString());
            assertEquals("PROJECT_CLOSED", r.code());
        }
        assertEquals(403, edit(OUTSIDER, id, "{\"title\":\"x\"}").status());
        assertEquals(200, as(VIEWER, "GET", items() + "/" + id, null).status());
    }

    @Test
    void historyOfAnItem() {
        long id = created(MANAGER, "\"priority\":\"LOW\"");
        edit(MANAGER, id, "{\"priority\":\"HIGH\",\"title\":\"t\"}");
        assign(MANAGER, id, STAFF_D1);
        assign(MANAGER, id, STAFF_D1);
        status(STAFF_D1, id, "READY");
        status(STAFF_D1, id, "READY");
        JsonNode log = as(VIEWER, "GET", "/projects/" + p + "/activity/WORK_ITEM/" + id, null).json().get("content");
        assertEquals(List.of("ITEM_STATUS_CHANGED", "ITEM_ASSIGNED", "ITEM_UPDATED", "ITEM_CREATED"),
                StreamSupport.stream(log.spliterator(), false).map(n -> n.get("action").asString()).toList());
        assertEquals("{\"priority\":\"LOW\"}", log.get(2).get("oldValue").asString(), "only what changed");
        assertEquals("{\"priority\":\"HIGH\"}", log.get(2).get("newValue").asString());
        assertEquals(emp(STAFF_D1), log.get(0).get("actorEmpId").asString());
    }

    // ── The order of the cards ────────────────────────────────────────────────

    private List<Long> order() {
        Reply r = as(VIEWER, "GET", items() + "?sort=boardPosition,itemNumber,asc&size=100", null);
        assertEquals(200, r.status(), r.toString());
        return StreamSupport.stream(r.json().get("content").spliterator(), false).map(n -> n.get("id").asLong()).toList();
    }

    private Reply place(long actor, long item, String where, Long neighbour) {
        return as(actor, "PUT", items() + "/" + item + "/place", "{\"" + where + "\":" + neighbour + "}");
    }

    @Test
    void cardsKeepTheOrderPeopleGaveThem() {
        long a = created(MANAGER, ""), b = created(MANAGER, ""), c = created(MANAGER, ""), d = created(MANAGER, "");
        jdbc.update("update work_items set board_position = 0, updated_at = '2026-01-01 00:00:00'"); // as after V11
        assertEquals(List.of(a, b, c, d), order());
        assertEquals(204, place(MANAGER, d, "beforeItemId", a).status());
        assertEquals(List.of(d, a, b, c), order());
        assertEquals(204, place(ADMIN_D1, d, "afterItemId", b).status());
        assertEquals(List.of(a, b, d, c), order());
        assertEquals(204, place(MANAGER, a, "afterItemId", c).status());
        assertEquals(List.of(b, d, c, a), order());
        long e = created(STAFF_D1, "");
        assertEquals(List.of(b, d, c, a, e), order(), "a new item comes last");
        for (int i = 0; i < 40; i++) { // more often than the room between two neighbours can be halved
            assertEquals(204, place(MANAGER, i % 2 == 0 ? c : d, "afterItemId", b).status());
        }
        assertEquals(List.of(b, d, c, a, e), order());
        assertEquals(4, count("select count(*) from work_items where updated_at = '2026-01-01 00:00:00'"), "arranging is not a change of the item");
        assertEquals(0, count("select count(*) from activity_logs where action = 'ITEM_UPDATED'"));
    }

    @Test
    void onlyWhoManagesTheBacklogArrangesCardsAndOnlyWithinTheProject() {
        long own = assignedTo(STAFF_D1), other = created(MANAGER, "");
        long foreign = item(ADMIN_D1, project(ADMIN_D1, "B", "D1"), null).json().get("id").asLong();
        for (long denied : List.of(STAFF_D1, VIEWER, OUTSIDER)) {
            assertEquals(403, place(denied, own, "afterItemId", other).status());
        }
        assertEquals(404, place(MANAGER, own, "afterItemId", foreign).status());
        assertEquals(404, place(MANAGER, foreign, "afterItemId", own).status());
        assertEquals(400, place(MANAGER, own, "afterItemId", own).status());
        assertEquals(400, place(MANAGER, own, "afterItemId", null).status());
        assertEquals(400, as(MANAGER, "PUT", items() + "/" + own + "/place", "{\"afterItemId\":%d,\"beforeItemId\":%d}".formatted(other, other)).status());
        assertEquals(List.of(own, other), order());
        as(ADMIN_D1, "PATCH", "/projects/" + p + "/status", "{\"newStatus\":\"CANCELLED\"}");
        assertEquals("PROJECT_CLOSED", place(MANAGER, own, "afterItemId", other).code());
    }

    @Test
    void cardsMovedAtTheSameMomentAllKeepAPlace() throws Exception {
        List<Long> ids = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            ids.add(created(MANAGER, ""));
        }
        jdbc.update("update work_items set board_position = 0");
        List<Callable<Reply>> calls = new ArrayList<>();
        for (long id : ids.subList(1, 8)) {
            calls.add(() -> place(MANAGER, id, "beforeItemId", ids.get(0)));
        }
        assertEquals(7, having(together(calls), 204));
        assertEquals(ids.get(0), order().get(7));
        assertEquals(8, count("select count(distinct board_position) from work_items where project_id = ?", p));
    }

    @Test
    void theListCountsPartsAndFindsOpenAndUnplannedItems() {
        long parent = as(MANAGER, "POST", items(), "{\"title\":\"parent\",\"type\":\"MISSION\"}").json().get("id").asLong();
        long done = created(MANAGER, "\"parentId\":" + parent), dropped = created(MANAGER, "\"parentId\":" + parent);
        created(MANAGER, "\"parentId\":" + parent + ",\"sprintId\":" + sprint(MANAGER, p));
        force(done, "COMPLETED");
        force(dropped, "CANCELLED");
        JsonNode row = as(VIEWER, "GET", items() + "?q=parent", null).json().get("content").get(0);
        assertEquals(2, row.get("partsTotal").asInt(), "a cancelled part does not count");
        assertEquals(1, row.get("partsDone").asInt());
        assertEquals(List.of("parent", "t"), titles(VIEWER, "?open=true"));
        assertEquals(List.of("parent"), titles(VIEWER, "?open=true&unplanned=true"));
        assertEquals(List.of("parent", "t", "t"), titles(VIEWER, "?unplanned=true"));
    }
}
