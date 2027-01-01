package com.myapp.worktrack_backend.mysql;

import com.myapp.worktrack_backend.openapi.ApiContract;
import com.myapp.worktrack_backend.registration.auth.JWTService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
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
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.junit.jupiter.api.Assertions.*;

/** Real HTTP, the real security chain, Flyway and MySQL. Subclasses share one application and one scratch database. */
@EnabledIfEnvironmentVariable(named = ScratchMySqlDatabase.ENV_URL, matches = ".+")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
abstract class MySqlApiTestBase {

    protected static final long PSA = 1, TEMP_SA = 2, ADMIN_D1 = 3, STAFF_D1 = 4, STAFF2_D1 = 5, STAFF_D2 = 6,
            ADMIN_D2 = 7, PSA2 = 8, ADMIN_W2 = 9, TEMP_SA2 = 10;
    protected static final String PASSWORD = "Integration-pass1";
    protected static final JsonMapper JSON = JsonMapper.builder().build();
    protected static final HttpClient HTTP = HttpClient.newHttpClient();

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

    protected void employee(long id, String role, int workspace, String dept) {
        jdbc.update("insert into employee(employee_id, emp_id, reg_id, role, employee_status) values (?,?,?,?,'Active')", id, emp(id), 900000 + id, role);
        jdbc.update("insert into login(password_hash, employee_id, work_email, must_change_password) values (?,?,?,false)", passwordHash, id, "seed" + id + "@example.com");
        if (dept != null) {
            jdbc.update("insert into emp_workspace(emp_id, work_id, dept_id) values (?,?,?)", emp(id), workspace, dept);
        }
    }

    /** The accounts made by employee() have no registration, and so no name, until this is called. */
    protected void named(long id, String first, String last) {
        jdbc.update("insert into registration(first_name, last_name, work_email, sex, phn_num, workspace_id, department_id, experience, birthdate, role, application_status, registration_uuid)"
                + " values (?,?,?,'F','1',1,'D1',1,'1990-01-01','Staff','Approved',?)", first, last, "named" + id + "@example.com", "named-" + id);
        jdbc.update("update employee set reg_id = (select reg_id from registration where registration_uuid = ?) where employee_id = ?", "named-" + id, id);
    }

    protected static String emp(long id) {
        return String.format("EM%06d", id);
    }

    protected Reply send(String method, String path, String token, String body) {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path))
                .header("Content-Type", "application/json")
                .method(method, body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(body));
        if (token != null) {
            request.header("Authorization", "Bearer " + token);
        }
        try {
            HttpResponse<String> r = HTTP.send(request.build(), HttpResponse.BodyHandlers.ofString());
            String text = r.body();
            Reply reply = new Reply(r.statusCode(), text.startsWith("{") || text.startsWith("[") ? JSON.readTree(text) : JSON.createObjectNode().put("text", text));
            ApiContract.check(method, path, reply.status(), reply.json());
            return reply;
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    protected Reply as(long actor, String method, String path, String body) {
        return send(method, path, token(actor), body);
    }

    protected String token(long employee) {
        List<String> hash = jdbc.queryForList("select password_hash from login where employee_id = ?", String.class, employee);
        return jwt.generateToken(employee, hash.isEmpty() ? "" : hash.get(0));
    }

    protected void account(long employee, String email) {
        jdbc.update("update login set work_email = ? where employee_id = ?", email, employee);
    }

    protected Reply login(String email, String password) {
        return send("POST", "/login", null, JSON.createObjectNode().put("work_email", email).put("password", password).toString());
    }

    protected Reply register(String email) {
        return send("POST", "/register", null, """
                {"firstName":"A","lastName":"B","workEmail":"%s","phoneNumber":"1","gender":"F","workspaceId":1,"departmentId":"D1","experience":1,"birthDate":"1990-01-01"}""".formatted(email));
    }

    protected String registered(String email) {
        Reply r = register(email);
        assertEquals(201, r.status());
        return r.json().get("registrationUUID").asString();
    }

    protected Reply approve(long actor, String uuid, String role, String dept) {
        return as(actor, "POST", "/admin/approve/" + uuid, "{\"role\":\"%s\",\"departmentId\":\"%s\",\"workspaceId\":1}".formatted(role, dept));
    }

    protected long project(long actor, String key, String dept) {
        Reply r = as(actor, "POST", "/projects", "{\"projectKey\":\"%s\",\"name\":\"Secret %s\",\"workspaceId\":1,\"deptId\":\"%s\"}".formatted(key, key, dept));
        assertEquals(201, r.status(), r.toString());
        return r.json().get("projectId").asLong();
    }

    protected long sprint(long actor, long project) {
        Reply r = as(actor, "POST", "/projects/" + project + "/sprints", "{\"name\":\"s\",\"startDate\":\"2027-01-01\",\"endDate\":\"2027-01-14\"}");
        assertEquals(201, r.status(), r.toString());
        return r.json().get("id").asLong();
    }

    protected Reply item(long actor, long project, Long sprint) {
        return as(actor, "POST", "/projects/" + project + "/work-items", "{\"title\":\"t\",\"type\":\"WORK_ITEM\",\"sprintId\":" + sprint + "}");
    }

    protected void member(long actor, long project, long employee, String role) {
        assertEquals(201, as(actor, "POST", "/projects/" + project + "/members", "{\"empId\":\"%s\",\"role\":\"%s\"}".formatted(emp(employee), role)).status());
    }

    protected String status(long employee) {
        return jdbc.queryForObject("select employee_status from employee where employee_id = ?", String.class, employee);
    }

    protected int count(String sql, Object... args) {
        return jdbc.queryForObject(sql, Integer.class, args);
    }

    /** Runs all calls at the same moment. */
    protected static List<Reply> together(List<Callable<Reply>> calls) throws Exception {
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

    protected static long having(List<Reply> replies, int status) {
        return replies.stream().filter(r -> r.status() == status).count();
    }
}
