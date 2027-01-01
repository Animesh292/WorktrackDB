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

import static org.junit.jupiter.api.Assertions.*;

/** Phase 5: closing sprints, planning items, reports, history, permissions and simultaneous changes. */
@EnabledIfEnvironmentVariable(named = ScratchMySqlDatabase.ENV_URL, matches = ".+")
class SprintApiMySqlTest extends MySqlApiTestBase {

    private static final long MANAGER = 11, VIEWER = 12, OUTSIDER = 13;
    private long p, s;

    @BeforeEach
    void projectWithSprint() {
        employee(MANAGER, "Staff", 1, "D1");
        employee(VIEWER, "Staff", 1, "D1");
        employee(OUTSIDER, "Staff", 1, "D1");
        p = project(ADMIN_D1, "A", "D1");
        member(ADMIN_D1, p, MANAGER, "MANAGER");
        member(ADMIN_D1, p, STAFF_D1, "CONTRIBUTOR");
        member(ADMIN_D1, p, VIEWER, "VIEWER");
        s = sprint(MANAGER, p);
    }

    private String sprints() {
        return "/projects/" + p + "/sprints";
    }

    private Reply act(long sprint, String action) {
        return act(sprint, action, null);
    }

    private Reply act(long sprint, String action, String body) {
        return as(MANAGER, "POST", sprints() + "/" + sprint + "/" + action, body);
    }

    private long itemIn(Long sprint, String status, int points) {
        Reply r = item(MANAGER, p, sprint);
        assertEquals(201, r.status(), r.toString());
        long id = r.json().get("id").asLong();
        jdbc.update("update work_items set status = ?, estimation_points = ? where id = ?", status, points, id);
        return id;
    }

    private Long sprintOf(long item) {
        return jdbc.queryForObject("select sprint_id from work_items where id = ?", Long.class, item);
    }

    private Reply add(long sprint, String ids) {
        return act(sprint, "work-items", "{\"workItemIds\":[" + ids + "]}");
    }

    private JsonNode report(long sprint) {
        Reply r = as(MANAGER, "GET", sprints() + "/" + sprint + "/report", null);
        assertEquals(200, r.status(), r.toString());
        return r.json();
    }

    private static void assertFigures(JsonNode report, boolean isFinal, int total, int completed, int cancelled, int unfinished, int points, int completedPoints) {
        assertEquals(isFinal, report.get("finalFigures").asBoolean(), report.toString());
        JsonNode f = report.get("figures");
        assertEquals(List.of(total, completed, cancelled, unfinished, points, completedPoints, points - completedPoints),
                List.of(f.get("totalItems").asInt(), f.get("completedItems").asInt(), f.get("cancelledItems").asInt(), f.get("unfinishedItems").asInt(),
                        f.get("totalPoints").asInt(), f.get("completedPoints").asInt(), f.get("unfinishedPoints").asInt()), report.toString());
    }

    @Test
    void completedSprintKeepsItsFiguresForever() {
        long done = itemIn(s, "COMPLETED", 5);
        long dropped = itemIn(s, "CANCELLED", 2);
        long open = itemIn(s, "IN_REVIEW", 3);
        long next = sprint(MANAGER, p);
        assertEquals(200, act(s, "start").status());
        assertFigures(report(s), false, 3, 1, 1, 1, 8, 5);

        assertEquals(200, act(s, "complete", "{\"targetSprintId\":" + next + "}").status());
        assertEquals(List.of(s, s, next), List.of(sprintOf(done), sprintOf(dropped), sprintOf(open)));
        assertFigures(report(s), true, 3, 1, 1, 1, 8, 5);
        assertEquals(next, report(s).get("figures").get("unfinishedMovedToSprintId").asLong());
        assertFigures(report(next), false, 1, 0, 0, 1, 3, 0);

        assertEquals(200, as(MANAGER, "PATCH", "/projects/" + p + "/work-items/" + done + "/status", "{\"newStatus\":\"IN_PROGRESS\"}").status());
        assertNull(sprintOf(done), "reopened work goes to the backlog");
        assertFigures(report(s), true, 3, 1, 1, 1, 8, 5);
    }

    @Test
    void cancellingReturnsOnlyUnfinishedItemsToTheBacklog() {
        long done = itemIn(s, "COMPLETED", 5);
        long open = itemIn(s, "READY", 3);
        assertEquals(200, act(s, "cancel").status());
        assertEquals(s, sprintOf(done));
        assertNull(sprintOf(open));
        assertFigures(report(s), true, 2, 1, 0, 1, 8, 5);
        for (String action : List.of("cancel", "start", "complete")) {
            assertEquals(422, act(s, action).status(), action);
        }
        assertEquals(1, count("select count(*) from activity_logs where action = 'SPRINT_CANCELLED'"));
    }

    @Test
    void closedSprintsAndFinishedItemsCannotBePlanned() {
        long done = itemIn(null, "COMPLETED", 1);
        long open = itemIn(null, "READY", 1);
        assertEquals(400, add(s, open + "," + done).status());
        assertNull(sprintOf(open), "nothing is added when one item is refused");
        assertEquals(200, add(s, open + "," + open).status());
        assertEquals(1, count("select count(*) from activity_logs where action = 'ITEM_SPRINT_CHANGED'"));

        long finished = itemIn(s, "COMPLETED", 1);
        assertEquals(200, act(s, "start").status());
        assertEquals(200, act(s, "complete").status());
        assertNull(sprintOf(open));
        assertEquals(400, add(s, "" + open).status());
        assertEquals(400, as(MANAGER, "DELETE", sprints() + "/" + s + "/work-items/" + finished, null).status(), "the history of a closed sprint is fixed");
        assertEquals(400, as(MANAGER, "PUT", sprints() + "/" + s, "{\"name\":\"x\"}").status());
    }

    @Test
    void itemsAndTargetSprintsOfAnotherProjectAreNotFound() {
        long other = project(ADMIN_D1, "B", "D1");
        long foreignSprint = sprint(ADMIN_D1, other);
        long foreignItem = item(ADMIN_D1, other, null).json().get("id").asLong();
        assertEquals(404, add(s, "" + foreignItem).status());
        assertEquals(404, add(foreignSprint, "" + foreignItem).status());
        assertEquals(404, as(MANAGER, "GET", sprints() + "/" + foreignSprint + "/report", null).status());
        assertEquals(200, act(s, "start").status());
        assertEquals(404, act(s, "complete", "{\"targetSprintId\":" + foreignSprint + "}").status());
        assertEquals(400, act(s, "complete", "{\"targetSprintId\":" + s + "}").status());
        assertEquals("ACTIVE", jdbc.queryForObject("select state from sprints where id = ?", String.class, s));
    }

    @Test
    void invalidRequestsAreRefused() {
        assertEquals(400, add(s, "").status());
        assertEquals(400, add(s, "null").status());
        assertEquals(400, as(MANAGER, "PUT", sprints() + "/" + s, "{\"endDate\":\"2026-01-01\"}").status());
        assertEquals(400, as(MANAGER, "GET", sprints() + "?state=NOPE", null).status());
    }

    /** Actors: 3 Admin in scope, 2 Super-Admin, 11 MANAGER, 4 CONTRIBUTOR, 12 VIEWER, 13 no member, 7 other department, 9 other workspace. */
    @ParameterizedTest
    @CsvSource({"3,200,200", "2,200,200", "11,200,200", "4,403,200", "12,403,200", "13,403,403", "7,403,403", "9,403,403"})
    void whoManagesSprintsAndReadsReports(long actor, int manage, int read) {
        long id = itemIn(null, "READY", 1);
        String sprint = sprints() + "/" + s;
        assertEquals(read, as(actor, "GET", sprint + "/report", null).status());
        assertEquals(manage == 200 ? 201 : 403, as(actor, "POST", sprints(), "{\"name\":\"n\",\"startDate\":\"2027-01-01\",\"endDate\":\"2027-01-02\"}").status());
        assertEquals(manage, as(actor, "PUT", sprint, "{\"goal\":\"g\"}").status());
        assertEquals(manage, as(actor, "POST", sprint + "/work-items", "{\"workItemIds\":[" + id + "]}").status());
        assertEquals(manage, as(actor, "DELETE", sprint + "/work-items/" + id, null).status());
        assertEquals(manage, as(actor, "POST", sprint + "/start", null).status());
        if (manage != 200) {
            assertEquals(200, act(s, "start").status());
        }
        assertEquals(manage, as(actor, "POST", sprint + "/complete", null).status());
        if (manage != 200) {
            assertEquals(manage, as(actor, "POST", sprint + "/cancel", null).status());
        }
    }

    @Test
    void closedProjectKeepsItsSprintsReadable() {
        long id = itemIn(s, "READY", 1);
        jdbc.update("update project set status = 'COMPLETED' where project_id = ?", p);
        for (Reply r : List.of(act(s, "start"), act(s, "cancel"), add(s, "" + id),
                as(MANAGER, "PUT", sprints() + "/" + s, "{\"name\":\"x\"}"),
                as(MANAGER, "DELETE", sprints() + "/" + s + "/work-items/" + id, null),
                as(MANAGER, "POST", sprints(), "{\"name\":\"n\",\"startDate\":\"2027-01-01\",\"endDate\":\"2027-01-02\"}"))) {
            assertEquals(409, r.status(), r.toString());
            assertEquals("PROJECT_CLOSED", r.code());
        }
        assertFigures(report(s), false, 1, 0, 0, 1, 1, 0);
    }

    @Test
    void historyNamesEveryStep() {
        long id = itemIn(s, "READY", 1);
        as(MANAGER, "PUT", sprints() + "/" + s, "{\"name\":\"Renamed\"}");
        as(MANAGER, "PUT", sprints() + "/" + s, "{\"name\":\"Renamed\"}"); // nothing changed, no entry
        act(s, "start");
        act(s, "complete");
        assertEquals(List.of("SPRINT_CREATED", "SPRINT_UPDATED", "SPRINT_STARTED", "SPRINT_COMPLETED"),
                jdbc.queryForList("select action from activity_logs where entity_type = 'SPRINT' and entity_id = ? order by id", String.class, s));
        assertEquals(List.of(s + " to null", "null to " + s), jdbc.queryForList(
                "select concat(coalesce(old_value, 'null'), ' to ', coalesce(new_value, 'null')) from activity_logs where action = 'ITEM_SPRINT_CHANGED' and entity_id = ? order by id desc", String.class, id));
        assertEquals(0, count("select count(*) from activity_logs where entity_type = 'SPRINT' and actor_emp_id <> ?", emp(MANAGER)));
    }

    @Test
    void sprintIsClosedOnlyOnce() throws Exception {
        itemIn(s, "READY", 1);
        act(s, "start");
        List<Callable<Reply>> calls = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            String action = i % 2 == 0 ? "complete" : "cancel";
            calls.add(() -> act(s, action));
        }
        List<Reply> replies = together(calls);
        assertEquals(1, having(replies, 200), replies.toString());
        assertEquals(7, having(replies, 422), replies.toString());
        assertEquals(1, count("select count(*) from activity_logs where action in ('SPRINT_COMPLETED', 'SPRINT_CANCELLED')"));
    }

    /** An open item must never be left in a closed sprint. */
    @Test
    void addingItemsWhileTheSprintIsClosedLeavesNoneBehind() throws Exception {
        for (int round = 0; round < 5; round++) {
            long sprint = sprint(MANAGER, p);
            act(sprint, "start");
            List<Callable<Reply>> calls = new ArrayList<>();
            calls.add(() -> act(sprint, "complete"));
            for (int i = 0; i < 6; i++) {
                long id = itemIn(null, "READY", 1);
                calls.add(() -> add(sprint, "" + id));
            }
            calls.add(() -> item(MANAGER, p, sprint));
            List<Reply> replies = together(calls);
            assertEquals(200, replies.get(0).status(), replies.toString());
            assertTrue(replies.stream().allMatch(r -> List.of(200, 201, 400).contains(r.status())), replies.toString());
            assertEquals(0, count("select count(*) from work_items where sprint_id = ?", sprint), "round " + round);
        }
    }
}
