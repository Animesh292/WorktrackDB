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

/** Phase 6: comments, mentions, notifications, history and who may see them. */
@EnabledIfEnvironmentVariable(named = ScratchMySqlDatabase.ENV_URL, matches = ".+")
class CollaborationApiMySqlTest extends MySqlApiTestBase {

    private static final long MANAGER = 11, VIEWER = 12, OUTSIDER = 13;
    private long p, item;

    /** The item is assigned to STAFF_D1. Notifications from the preparation are removed. */
    @BeforeEach
    void projectWithItem() {
        employee(MANAGER, "Staff", 1, "D1");
        employee(VIEWER, "Staff", 1, "D1");
        employee(OUTSIDER, "Staff", 1, "D1");
        p = project(ADMIN_D1, "A", "D1");
        member(ADMIN_D1, p, MANAGER, "MANAGER");
        member(ADMIN_D1, p, STAFF_D1, "CONTRIBUTOR");
        member(ADMIN_D1, p, VIEWER, "VIEWER");
        item = item(MANAGER, p, null).json().get("id").asLong();
        assign(STAFF_D1);
        jdbc.update("delete from in_app_notifications");
    }

    private void assign(Long employee) {
        assertEquals(200, as(MANAGER, "PATCH", path() + "/assignee", "{\"assigneeEmpId\":" + (employee == null ? "null" : "\"" + emp(employee) + "\"") + "}").status());
    }

    private String path() {
        return "/projects/" + p + "/work-items/" + item;
    }

    private Reply comment(long actor, String text) {
        return as(actor, "POST", path() + "/comments", JSON.createObjectNode().put("content", text).toString());
    }

    private Reply edit(long actor, long id, String text) {
        return as(actor, "PUT", path() + "/comments/" + id, JSON.createObjectNode().put("content", text).toString());
    }

    private Reply delete(long actor, long id) {
        return as(actor, "DELETE", path() + "/comments/" + id, null);
    }

    private String people(long actor) {
        Reply r = as(actor, "GET", "/projects/" + p + "/members/people", null);
        assertEquals(200, r.status(), r.toString());
        return StreamSupport.stream(r.json().spliterator(), false)
                .map(n -> n.get("empId").asString() + (n.get("firstName").isNull() ? "" : " " + n.get("firstName").asString() + " " + n.get("lastName").asString()))
                .collect(java.util.stream.Collectors.joining(", "));
    }

    @Test
    void peopleAreThoseWhoseIdsTheProjectShows() {
        named(STAFF_D1, "Ravi", "Kumar");
        named(OUTSIDER, "Not", "Shown");
        String before = emp(ADMIN_D1) + ", " + emp(STAFF_D1) + " Ravi Kumar, " + emp(MANAGER) + ", " + emp(VIEWER);
        assertEquals(before, people(VIEWER));
        assertEquals(before, people(ADMIN_D1));

        // Somebody who only commented, and a member who has left, stay known
        id(comment(TEMP_SA, "hello"));
        jdbc.update("delete from activity_logs");
        jdbc.update("update project_members set status = 'REMOVED' where employee_id = ?", STAFF_D1);
        assertTrue(people(VIEWER).contains(emp(TEMP_SA)));
        assertTrue(people(VIEWER).contains("Ravi Kumar"));
        for (long outside : List.of(OUTSIDER, STAFF_D1, STAFF_D2, ADMIN_D2)) {
            assertEquals(403, as(outside, "GET", "/projects/" + p + "/members/people", null).status());
        }
        assertEquals(404, as(TEMP_SA, "GET", "/projects/999999/members/people", null).status());
    }

    private static long id(Reply r) {
        assertEquals(201, r.status(), r.toString());
        return r.json().get("id").asLong();
    }

    private void status(long actor, String status) {
        Reply r = as(actor, "PATCH", path() + "/status", "{\"newStatus\":\"" + status + "\"}");
        assertEquals(200, r.status(), r.toString());
    }

    private static List<String> values(JsonNode page, String field) {
        return StreamSupport.stream(page.get("content").spliterator(), false).map(n -> n.get(field).asString()).toList();
    }

    /** Titles of someone's notifications, newest first. */
    private List<String> inbox(long employee) {
        return values(as(employee, "GET", "/notifications?size=100", null).json(), "title");
    }

    @Test
    void mentionedPeopleAndTheAssigneeAreToldOnce() {
        String text = "@" + emp(MANAGER) + " @" + emp(STAFF_D1).toLowerCase() + " @" + emp(STAFF_D1) + " @" + emp(VIEWER) + " @" + emp(OUTSIDER)
                + " @" + emp(STAFF_D2) + " @EM999999 mail@" + emp(ADMIN_D2);
        long id = id(comment(MANAGER, text));
        assertEquals(List.of("You were mentioned on A-1"), inbox(STAFF_D1), "one message although assigned and mentioned twice");
        assertEquals(List.of("You were mentioned on A-1"), inbox(VIEWER));
        for (long none : List.of(MANAGER, OUTSIDER, STAFF_D2, ADMIN_D2)) {
            assertEquals(List.of(), inbox(none), "employee " + none);
        }
        assertEquals(200, edit(MANAGER, id, text + " @" + emp(ADMIN_D1)).status());
        assertEquals(1, inbox(VIEWER).size(), "an edit tells only newly mentioned people");
        assertEquals(List.of("You were mentioned on A-1"), inbox(ADMIN_D1));

        id(comment(VIEWER, "plain"));
        assertEquals("New comment on A-1", inbox(STAFF_D1).get(0));
        id(comment(STAFF_D1, "own item"));
        assertEquals(2, inbox(STAFF_D1).size(), "nobody is told about their own comment");
    }

    @Test
    void workChangesReachThePeopleConcerned() {
        status(STAFF_D1, "IN_PROGRESS");
        status(STAFF_D1, "IN_REVIEW");
        assertEquals(List.of("A-1 is waiting for review"), inbox(MANAGER));
        assertEquals(List.of("A-1 is waiting for review"), inbox(ADMIN_D1), "the project owner");
        assertEquals(List.of(), inbox(VIEWER));
        status(MANAGER, "COMPLETED");
        assertEquals(List.of("A-1 is now COMPLETED"), inbox(STAFF_D1));
        status(MANAGER, "IN_PROGRESS");

        assign(MANAGER);
        assertEquals("A-1 is no longer assigned to you", inbox(STAFF_D1).get(0));
        assertEquals(1, inbox(MANAGER).size(), "assigning to oneself is no news");
        assign(STAFF_D1);
        assertEquals("A-1 was assigned to you", inbox(STAFF_D1).get(0));

        long sprint = sprint(MANAGER, p);
        assertEquals(200, as(MANAGER, "POST", "/projects/" + p + "/sprints/" + sprint + "/start", null).status());
        assertEquals(200, as(MANAGER, "POST", "/projects/" + p + "/sprints/" + sprint + "/complete", null).status());
        assertEquals(List.of("Sprint s was completed", "Sprint s was started"), inbox(VIEWER));
        assertEquals(List.of(), inbox(OUTSIDER));
        member(ADMIN_D1, p, OUTSIDER, "VIEWER");
        assertEquals(List.of("You were added to Secret A as VIEWER"), inbox(OUTSIDER));
    }

    @Test
    void suspendedPeopleReceiveNothing() {
        jdbc.update("update employee set employee_status = 'Suspended' where employee_id = ?", VIEWER);
        id(comment(MANAGER, "@" + emp(VIEWER)));
        assertEquals(0, count("select count(*) from in_app_notifications where recipient_id = ?", VIEWER));
    }

    @Test
    void longTextsAreShortenedInsteadOfFailing() {
        jdbc.update("update project set name = ? where project_id = ?", "N".repeat(150), p);
        member(ADMIN_D1, p, OUTSIDER, "VIEWER");
        assertEquals(150, inbox(OUTSIDER).get(0).length());
        assertEquals(201, comment(MANAGER, "x".repeat(5000)).status());
        assertEquals(400, comment(MANAGER, "x".repeat(5001)).status());
        assertEquals(400, comment(MANAGER, "  ").status());
    }

    @Test
    void commentsAreListedInOrderAndDeletedOnesDisappear() {
        List<Long> ids = List.of(id(comment(MANAGER, "1")), id(comment(VIEWER, "2")), id(comment(STAFF_D1, "3")));
        assertEquals(List.of("1", "2", "3"), values(as(VIEWER, "GET", path() + "/comments", null).json(), "content"));
        assertEquals(403, edit(MANAGER, ids.get(1), "x").status(), "not even a MANAGER edits someone else's words");
        assertEquals(403, delete(STAFF_D1, ids.get(1)).status());
        assertEquals(204, delete(MANAGER, ids.get(1)).status());
        assertEquals(204, delete(MANAGER, ids.get(1)).status());
        assertEquals(400, edit(VIEWER, ids.get(1), "x").status());
        assertEquals(List.of("1", "3"), values(as(VIEWER, "GET", path() + "/comments", null).json(), "content"));
        assertEquals(404, delete(MANAGER, 999999).status());
    }

    @Test
    void historyRecordsCommentsWithoutTheirText() {
        long id = id(comment(STAFF_D1, "topsecret"));
        edit(STAFF_D1, id, "topsecret2");
        edit(STAFF_D1, id, "topsecret2");
        delete(MANAGER, id);
        JsonNode history = as(VIEWER, "GET", "/projects/" + p + "/activity/WORK_ITEM/" + item, null).json();
        assertEquals(List.of("COMMENT_DELETED", "COMMENT_EDITED", "COMMENT_ADDED"), values(history, "action").subList(0, 3));
        assertFalse(history.toString().contains("topsecret"));
        assertFalse(as(STAFF_D1, "GET", "/notifications", null).json().toString().contains("topsecret"));
    }

    /** Actors: 3 Admin in scope, 2 Super-Admin, 11, 4 and 12 members, 13 no member, 7 other department, 9 other workspace. */
    @ParameterizedTest
    @CsvSource({"3,true", "2,true", "11,true", "4,true", "12,true", "13,false", "7,false", "9,false"})
    void onlyPeopleWithAccessSeeAndWrite(long actor, boolean allowed) {
        long id = id(comment(MANAGER, "x"));
        int ok = allowed ? 200 : 403;
        assertEquals(ok, as(actor, "GET", path() + "/comments", null).status());
        assertEquals(ok, as(actor, "GET", "/projects/" + p + "/activity", null).status());
        assertEquals(ok, as(actor, "GET", "/projects/" + p + "/activity/WORK_ITEM/" + item, null).status());
        assertEquals(allowed ? 201 : 403, comment(actor, "y").status());
        if (!allowed) {
            assertEquals(403, edit(actor, id, "z").status());
            assertEquals(403, delete(actor, id).status());
        }
    }

    @Test
    void closedProjectIsReadOnlyButReadable() {
        long id = id(comment(VIEWER, "x"));
        jdbc.update("update project set status = 'CANCELLED' where project_id = ?", p);
        for (Reply r : List.of(comment(VIEWER, "y"), edit(VIEWER, id, "y"), delete(VIEWER, id))) {
            assertEquals(409, r.status());
            assertEquals("PROJECT_CLOSED", r.code());
        }
        assertEquals(List.of("x"), values(as(VIEWER, "GET", path() + "/comments", null).json(), "content"));
    }

    @Test
    void everyoneHandlesOnlyTheirOwnNotifications() {
        id(comment(MANAGER, "@" + emp(VIEWER)));
        id(comment(MANAGER, "@" + emp(VIEWER)));
        long id = as(VIEWER, "GET", "/notifications", null).json().get("content").get(0).get("id").asLong();
        assertEquals(404, as(STAFF_D1, "PATCH", "/notifications/" + id + "/read", null).status());
        assertEquals(404, as(VIEWER, "PATCH", "/notifications/999999/read", null).status());
        assertEquals(2, as(VIEWER, "GET", "/notifications/unread-count", null).json().get("unreadCount").asInt());
        assertEquals(200, as(VIEWER, "PATCH", "/notifications/" + id + "/read", null).status());
        assertEquals(1, as(VIEWER, "GET", "/notifications?unreadOnly=true", null).json().get("content").size());
        assertEquals(200, as(VIEWER, "PATCH", "/notifications/read-all", null).status());
        assertEquals(0, as(VIEWER, "GET", "/notifications/unread-count", null).json().get("unreadCount").asInt());
        assertEquals(2, as(STAFF_D1, "GET", "/notifications/unread-count", null).json().get("unreadCount").asInt(), "other people's stay unread");
    }
}
