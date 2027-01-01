package com.myapp.worktrack_backend.mysql;

import com.myapp.worktrack_backend.registration.auth.ClientRateLimitFilter;
import com.myapp.worktrack_backend.registration.auth.JWTAuthFilter;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/** Low limits with real accounts on MySQL: successful requests count once as well, and tokens are not affected. */
@EnabledIfEnvironmentVariable(named = ScratchMySqlDatabase.ENV_URL, matches = ".+")
@TestPropertySource(properties = {"worktrack.client-limit.logins=3", "worktrack.client-limit.registrations=2"})
class FilterChainApiMySqlTest extends MySqlApiTestBase {
    @MockitoSpyBean ClientRateLimitFilter rateLimit;
    @MockitoSpyBean JWTAuthFilter jwtFilter;

    @Test
    void successfulLoginsCountOnceAndTokensKeepWorking() throws Exception {
        clearInvocations(rateLimit, jwtFilter);
        String token = null;
        for (long employee : new long[]{STAFF_D1, STAFF2_D1, ADMIN_D1}) {
            Reply signedIn = login("seed" + employee + "@example.com", PASSWORD);
            assertEquals(200, signedIn.status(), signedIn.toString());
            token = signedIn.json().get("token").asString();
        }
        verify(rateLimit, times(3)).doFilter(any(), any(), any());
        verify(jwtFilter, times(3)).doFilter(any(), any(), any());

        Reply blocked = login("seed" + PSA + "@example.com", PASSWORD);
        assertEquals(429, blocked.status());
        assertEquals("TOO_MANY_REQUESTS", blocked.code());
        verify(jwtFilter, times(3)).doFilter(any(), any(), any()); // the limit answers before the token is looked at

        assertEquals(emp(ADMIN_D1), send("GET", "/me", token, null).json().get("empId").asString());
        assertEquals("UNAUTHENTICATED", send("GET", "/me", null, null).code());
    }

    @Test
    void successfulRegistrationsCountOnce() {
        registered("first@example.com");
        registered("second@example.com");
        Reply blocked = register("third@example.com");
        assertEquals(429, blocked.status());
        assertEquals("TOO_MANY_REQUESTS", blocked.code());
        assertEquals(2, count("select count(*) from registration"));
    }
}
