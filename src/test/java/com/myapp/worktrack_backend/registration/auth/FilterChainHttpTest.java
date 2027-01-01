package com.myapp.worktrack_backend.registration.auth;

import jakarta.servlet.Filter;
import jakarta.servlet.ServletContext;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.FilterChainProxy;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.web.filter.CorsFilter;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * Real HTTP through the real application with the default setting, which ignores X-Forwarded-For.
 * Every test uses its own loopback address, so the counts of one test never reach another.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "spring.datasource.url=jdbc:h2:mem:worktrack_filters;MODE=MySQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "worktrack.client-limit.logins=3", "worktrack.client-limit.login-window=PT15M",
        "worktrack.client-limit.registrations=2", "worktrack.client-limit.registration-window=PT1H"})
class FilterChainHttpTest {
    private static final AtomicInteger NEXT_ADDRESS = new AtomicInteger(10);
    private static final String ORIGIN = "Origin: http://localhost:5173", PASSWORD = "Filter-chain-pass1";

    @MockitoSpyBean ClientRateLimitFilter rateLimit;
    @MockitoSpyBean JWTAuthFilter jwtFilter;
    @Autowired FilterChainProxy securityChain;
    @Autowired ServletContext servletContext;
    @Autowired JdbcTemplate jdbc;
    @Autowired PasswordEncoder encoder;
    @Value("${local.server.port}") int port;

    private String client;

    @BeforeEach
    void ownAddress() {
        client = newAddress();
    }

    private static String newAddress() {
        return "127.0.0." + NEXT_ADDRESS.getAndIncrement();
    }

    /** Always another unknown email, so that the separate limit per account never answers instead. */
    private RawHttp.Answer login(String address, String... headers) throws Exception {
        return RawHttp.send(port, address, "POST", "/login", "{\"work_email\":\"" + UUID.randomUUID() + "@example.com\",\"password\":\"wrong\"}", headers);
    }

    private RawHttp.Answer register(String address) throws Exception {
        return RawHttp.send(port, address, "POST", "/register", "{}"); // refused by validation, but it counts
    }

    private static void assertRateLimited(RawHttp.Answer answer, String path, int windowSeconds) {
        assertEquals(429, answer.status(), answer.body());
        int retryAfter = Integer.parseInt(answer.header("Retry-After"));
        assertTrue(retryAfter > windowSeconds - 60 && retryAfter <= windowSeconds, "Retry-After " + retryAfter);
        assertTrue(answer.header("Content-Type").startsWith("application/json"), answer.header("Content-Type"));
        JsonNode error = JsonMapper.builder().build().readTree(answer.body());
        assertEquals(Set.of("timestamp", "status", "code", "message", "path", "fieldErrors"), Set.copyOf(error.propertyNames()));
        assertEquals(429, error.get("status").asInt());
        assertEquals("TOO_MANY_REQUESTS", error.get("code").asString());
        assertEquals(path, error.get("path").asString());
    }

    // ── Registration and order ────────────────────────────────────────────────

    @Test
    void filtersBelongToTheSecurityChainOnly() {
        List<Filter> chain = securityChain.getFilterChains().get(0).getFilters();
        assertEquals(1, securityChain.getFilterChains().size());
        assertEquals(1, Collections.frequency(chain, rateLimit));
        assertEquals(1, Collections.frequency(chain, jwtFilter));
        int cors = chain.indexOf(chain.stream().filter(CorsFilter.class::isInstance).findFirst().orElseThrow());
        assertTrue(cors < chain.indexOf(rateLimit), "CORS first: " + chain);
        assertTrue(chain.indexOf(rateLimit) < chain.indexOf(jwtFilter), "limit before JWT: " + chain);

        Set<String> container = servletContext.getFilterRegistrations().values().stream().map(r -> r.getClassName()).collect(Collectors.toSet());
        assertFalse(container.contains(ClientRateLimitFilter.class.getName()), container.toString());
        assertFalse(container.contains(JWTAuthFilter.class.getName()), container.toString());
        assertTrue(servletContext.getFilterRegistrations().containsKey("springSecurityFilterChain"), container.toString());
    }

    @Test
    void eachFilterIsEnteredAndRunsOncePerRequest() throws Exception {
        clearInvocations(rateLimit, jwtFilter);
        assertEquals(401, login(client).status()); // reaches the controller, so the whole container chain was passed

        InOrder order = inOrder(rateLimit, jwtFilter);
        order.verify(rateLimit).doFilterInternal(any(), any(), any());
        order.verify(jwtFilter).doFilterInternal(any(), any(), any());
        verify(rateLimit, times(1)).doFilterInternal(any(), any(), any());
        verify(jwtFilter, times(1)).doFilterInternal(any(), any(), any());
        verify(rateLimit, times(1)).doFilter(any(), any(), any());
        verify(jwtFilter, times(1)).doFilter(any(), any(), any());
    }

    // ── Rate limit ────────────────────────────────────────────────────────────

    @Test
    void exactlyTheConfiguredNumberOfLoginsIsAllowed() throws Exception {
        for (int i = 1; i <= 3; i++) {
            RawHttp.Answer answer = login(client);
            assertEquals(401, answer.status(), "login " + i);
            assertTrue(answer.body().contains("INVALID_CREDENTIALS"), answer.body());
        }
        assertRateLimited(login(client), "/login", 900);
        assertEquals(401, login(newAddress()).status(), "another address has its own count");
        assertEquals(400, register(client).status(), "registrations have their own count");
    }

    @Test
    void exactlyTheConfiguredNumberOfRegistrationsIsAllowed() throws Exception {
        assertEquals(400, register(client).status());
        assertEquals(400, register(client).status());
        assertRateLimited(register(client), "/register", 3600);
        assertEquals(400, register(newAddress()).status(), "another address has its own count");
        assertEquals(401, login(client).status(), "logins have their own count");
    }

    @Test
    void aForgedForwardedAddressNeitherAvoidsNorCausesALimit() throws Exception {
        String victim = newAddress();
        for (int i = 1; i <= 3; i++) {
            assertEquals(401, login(client, "X-Forwarded-For: " + victim, "Forwarded: for=" + victim).status());
        }
        assertRateLimited(login(client, "X-Forwarded-For: 203.0.113.9", "Forwarded: for=203.0.113.9"), "/login", 900);
        assertEquals(401, login(victim).status(), "the forged address was not charged");
    }

    // ── CORS ──────────────────────────────────────────────────────────────────

    @Test
    void browsersCanReadTheRateLimitAnswer() throws Exception {
        for (int i = 1; i <= 3; i++) {
            login(client, ORIGIN);
        }
        RawHttp.Answer blocked = login(client, ORIGIN);
        assertRateLimited(blocked, "/login", 900);
        assertEquals("http://localhost:5173", blocked.header("Access-Control-Allow-Origin"));
        assertEquals("true", blocked.header("Access-Control-Allow-Credentials"));
        assertTrue(blocked.header("Access-Control-Expose-Headers").contains("Retry-After"));

        RawHttp.Answer preflight = RawHttp.send(port, client, "OPTIONS", "/login", "", ORIGIN, "Access-Control-Request-Method: POST");
        assertEquals(200, preflight.status(), "a preflight is never limited");
        assertEquals("http://localhost:5173", preflight.header("Access-Control-Allow-Origin"));
    }

    @Test
    void corsRefusesAForeignOriginBeforeItIsCounted() throws Exception {
        for (int i = 1; i <= 5; i++) {
            assertEquals(403, login(client, "Origin: https://evil.example").status());
        }
        assertEquals(401, login(client).status());
    }

    // ── JWT ───────────────────────────────────────────────────────────────────

    @Test
    void theLimitIsCheckedBeforeTheToken() throws Exception {
        for (int i = 1; i <= 3; i++) {
            RawHttp.Answer answer = login(client, "Authorization: Bearer garbage");
            assertEquals(401, answer.status());
            assertTrue(answer.body().contains("INVALID_TOKEN"), answer.body());
        }
        assertRateLimited(login(client, "Authorization: Bearer garbage"), "/login", 900);
    }

    @Test
    void tokensWorkAsBefore() throws Exception {
        String hash = encoder.encode(PASSWORD);
        jdbc.update("insert into employee(employee_id, emp_id, reg_id, role, employee_status) values (501, 'EM000501', 900501, 'Staff', 'Active')");
        jdbc.update("insert into login(password_hash, employee_id, work_email, must_change_password) values (?, 501, 'filter@example.com', false)", hash);
        try {
            RawHttp.Answer anonymous = RawHttp.send(port, client, "GET", "/me", "", ORIGIN);
            assertEquals(401, anonymous.status());
            assertTrue(anonymous.body().contains("UNAUTHENTICATED"), anonymous.body());
            assertEquals("http://localhost:5173", anonymous.header("Access-Control-Allow-Origin"));

            RawHttp.Answer signedIn = RawHttp.send(port, client, "POST", "/login", "{\"work_email\":\"filter@example.com\",\"password\":\"" + PASSWORD + "\"}");
            assertEquals(200, signedIn.status(), signedIn.body());
            String token = JsonMapper.builder().build().readTree(signedIn.body()).get("token").asString();
            clearInvocations(jwtFilter);
            for (int i = 1; i <= 5; i++) { // more than any limit: other routes are not limited
                RawHttp.Answer me = RawHttp.send(port, client, "GET", "/me", "", "Authorization: Bearer " + token);
                assertEquals(200, me.status(), me.body());
                assertTrue(me.body().contains("EM000501"), me.body());
            }
            verify(jwtFilter, times(5)).doFilterInternal(any(), any(), any());
            assertEquals(403, RawHttp.send(port, client, "GET", "/dashboards/super-admin", "", "Authorization: Bearer " + token).status());

            RawHttp.Answer forged = RawHttp.send(port, client, "GET", "/me", "", "Authorization: Bearer " + token + "x");
            assertEquals(401, forged.status());
            assertTrue(forged.body().contains("INVALID_TOKEN"), forged.body());
            jdbc.update("update employee set employee_status = 'Suspended' where employee_id = 501");
            assertTrue(RawHttp.send(port, client, "GET", "/me", "", "Authorization: Bearer " + token).body().contains("ACCOUNT_INACTIVE"));
        } finally {
            jdbc.update("delete from login where employee_id = 501");
            jdbc.update("delete from employee where employee_id = 501");
        }
    }
}
