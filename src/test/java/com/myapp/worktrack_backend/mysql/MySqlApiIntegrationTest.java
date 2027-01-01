package com.myapp.worktrack_backend.mysql;

import com.myapp.worktrack_backend.registration.auth.JWTService;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

/** End-to-end tests over real HTTP, the real security chain, Flyway and MySQL. */
@EnabledIfEnvironmentVariable(named = ScratchMySqlDatabase.ENV_URL, matches = ".+")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class MySqlApiIntegrationTest {

    private static final long PSA = 1, TEMP_SA = 2, ADMIN_D1 = 3, STAFF_D1 = 4, STAFF2_D1 = 5, STAFF_D2 = 6,
            ADMIN_D2 = 7, PSA2 = 8, ADMIN_W2 = 9, TEMP_SA2 = 10;
    private static final String PASSWORD = "Integration-pass1";
    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final HttpClient HTTP = HttpClient.newHttpClient();

    @DynamicPropertySource
    static void mysql(DynamicPropertyRegistry registry) {
        ScratchMySqlDatabase db = ScratchMySqlDatabase.create();
        registry.add("spring.datasource.url", db::url);
        registry.add("spring.datasource.username", ScratchMySqlDatabase::username);
        registry.add("spring.datasource.password", ScratchMySqlDatabase::password);
        registry.add("spring.datasource.driver-class-name", () -> "com.mysql.cj.jdbc.Driver");
        registry.add("spring.jpa.hibernate.ddl-auto", () -> "validate");
        registry.add("spring.flyway.enabled", () -> "true");
    }

    @Value("${local.server.port}") int port;
    @Value("${jwt.secret}") String jwtSecret;
    @Autowired JdbcTemplate jdbc;
    @Autowired JWTService jwt;
    @Autowired PasswordEncoder encoder;

    record Reply(int status, JsonNode json) {
        String code() {
            return json.path("code").asString("");
        }
    }

    @BeforeEach
    void seed() {
        passwordHash = encoder.encode(PASSWORD);
        jdbc.execute("SET FOREIGN_KEY_CHECKS = 0");
        for (String t : List.of("in_app_notifications", "activity_logs", "work_item_comments", "work_items", "sprints",
                "project_members", "project", "permanent_super_admin", "login", "emp_workspace", "registration", "department", "employee", "workspace")) {
            jdbc.execute("DELETE FROM " + t);
        }
        jdbc.execute("SET FOREIGN_KEY_CHECKS = 1");
        jdbc.update("insert into workspace(w_id, workspace_name, status) values (1,'W1','Active'),(2,'W2','Active')");
        jdbc.update("insert into department(dept_id, w_id, dept_name, capacity, status) values ('D1',1,'Dev',100,'Active'),('D2',1,'Ops',100,'Active'),('D1',2,'Dev2',100,'Active')");
        employee(PSA, "Super-Admin", 0, null);
        employee(TEMP_SA, "Super-Admin", 0, null);
        employee(ADMIN_D1, "Admin", 1, "D1");
        employee(STAFF_D1, "Staff", 1, "D1");
        employee(STAFF2_D1, "Staff", 1, "D1");
        employee(STAFF_D2, "Staff", 1, "D2");
        employee(ADMIN_D2, "Admin", 1, "D2");
        employee(PSA2, "Super-Admin", 0, null);
        employee(ADMIN_W2, "Admin", 2, "D1");
        employee(TEMP_SA2, "Super-Admin", 0, null);
        jdbc.update("insert into permanent_super_admin(employee_id) values (?), (?)", PSA, PSA2);
        jdbc.update("update department set dept_head_employee_id = ? where w_id = 1", ADMIN_D1);
    }

    private String passwordHash; // BCrypt is slow on purpose, so one hash serves every seeded login

    private void employee(long id, String role, int workspace, String dept) {
        jdbc.update("insert into employee(employee_id, emp_id, reg_id, role, employee_status) values (?,?,?,?,'Active')", id, emp(id), 900000 + id, role);
        jdbc.update("insert into login(password_hash, employee_id, work_email, must_change_password) values (?,?,?,false)", passwordHash, id, "seed" + id + "@example.com");
        if (dept != null) {
            jdbc.update("insert into emp_workspace(emp_id, work_id, dept_id) values (?,?,?)", emp(id), workspace, dept);
        }
    }

    private static String emp(long id) {
        return String.format("EM%06d", id);
    }

    private Reply send(String method, String path, String token, String body) {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path))
                .header("Content-Type", "application/json")
                .method(method, body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(body));
        if (token != null) {
            request.header("Authorization", "Bearer " + token);
        }
        try {
            HttpResponse<String> r = HTTP.send(request.build(), HttpResponse.BodyHandlers.ofString());
            String text = r.body();
            return new Reply(r.statusCode(), text.startsWith("{") || text.startsWith("[") ? JSON.readTree(text) : JSON.createObjectNode().put("text", text));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private Reply as(long actor, String method, String path, String body) {
        return send(method, path, token(actor), body);
    }

    private String token(long employee) {
        List<String> hash = jdbc.queryForList("select password_hash from login where employee_id = ?", String.class, employee);
        return jwt.generateToken(employee, hash.isEmpty() ? "" : hash.get(0));
    }

    private void account(long employee, String email) {
        jdbc.update("update login set work_email = ? where employee_id = ?", email, employee);
    }

    private Reply login(String email, String password) {
        return send("POST", "/login", null, JSON.createObjectNode().put("work_email", email).put("password", password).toString());
    }

    private Reply register(String email) {
        return send("POST", "/register", null, """
                {"firstName":"A","lastName":"B","workEmail":"%s","phoneNumber":"1","gender":"F","workspaceId":1,"departmentId":"D1","experience":1,"birthDate":"1990-01-01"}""".formatted(email));
    }

    private String registered(String email) {
        Reply r = register(email);
        assertEquals(201, r.status());
        return r.json().get("registrationUUID").asString();
    }

    private Reply approve(long actor, String uuid, String role, String dept) {
        return as(actor, "POST", "/admin/approve/" + uuid, "{\"role\":\"%s\",\"departmentId\":\"%s\",\"workspaceId\":1}".formatted(role, dept));
    }

    private long project(long actor, String key, String dept) {
        Reply r = as(actor, "POST", "/projects", "{\"projectKey\":\"%s\",\"name\":\"Secret %s\",\"workspaceId\":1,\"deptId\":\"%s\"}".formatted(key, key, dept));
        assertEquals(201, r.status(), r.toString());
        return r.json().get("projectId").asLong();
    }

    private long sprint(long actor, long project) {
        Reply r = as(actor, "POST", "/projects/" + project + "/sprints", "{\"name\":\"s\",\"startDate\":\"2027-01-01\",\"endDate\":\"2027-01-14\"}");
        assertEquals(201, r.status(), r.toString());
        return r.json().get("id").asLong();
    }

    private Reply item(long actor, long project, Long sprint) {
        return as(actor, "POST", "/projects/" + project + "/work-items", "{\"title\":\"t\",\"type\":\"WORK_ITEM\",\"sprintId\":" + sprint + "}");
    }

    private void member(long actor, long project, long employee, String role) {
        assertEquals(201, as(actor, "POST", "/projects/" + project + "/members", "{\"empId\":\"%s\",\"role\":\"%s\"}".formatted(emp(employee), role)).status());
    }

    private String status(long employee) {
        return jdbc.queryForObject("select employee_status from employee where employee_id = ?", String.class, employee);
    }

    private int count(String sql, Object... args) {
        return jdbc.queryForObject(sql, Integer.class, args);
    }

    /** Runs all calls at the same moment. */
    private static List<Reply> together(List<Callable<Reply>> calls) throws Exception {
        CountDownLatch go = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(calls.size());
        try {
            List<Future<Reply>> futures = new ArrayList<>();
            for (Callable<Reply> call : calls) {
                futures.add(pool.submit(() -> {
                    go.await();
                    return call.call();
                }));
            }
            go.countDown();
            List<Reply> replies = new ArrayList<>();
            for (Future<Reply> f : futures) {
                replies.add(f.get());
            }
            return replies;
        } finally {
            pool.shutdownNow();
        }
    }

    private static long having(List<Reply> replies, int status) {
        return replies.stream().filter(r -> r.status() == status).count();
    }

    // ── Registration and approval ─────────────────────────────────────────────

    @Test
    void approvalProvisionsAnEmployeeWhoMustChangePasswordBeforeWorking() {
        String uuid = registered("new@example.com");
        Reply approved = approve(ADMIN_D1, uuid, "Staff", "D1");
        assertEquals(202, approved.status(), approved.toString());
        String empId = approved.json().get("empId").asString();
        assertEquals(1, count("select count(*) from emp_workspace where emp_id = ? and work_id = 1 and dept_id = 'D1'", empId));
        assertEquals(409, approve(ADMIN_D1, uuid, "Staff", "D1").status());

        String temporary = approved.json().get("password").asString();
        String credentials = JSON.createObjectNode().put("work_email", "new@example.com").put("password", temporary).toString();
        Reply login = send("POST", "/login", null, credentials);
        assertEquals(200, login.status());
        String token = login.json().get("token").asString();
        Reply blocked = send("GET", "/notifications", token, null);
        assertEquals(403, blocked.status());
        assertEquals("PASSWORD_CHANGE_REQUIRED", blocked.code());

        String change = JSON.createObjectNode().put("currentPassword", temporary).put("newPassword", PASSWORD).toString();
        assertEquals(204, send("POST", "/login/change-password", token, change).status());
        Reply oldToken = send("GET", "/notifications", token, null);
        assertEquals(401, oldToken.status(), "the token of the temporary password must stop working at once");
        assertEquals("INVALID_TOKEN", oldToken.code());
        assertEquals(401, send("POST", "/login/change-password", token, change).status());
        assertEquals(401, login("new@example.com", temporary).status());

        Reply again = login("new@example.com", PASSWORD);
        assertEquals(200, again.status());
        assertEquals(200, send("GET", "/notifications", again.json().get("token").asString(), null).status());
    }

    @Test
    void passwordChangeEndsEverySessionOfThatAccountOnly() {
        account(STAFF_D1, "one@example.com");
        account(STAFF2_D1, "two@example.com");
        String first = login("one@example.com", PASSWORD).json().get("token").asString();
        String second = login("one@example.com", PASSWORD).json().get("token").asString();
        String other = login("two@example.com", PASSWORD).json().get("token").asString();

        String wrong = JSON.createObjectNode().put("currentPassword", "wrong").put("newPassword", PASSWORD).toString();
        assertEquals(401, send("POST", "/login/change-password", first, wrong).status());
        assertEquals(200, send("GET", "/notifications", second, null).status(), "a failed change ends nothing");

        // even the same password again is a change
        String same = JSON.createObjectNode().put("currentPassword", PASSWORD).put("newPassword", PASSWORD).toString();
        assertEquals(204, send("POST", "/login/change-password", first, same).status());
        for (String token : List.of(first, second)) {
            assertEquals("INVALID_TOKEN", send("GET", "/notifications", token, null).code());
        }
        assertEquals(200, send("GET", "/notifications", other, null).status());
    }

    @Test
    void tokenIsRejectedWhenTheLoginRecordIsMissing() {
        account(STAFF_D1, "orphan@example.com");
        String token = login("orphan@example.com", PASSWORD).json().get("token").asString();
        assertEquals(200, send("GET", "/notifications", token, null).status());

        assertEquals(1, jdbc.update("delete from login where employee_id = ?", STAFF_D1));

        String change = JSON.createObjectNode().put("currentPassword", PASSWORD).put("newPassword", PASSWORD).toString();
        for (Reply r : List.of(send("GET", "/notifications", token, null), send("POST", "/login/change-password", token, change))) {
            assertEquals(401, r.status(), r.toString());
            assertEquals("INVALID_TOKEN", r.code());
        }
        assertEquals("Active", status(STAFF_D1));
    }

    // ── Sign-in limit ─────────────────────────────────────────────────────────

    @Test
    void repeatedWrongPasswordsBlockTheAccountButNotOthers() {
        account(STAFF_D1, "limited@example.com");
        account(STAFF2_D1, "free@example.com");
        for (int i = 0; i < 10; i++) {
            // MySQL matches these spellings to the same account, so they must share one count
            assertEquals(401, login(i % 2 == 0 ? "LIMITED@example.com" : "l\u00edmited@example.com", "wrong").status());
        }
        Reply blocked = login("limited@example.com", PASSWORD);
        assertEquals(429, blocked.status(), "even the right password must wait");
        assertEquals("TOO_MANY_LOGIN_ATTEMPTS", blocked.code());
        assertEquals(200, login("free@example.com", PASSWORD).status());
    }

    @Test
    void unknownEmailsAreLimitedLikeRealOnes() {
        for (int i = 0; i < 10; i++) {
            assertEquals(401, login("ghost@example.com", "wrong").status());
        }
        assertEquals(429, login("ghost@example.com", "wrong").status());
    }

    @Test
    void parallelGuessesCannotExceedTheLimit() throws Exception {
        account(STAFF_D1, "parallel@example.com");
        List<Callable<Reply>> calls = new ArrayList<>();
        for (int i = 0; i < 25; i++) {
            calls.add(() -> login("parallel@example.com", "wrong"));
        }
        List<Reply> replies = together(calls);
        assertEquals(10, having(replies, 401), replies.toString());
        assertEquals(15, having(replies, 429), replies.toString());
    }

    @Test
    void guessingTheCurrentPasswordWithAStolenTokenIsLimited() {
        account(STAFF_D1, "stolen@example.com");
        String token = login("stolen@example.com", PASSWORD).json().get("token").asString();
        String guess = JSON.createObjectNode().put("currentPassword", "wrong").put("newPassword", PASSWORD).toString();
        for (int i = 0; i < 10; i++) {
            assertEquals(401, send("POST", "/login/change-password", token, guess).status());
        }
        assertEquals(429, send("POST", "/login/change-password", token, guess).status());
    }

    @ParameterizedTest
    @CsvSource({
            "4,Staff,D1,403", "3,Staff,D1,202", "3,Staff,D2,403", "3,Admin,D1,403", "3,Super-Admin,D1,403",
            "2,Staff,D2,202", "2,Admin,D1,202", "2,Super-Admin,D1,403", "1,Super-Admin,D1,202"})
    void approvalMatrix(long actor, String role, String dept, int expected) {
        assertEquals(expected, approve(actor, registered("m@example.com"), role, dept).status());
        assertEquals(expected == 202 ? 1 : 0, count("select count(*) from login where employee_id > 10"));
    }

    @ParameterizedTest
    @CsvSource({"4,403", "7,403", "3,202", "2,202", "1,202"})
    void rejectionMatrix(long actor, int expected) {
        assertEquals(expected, as(actor, "POST", "/admin/reject/" + registered("m@example.com"), null).status());
        assertEquals(0, count("select count(*) from login where employee_id > 10"));
        assertEquals(10, count("select count(*) from employee"));
    }

    @Test
    void parallelApprovalsNeverOverfillADepartment() throws Exception {
        for (int round = 0; round < 5; round++) {
            int seats = count("select count(*) from emp_workspace where work_id = 1 and dept_id = 'D1'") + 1;
            jdbc.update("update department set capacity = ? where w_id = 1 and dept_id = 'D1'", seats);
            List<Callable<Reply>> calls = new ArrayList<>();
            for (int i = 0; i < 4; i++) {
                String uuid = registered("c" + round + "_" + i + "@example.com");
                calls.add(() -> approve(TEMP_SA, uuid, "Staff", "D1"));
            }
            List<Reply> replies = together(calls);
            assertEquals(1, having(replies, 202), replies.toString());
            assertEquals(3, having(replies, 409), replies.toString());
            assertEquals(seats, count("select count(*) from emp_workspace where work_id = 1 and dept_id = 'D1'"));
        }
    }

    @Test
    void parallelApprovalsOfOneRegistrationProvisionOneEmployee() throws Exception {
        String uuid = registered("one@example.com");
        Callable<Reply> call = () -> approve(TEMP_SA, uuid, "Staff", "D1");
        List<Reply> replies = together(List.of(call, call, call, call));
        assertEquals(1, having(replies, 202), replies.toString());
        assertEquals(3, having(replies, 409), replies.toString());
        assertEquals(1, count("select count(*) from login where employee_id > 10"));
    }

    @Test
    void parallelRegistrationsKeepOnePendingPerEmail() throws Exception {
        Callable<Reply> call = () -> register("same@example.com");
        List<Reply> replies = together(List.of(call, call, call, call, call, call));
        assertEquals(1, having(replies, 201), replies.toString());
        assertEquals(5, having(replies, 409), replies.toString());
    }

    @Test
    void rejectedApplicantCanRegisterAgainAndKeepsHistory() {
        String first = registered("again@example.com");
        assertEquals(409, register("again@example.com").status());
        assertEquals(202, as(ADMIN_D1, "POST", "/admin/reject/" + first, null).status());

        String second = registered("again@example.com");
        assertEquals("Rejected", jdbc.queryForObject("select application_status from registration where registration_uuid = ?", String.class, first));
        assertEquals(200, send("GET", "/register/" + first, null, null).status());
        assertEquals(202, approve(ADMIN_D1, second, "Staff", "D1").status());
        assertEquals(409, register("again@example.com").status());
        assertEquals(409, register("AGAIN@example.com").status());
    }

    @Test
    void registrationRejectsInvalidInput() {
        Reply r = send("POST", "/register", null, """
                {"firstName":"A","lastName":"B","workEmail":"v@example.com","phoneNumber":"%s","gender":"1","workspaceId":1,"departmentId":"TOOLONG","experience":1,"birthDate":"2999-01-01"}""".formatted("1".repeat(60)));
        assertEquals(400, r.status());
        for (String field : List.of("phoneNumber", "gender", "departmentId", "birthDate")) {
            assertTrue(r.json().get("fieldErrors").has(field), field);
        }
    }

    // ── HOD ───────────────────────────────────────────────────────────────────

    @ParameterizedTest
    @CsvSource({"suspend", "terminate", "change-role"})
    void ineligibleHodBlocksApprovalsUntilASuperAdminAppointsAnother(String action) {
        String uuid = registered("h@example.com");
        assertEquals(200, as(TEMP_SA, "POST", "/employee-action/" + action + "/" + emp(ADMIN_D1), "{\"requestedRole\":\"Staff\"}").status());
        assertEquals(ADMIN_D1, count("select dept_head_employee_id from department where w_id = 1 and dept_id = 'D1'"), "assignment is preserved");

        Reply blocked = approve(TEMP_SA, uuid, "Staff", "D1");
        assertEquals(409, blocked.status());
        assertEquals("DEPARTMENT_HEAD_INELIGIBLE", blocked.code());

        String head = "/admin/workspaces/1/departments/D1/head";
        String body = "{\"empId\":\"" + emp(ADMIN_D2) + "\"}";
        assertEquals(403, as(ADMIN_D2, "PUT", head, body).status());
        assertEquals(409, as(TEMP_SA, "PUT", head, "{\"empId\":\"" + emp(ADMIN_W2) + "\"}").status(), "other workspace");
        assertEquals(200, as(TEMP_SA, "PUT", head, body).status());
        assertEquals(202, approve(TEMP_SA, uuid, "Staff", "D1").status());
    }

    // ── Employee lifecycle and permanent authority ────────────────────────────

    @ParameterizedTest
    @CsvSource({
            "4,5,403", "3,4,200", "3,6,200", "7,4,200", "9,4,403", "3,7,403", "3,2,403",
            "2,4,200", "2,3,200", "2,10,403", "2,1,403", "1,2,200", "1,3,200", "3,3,403", "1,1,403"})
    void terminationMatrix(long actor, long target, int expected) {
        assertEquals(expected, as(actor, "POST", "/employee-action/terminate/" + emp(target), null).status());
        assertEquals(expected == 200 ? "Terminated" : "Active", status(target));
    }

    @ParameterizedTest
    @CsvSource({
            "4,5,Admin,403", "3,6,Admin,200", "9,4,Admin,403", "3,7,Staff,403", "3,4,Super-Admin,403",
            "2,3,Staff,200", "2,3,Super-Admin,403", "2,10,Admin,403", "1,3,Super-Admin,200", "1,2,Admin,200", "1,8,Admin,403"})
    void roleChangeMatrix(long actor, long target, String role, int expected) {
        assertEquals(expected, as(actor, "POST", "/employee-action/change-role/" + emp(target), "{\"requestedRole\":\"" + role + "\"}").status());
    }

    @Test
    void suspendActivateAndTerminatedIsFinalWithHistoryKept() {
        assertEquals(200, as(ADMIN_D1, "POST", "/employee-action/suspend/" + emp(STAFF_D1), null).status());
        Reply suspended = as(STAFF_D1, "GET", "/notifications", null);
        assertEquals(401, suspended.status());
        assertEquals("ACCOUNT_INACTIVE", suspended.code());
        assertEquals(200, as(ADMIN_D1, "POST", "/employee-action/activate/" + emp(STAFF_D1), null).status());
        assertEquals(200, as(STAFF_D1, "GET", "/notifications", null).status());
        assertEquals(200, as(ADMIN_D1, "POST", "/employee-action/terminate/" + emp(STAFF_D1), null).status());
        assertEquals(403, as(PSA, "POST", "/employee-action/activate/" + emp(STAFF_D1), null).status());
        assertEquals(1, count("select count(*) from emp_workspace where emp_id = ?", emp(STAFF_D1)));
    }

    @ParameterizedTest
    @CsvSource({
            "suspend,Active,", "activate,Suspended,", "terminate,Active,", "terminate,Suspended,",
            "change-role,Active,Admin", "change-role,Active,Staff", "change-role,Suspended,Admin"})
    void permanentSuperAdminCannotManageAnotherPermanentSuperAdmin(String action, String before, String requestedRole) {
        jdbc.update("update employee set employee_status = ? where employee_id = ?", before, PSA2);
        Reply r = as(PSA, "POST", "/employee-action/" + action + "/" + emp(PSA2), requestedRole == null ? null : "{\"requestedRole\":\"" + requestedRole + "\"}");
        assertEquals(403, r.status(), r.toString());
        assertTrue(r.json().get("message").asString().contains("Permanent Super-Admin"), "denied for another reason: " + r);
        assertEquals(before, status(PSA2));
        assertEquals("Super-Admin", jdbc.queryForObject("select role from employee where employee_id = ?", String.class, PSA2));
        assertEquals(1, count("select count(*) from permanent_super_admin where employee_id = ?", PSA2));
    }

    @Test
    void permanentSuperAdminStillManagesTemporarySuperAdmins() {
        assertEquals(200, as(PSA, "POST", "/employee-action/suspend/" + emp(TEMP_SA), null).status());
        assertEquals(200, as(PSA, "POST", "/employee-action/activate/" + emp(TEMP_SA), null).status());
        assertEquals(200, as(PSA, "POST", "/employee-action/change-role/" + emp(TEMP_SA2), "{\"requestedRole\":\"Admin\"}").status());
        assertEquals(200, as(PSA, "POST", "/employee-action/terminate/" + emp(TEMP_SA), null).status());
    }

    @Test
    void permanentSuperAdminsAreProtectedAndStaleRecordsGrantNothing() {
        assertEquals(403, as(PSA, "POST", "/employee-action/terminate/" + emp(PSA2), null).status());
        assertEquals("Active", status(PSA2));

        // a record left behind after an out-of-band demotion
        jdbc.update("update employee set role = 'Admin' where employee_id = ?", PSA2);
        assertEquals(403, as(PSA2, "POST", "/employee-action/terminate/" + emp(TEMP_SA), null).status());
        assertEquals(403, as(PSA, "POST", "/employee-action/change-role/" + emp(PSA2), "{\"requestedRole\":\"Super-Admin\"}").status());
    }

    @ParameterizedTest
    @CsvSource({"4,5", "9,4", "3,7", "3,2", "2,10", "2,1", "1,8"})
    void unauthorizedActorsCannotProbeTheStatusOfAnEmployee(long actor, long target) {
        Set<String> answers = new HashSet<>();
        for (String state : List.of("Active", "Suspended", "Terminated")) {
            jdbc.update("update employee set employee_status = ? where employee_id = ?", state, target);
            for (String action : List.of("suspend", "activate", "terminate")) {
                Reply r = as(actor, "POST", "/employee-action/" + action + "/" + emp(target), null);
                answers.add(r.status() + " " + r.code() + " " + r.json().get("message").asString());
                assertEquals(state, status(target));
            }
        }
        assertEquals(1, answers.size(), answers.toString());
        assertTrue(answers.iterator().next().startsWith("403 ACCESS_DENIED"), answers.toString());
    }

    @Test
    void authorizedActorsStillLearnWhyATransitionIsInvalid() {
        for (String[] c : new String[][]{{"Suspended", "suspend"}, {"Terminated", "suspend"}, {"Active", "activate"}, {"Terminated", "activate"}, {"Terminated", "terminate"}}) {
            jdbc.update("update employee set employee_status = ? where employee_id = ?", c[0], STAFF_D1);
            Reply r = as(ADMIN_D1, "POST", "/employee-action/" + c[1] + "/" + emp(STAFF_D1), null);
            assertEquals(403, r.status());
            assertEquals("Invalid lifecycle transition", r.json().get("message").asString());
        }
    }

    @Test
    void unauthorizedActorsCannotProbeTheStateOfARegistration() {
        Set<String> answers = new HashSet<>();
        String uuid = registered("probe@example.com");
        for (String state : List.of("Pending", "Approved", "Rejected")) {
            jdbc.update("update registration set application_status = ? where registration_uuid = ?", state, uuid);
            for (Reply r : List.of(approve(STAFF_D1, uuid, "Staff", "D1"), as(STAFF_D1, "POST", "/admin/reject/" + uuid, null))) {
                answers.add(r.status() + " " + r.code() + " " + r.json().get("message").asString());
            }
        }
        assertEquals(1, answers.size(), answers.toString());
        assertEquals(409, approve(ADMIN_D1, uuid, "Staff", "D1").status());
        assertEquals(409, as(ADMIN_D1, "POST", "/admin/reject/" + uuid, null).status());
    }

    /** Runs the exact statements documented in HANDOFF.md. */
    @Test
    void documentedRecoveryRestoresASuspendedPermanentSuperAdminWithoutRevivingOldTokens() throws Exception {
        account(PSA2, "psa2@example.com");
        String stolen = login("psa2@example.com", PASSWORD).json().get("token").asString();
        jdbc.update("update employee set employee_status = 'Suspended' where employee_id = ?", PSA2);
        assertEquals("ACCOUNT_INACTIVE", send("GET", "/notifications", stolen, null).code());

        // the danger: changing only the status makes the old token work again
        jdbc.update("update employee set employee_status = 'Active' where employee_id = ?", PSA2);
        assertEquals(200, send("GET", "/notifications", stolen, null).status());
        jdbc.update("update employee set employee_status = 'Suspended' where employee_id = ?", PSA2);

        String temporary = "Recovery-temp-1";
        String handoff = Files.readString(Path.of("HANDOFF.md")).replace("\r", "");
        String section = handoff.substring(handoff.indexOf("**A. Suspended account.**"));
        String sql = section.substring(section.indexOf("```sql\n") + 7, section.indexOf("\n```\n"))
                .lines().map(line -> line.replaceFirst("\\s*-- .*", "")).collect(Collectors.joining("\n"))
                .replace("<emp id>", emp(PSA2)).replace("<bcrypt hash>", encoder.encode(temporary));
        jdbc.execute((ConnectionCallback<Void>) c -> {
            try (Statement s = c.createStatement()) {
                for (String statement : sql.split(";\n?")) {
                    s.execute(statement);
                }
            }
            return null;
        });

        assertEquals("Active", status(PSA2));
        assertEquals("INVALID_TOKEN", send("GET", "/notifications", stolen, null).code());
        assertEquals(401, login("psa2@example.com", PASSWORD).status());
        Reply again = login("psa2@example.com", temporary);
        assertEquals(200, again.status());
        assertTrue(again.json().get("mustChangePassword").asBoolean());
    }

    @Test
    void parallelActivationCannotUndoATermination() throws Exception {
        for (int round = 0; round < 10; round++) {
            jdbc.update("update employee set employee_status = 'Suspended' where employee_id = ?", STAFF_D1);
            together(List.of(
                    () -> as(PSA, "POST", "/employee-action/terminate/" + emp(STAFF_D1), null),
                    () -> as(TEMP_SA, "POST", "/employee-action/activate/" + emp(STAFF_D1), null)));
            assertEquals("Terminated", status(STAFF_D1));
        }
    }

    // ── Projects, sprints, activity ───────────────────────────────────────────

    @Test
    void projectsCanBeCreatedAndListedWithinScope() {
        project(ADMIN_D1, "A", "D1");
        String body = "{\"projectKey\":\"A\",\"name\":\"n\",\"workspaceId\":1,\"deptId\":\"D1\"}";
        assertEquals(409, as(ADMIN_D1, "POST", "/projects", body).status());
        assertEquals(403, as(ADMIN_D2, "POST", "/projects", body).status());
        assertEquals(1, as(ADMIN_D1, "GET", "/workspaces/1/departments/D1/projects", null).json().get("content").size());
        assertEquals(403, as(ADMIN_D2, "GET", "/workspaces/1/departments/D1/projects", null).status());
        assertEquals(1, as(TEMP_SA, "GET", "/workspaces/1/projects", null).json().get("content").size());
        Reply dashboard = as(ADMIN_D1, "GET", "/dashboards/department/1/D1", null);
        assertEquals(200, dashboard.status());
        assertEquals(1, dashboard.json().get("totalProjects").asInt());
    }

    @Test
    void parallelSprintStartsLeaveExactlyOneActive() throws Exception {
        long p = project(ADMIN_D1, "A", "D1");
        for (int round = 0; round < 5; round++) {
            jdbc.update("update sprints set state = 'COMPLETED' where state = 'ACTIVE'");
            List<Callable<Reply>> calls = new ArrayList<>();
            for (int i = 0; i < 4; i++) {
                long s = sprint(ADMIN_D1, p);
                calls.add(() -> as(ADMIN_D1, "POST", "/projects/" + p + "/sprints/" + s + "/start", null));
            }
            List<Reply> replies = together(calls);
            assertEquals(1, having(replies, 200), replies.toString());
            assertEquals(3, replies.stream().filter(r -> r.code().equals("ACTIVE_SPRINT_EXISTS")).count(), replies.toString());
            assertEquals(1, count("select count(*) from sprints where state = 'ACTIVE'"));
        }
    }

    @Test
    void workItemsCannotBeCreatedInForeignClosedOrUnmanagedSprints() {
        long a = project(ADMIN_D1, "A", "D1");
        long b = project(ADMIN_D2, "B", "D2");
        member(ADMIN_D1, a, STAFF_D1, "CONTRIBUTOR");
        long sprintA = sprint(ADMIN_D1, a);
        long sprintB = sprint(ADMIN_D2, b);

        assertEquals(404, item(ADMIN_D1, a, sprintB).status());
        assertEquals(404, item(ADMIN_D1, a, 999999L).status());
        assertEquals(403, item(STAFF_D1, a, sprintA).status());
        assertEquals(201, item(ADMIN_D1, a, sprintA).status());
        assertEquals(201, item(STAFF_D1, a, null).status());
        as(ADMIN_D1, "POST", "/projects/" + a + "/sprints/" + sprintA + "/cancel", null);
        assertEquals(400, item(ADMIN_D1, a, sprintA).status());
    }

    @Test
    void activityOfAnotherProjectIsNotVisible() {
        long a = project(ADMIN_D1, "A", "D1");
        long b = project(ADMIN_D2, "B", "D2");
        member(ADMIN_D1, a, STAFF_D1, "VIEWER");
        long itemB = item(ADMIN_D2, b, null).json().get("id").asLong();
        assertEquals(201, as(ADMIN_D2, "POST", "/projects/" + b + "/work-items/" + itemB + "/comments", "{\"content\":\"confidential\"}").status());

        assertEquals(1, as(ADMIN_D2, "GET", "/projects/" + b + "/activity/WORK_ITEM/" + itemB, null).json().get("content").size());
        assertEquals(0, as(STAFF_D1, "GET", "/projects/" + a + "/activity/WORK_ITEM/" + itemB, null).json().get("content").size());
        Reply denied = as(STAFF_D1, "GET", "/projects/" + b + "/metrics", null);
        assertEquals(403, denied.status());
        assertFalse(denied.toString().contains("Secret B"), "project name must not leak");
    }

    // ── Security and errors ───────────────────────────────────────────────────

    @Test
    void anonymousCallersReachOnlyPublicRoutes() {
        for (String path : List.of("/workspaces/1/projects", "/workspaces/1/departments/D1/projects", "/projects/1", "/dashboards/staff", "/error")) {
            Reply r = send("GET", path, null, null);
            assertEquals(401, r.status(), path);
            assertEquals("UNAUTHENTICATED", r.code(), path);
        }
        assertEquals(200, send("GET", "/workspaces/active", null, null).status());
        assertEquals(200, send("GET", "/workspace/1/departments", null, null).status());
        assertEquals(404, send("GET", "/register/unknown", null, null).status());
        assertEquals(200, send("GET", "/api-docs", null, null).status());
    }

    @Test
    void invalidAndExpiredTokensAreRejected() {
        assertEquals("INVALID_TOKEN", send("GET", "/notifications", "garbage", null).code());
        String expired = Jwts.builder().setSubject("3").setExpiration(new Date(System.currentTimeMillis() - 1000))
                .signWith(Keys.hmacShaKeyFor(jwtSecret.getBytes(StandardCharsets.UTF_8))).compact();
        Reply r = send("GET", "/notifications", expired, null);
        assertEquals(401, r.status());
        assertEquals("INVALID_TOKEN", r.code());
        assertEquals(401, as(424242, "GET", "/notifications", null).status(), "unknown employee");
    }

    @Test
    void loginRevealsAccountStatusOnlyToSomeoneWithThePassword() {
        account(STAFF_D1, "s@example.com");
        jdbc.update("update employee set employee_status = 'Suspended' where employee_id = ?", STAFF_D1);
        String body = "{\"work_email\":\"%s\",\"password\":\"%s\"}";
        Reply wrong = send("POST", "/login", null, body.formatted("s@example.com", "wrong"));
        Reply unknown = send("POST", "/login", null, body.formatted("nobody@example.com", "wrong"));
        assertEquals(401, wrong.status());
        assertEquals(401, unknown.status());
        assertEquals(wrong.code(), unknown.code());
        assertEquals(wrong.json().get("message"), unknown.json().get("message"));
        assertEquals(403, send("POST", "/login", null, body.formatted("s@example.com", PASSWORD)).status());
    }

    @Test
    void errorsUseTheStandardBodyAndTheRightStatus() {
        long p = project(ADMIN_D1, "A", "D1");
        String items = "/projects/" + p + "/work-items";
        assertError(400, "MALFORMED_REQUEST", as(ADMIN_D1, "POST", "/projects", "{bad"));
        assertError(400, "VALIDATION_FAILED", as(ADMIN_D1, "POST", "/projects", "{}"));
        assertError(400, "INVALID_PARAMETER", as(ADMIN_D1, "GET", "/projects/abc", null));
        assertError(400, "INVALID_PARAMETER", as(ADMIN_D1, "GET", items + "?sort=nope", null));
        assertError(400, "INVALID_REQUEST", as(ADMIN_D1, "GET", items + "?type=FOO", null));
        assertError(404, "NOT_FOUND", as(ADMIN_D1, "GET", "/no-such-route", null));
        assertError(404, "PROJECT_NOT_FOUND", as(ADMIN_D1, "GET", "/projects/999999", null));
        assertError(405, "METHOD_NOT_ALLOWED", as(ADMIN_D1, "DELETE", "/projects/" + p, null));
        assertError(403, "ACCESS_DENIED", as(STAFF_D1, "GET", "/projects/" + p, null));
    }

    private static void assertError(int status, String code, Reply r) {
        assertEquals(status, r.status(), r.toString());
        assertEquals(code, r.code(), r.toString());
        assertEquals(status, r.json().get("status").asInt());
        assertFalse(r.toString().contains("com.myapp"), "no internals in errors");
    }
}
