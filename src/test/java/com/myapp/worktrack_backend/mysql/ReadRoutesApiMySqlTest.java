package com.myapp.worktrack_backend.mysql;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import static org.junit.jupiter.api.Assertions.*;

/** Simple routes that no other test calls successfully. Every answer is also compared with openapi.json. */
@EnabledIfEnvironmentVariable(named = ScratchMySqlDatabase.ENV_URL, matches = ".+")
class ReadRoutesApiMySqlTest extends MySqlApiTestBase {

    @Test
    void sprintsBacklogAndMembershipAreReadable() {
        long project = project(ADMIN_D1, "READ", "D1");
        member(ADMIN_D1, project, STAFF_D1, "OWNER");
        long sprint = sprint(ADMIN_D1, project);
        long planned = item(ADMIN_D1, project, sprint).json().get("id").asLong();
        long open = item(ADMIN_D1, project, null).json().get("id").asLong();
        String base = "/projects/" + project;

        assertEquals(404, as(STAFF_D1, "GET", base + "/sprints/active", null).status());
        assertEquals(200, as(ADMIN_D1, "POST", base + "/sprints/" + sprint + "/start", null).status());
        assertEquals(sprint, as(STAFF_D1, "GET", base + "/sprints/active", null).json().get("id").asLong());
        assertEquals("ACTIVE", as(STAFF_D1, "GET", base + "/sprints/" + sprint, null).json().get("state").asString());
        assertEquals(1, as(STAFF_D1, "GET", base + "/sprints?state=ACTIVE", null).json().get("totalElements").asInt());
        assertEquals(planned, as(STAFF_D1, "GET", base + "/sprints/" + sprint + "/work-items", null).json().at("/content/0/id").asLong());
        assertEquals(open, as(STAFF_D1, "GET", base + "/backlog", null).json().at("/content/0/id").asLong());
        assertEquals("OWNER", as(STAFF_D1, "GET", base + "/members/me", null).json().get("role").asString());

        for (String path : new String[]{"/sprints", "/sprints/active", "/sprints/" + sprint, "/sprints/" + sprint + "/work-items", "/backlog", "/members/me"}) {
            assertNotEquals(200, as(STAFF_D2, "GET", base + path, null).status(), path + " for someone without access");
        }
    }

    @Test
    void departmentHeadCanBeRemovedByASuperAdminOnly() {
        assertEquals(403, as(ADMIN_D1, "DELETE", "/admin/workspaces/1/departments/D1/head", null).status());
        assertTrue(as(TEMP_SA, "DELETE", "/admin/workspaces/1/departments/D1/head", null).json().get("deptHeadEmpId").isNull());
    }

    @Test
    void everyoneSeesOnlyTheirOwnProfile() {
        jdbc.update("insert into registration(reg_id, first_name, last_name, work_email, department_id, workspace_id, application_status) values (?,'Asha','Rao','asha@example.com','D1',1,'Approved')", 900000 + ADMIN_D1);
        var admin = as(ADMIN_D1, "GET", "/me", null).json();
        assertEquals(emp(ADMIN_D1), admin.get("empId").asString());
        assertEquals("Admin", admin.get("role").asString());
        assertEquals("Asha", admin.get("firstName").asString());
        assertEquals("[{\"workspaceId\":1,\"workspaceName\":\"W1\",\"deptId\":\"D1\",\"deptName\":\"Dev\"}]", admin.get("departments").toString());

        var superAdmin = as(PSA, "GET", "/me", null).json(); // without registration and department
        assertEquals("Super-Admin", superAdmin.get("role").asString());
        assertTrue(superAdmin.get("firstName").isNull());
        assertEquals(0, superAdmin.get("departments").size());
        jdbc.update("update employee set employee_status = 'Suspended' where employee_id = ?", ADMIN_D1);
        assertEquals(401, as(ADMIN_D1, "GET", "/me", null).status());
    }

    @Test
    void healthAnswersOk() {
        assertEquals("ok", as(STAFF_D1, "GET", "/check-health/Health", null).json().get("text").asString());
    }
}
