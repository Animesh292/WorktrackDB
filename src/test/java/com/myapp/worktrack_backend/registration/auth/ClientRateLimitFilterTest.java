package com.myapp.worktrack_backend.registration.auth;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.*;

class ClientRateLimitFilterTest {
    private final ClientRateLimitFilter filter = new ClientRateLimitFilter(2, Duration.ofMinutes(15), 1, Duration.ofHours(1));

    private MockHttpServletResponse request(String method, String path, String address) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest(method, path);
        request.setServletPath(path);
        request.setRemoteAddr(address);
        request.addHeader("X-Forwarded-For", "9.9.9." + System.nanoTime() % 250);
        MockHttpServletResponse response = new MockHttpServletResponse();
        filter.doFilter(request, response, new MockFilterChain());
        return response;
    }

    @Test
    void limitsEachAddressAndEachFormSeparately() throws Exception {
        assertEquals(200, request("POST", "/login", "1.1.1.1").getStatus());
        assertEquals(200, request("POST", "/login", "1.1.1.1").getStatus());
        MockHttpServletResponse blocked = request("POST", "/login", "1.1.1.1");
        assertEquals(429, blocked.getStatus(), "a changed X-Forwarded-For header does not help");
        assertTrue(blocked.getContentAsString().contains("TOO_MANY_REQUESTS"));
        int retry = Integer.parseInt(blocked.getHeader("Retry-After"));
        assertTrue(retry > 800 && retry <= 900, "" + retry);
        assertEquals(200, request("POST", "/login", "1.1.1.2").getStatus());
        assertEquals(200, request("POST", "/register", "1.1.1.1").getStatus());
        assertEquals(429, request("POST", "/register", "1.1.1.1").getStatus());
    }

    @Test
    void otherRequestsAreNotCounted() throws Exception {
        for (int i = 0; i < 5; i++) {
            assertEquals(200, request("OPTIONS", "/login", "1.1.1.1").getStatus());
            assertEquals(200, request("GET", "/register/x", "1.1.1.1").getStatus());
            assertEquals(200, request("POST", "/projects", "1.1.1.1").getStatus());
        }
    }

    @Test
    void oneIpv6NetworkIsOneClient() throws Exception {
        assertEquals(ClientRateLimitFilter.client("2001:db8:1:2::1"), ClientRateLimitFilter.client("2001:db8:1:2:ffff::9"));
        assertNotEquals(ClientRateLimitFilter.client("2001:db8:1:2::1"), ClientRateLimitFilter.client("2001:db8:1:3::1"));
    }
}
