package com.myapp.worktrack_backend.mysql;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import tools.jackson.databind.JsonNode;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** Setting up departments, and the audit entries about departments and people. */
@EnabledIfEnvironmentVariable(named = ScratchMySqlDatabase.ENV_URL, matches = ".+")
class DepartmentApiMySqlTest extends MySqlApiTestBase {
    private static final String DEPARTMENTS = "/admin/workspaces/1/departments";

    private Reply create(long actor, String id, String settings) {
        return as(actor, "POST", DEPARTMENTS, "{\"deptId\":\"" + id + "\",\"settings\":" + settings + "}");
    }

    private JsonNode overview(String id) {
        return as(PSA, "GET", "/dashboards/super-admin/departments?size=50", null).json().get("content").valueStream()
                .filter(d -> d.get("workspaceId").asInt() == 1 && d.get("deptId").asString().equals(id)).findFirst().orElseThrow();
    }

    @Test
    void aSuperAdminSetsUpADepartmentThatPeopleCanWorkIn() {
        assertEquals(201, create(PSA, "QA", "{\"deptName\":\" Quality \",\"capacity\":2,\"budget\":5000}").status());
        JsonNode d = overview("QA");
        assertEquals("Quality Active 2", d.get("deptName").asString() + " " + d.get("status").asString() + " " + d.get("capacity").asInt());
        assertEquals(5000, d.get("budget").asInt());
        assertTrue(send("GET", "/workspace/1/departments", null, null).json().toString().contains("Quality"));

        assertEquals("DUPLICATE_DEPARTMENT", create(PSA, "QA", "{\"deptName\":\"Again\",\"capacity\":2}").code());
        for (String bad : List.of("{\"deptName\":\" \",\"capacity\":2}", "{\"deptName\":\"X\",\"capacity\":0}", "{\"deptName\":\"X\"}", "{\"deptName\":\"X\",\"capacity\":1,\"budget\":-1}")) {
            assertEquals(400, create(PSA, "X", bad).status(), bad);
        }
        assertEquals(400, create(PSA, "toolong", "{\"deptName\":\"X\",\"capacity\":1}").status());
        assertEquals(404, as(PSA, "POST", "/admin/workspaces/99/departments", "{\"deptId\":\"X\",\"settings\":{\"deptName\":\"X\",\"capacity\":1}}").status());
        assertEquals(404, as(PSA, "PATCH", DEPARTMENTS + "/NONE/status", "{\"newStatus\":\"Active\"}").status());
    }

    @Test
    void onlyASuperAdminManagesDepartments() {
        for (long actor : List.of(ADMIN_D1, STAFF_D1)) {
            assertEquals(403, create(actor, "X", "{\"deptName\":\"X\",\"capacity\":1}").status());
            assertEquals(403, as(actor, "PUT", DEPARTMENTS + "/D1", "{\"deptName\":\"X\",\"capacity\":100}").status());
            assertEquals(403, as(actor, "PATCH", DEPARTMENTS + "/D1/status", "{\"newStatus\":\"Inactive\"}").status());
        }
        assertEquals("Dev", overview("D1").get("deptName").asString());
    }

    @Test
    void capacityCoversThePeopleWhoAreThere() {
        assertEquals(400, as(PSA, "PUT", DEPARTMENTS + "/D1", "{\"deptName\":\"Dev\",\"capacity\":2}").status(), "three people work there");
        assertEquals(200, as(PSA, "PUT", DEPARTMENTS + "/D1", "{\"deptName\":\"Dev\",\"capacity\":3}").status());
    }

    @Test
    void theProjectsOfAnInactiveDepartmentRestAndContinue() {
        long project = project(ADMIN_D1, "APP", "D1");
        assertEquals(1, overview("D1").get("openProjects").asInt());
        assertEquals(200, as(PSA, "PATCH", DEPARTMENTS + "/D1/status", "{\"newStatus\":\"Inactive\"}").status());
        assertEquals("0 1", overview("D1").get("openProjects").asInt() + " " + overview("D1").get("restingProjects").asInt());
        assertEquals(409, as(ADMIN_D1, "PUT", "/projects/" + project, "{\"name\":\"New\"}").status());
        assertTrue(register("new@example.com").status() >= 400, "nobody can apply");
        assertEquals(200, as(PSA, "PATCH", DEPARTMENTS + "/D1/status", "{\"newStatus\":\"Inactive\"}").status(), "again changes nothing");
        assertEquals(1, count("select count(*) from activity_logs where entity_type = 'DEPARTMENT'"));
        assertEquals(200, as(PSA, "PATCH", DEPARTMENTS + "/D1/status", "{\"newStatus\":\"Active\"}").status());
        assertEquals(200, as(ADMIN_D1, "PUT", "/projects/" + project, "{\"name\":\"New\"}").status());
    }

    @Test
    void actionsOnPeopleAreRecordedWithWhoAndWhere() {
        named(ADMIN_D1, "Asha", "Rao");
        String uuid = registered("a@example.com");
        String other = registered("b@example.com");
        assertEquals(202, approve(ADMIN_D1, uuid, "Staff", "D1").status());
        assertEquals(202, as(ADMIN_D1, "POST", "/admin/reject/" + other, null).status());
        JsonNode log = as(ADMIN_D1, "GET", "/audit-log", null).json().get("content");
        assertEquals("REGISTRATION_REJECTED EMPLOYEE_APPROVED", log.at("/0/entry/action").asString() + " " + log.at("/1/entry/action").asString());
        for (JsonNode e : log) {
            assertEquals("Dev", e.get("deptName").asString());
            assertEquals(emp(ADMIN_D1), e.at("/entry/actorEmpId").asString());
            assertEquals("127.0.0.1", e.get("ipAddress").asString());
            assertTrue(e.get("people").toString().contains("Asha"));
        }
        assertEquals(0, as(STAFF_D1, "GET", "/audit-log", null).json().get("totalElements").asInt());
        assertEquals(0, as(ADMIN_D2, "GET", "/audit-log", null).json().get("totalElements").asInt());
        assertEquals(2, as(PSA, "GET", "/audit-log", null).json().get("totalElements").asInt());
    }
}
