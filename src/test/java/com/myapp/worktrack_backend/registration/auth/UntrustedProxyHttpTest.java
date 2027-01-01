package com.myapp.worktrack_backend.registration.auth;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** WORKTRACK_FORWARD_HEADERS_STRATEGY=native, but the sender of X-Forwarded-For is not one of the trusted proxies. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "spring.datasource.url=jdbc:h2:mem:worktrack_no_proxy;MODE=MySQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "worktrack.client-limit.logins=2", "server.forward-headers-strategy=native",
        "server.tomcat.remoteip.internal-proxies=10[.]0[.]0[.]1"})
class UntrustedProxyHttpTest {
    @Value("${local.server.port}") int port;

    @Test
    void theHeaderIsIgnored() throws Exception {
        assertEquals(401, TrustedProxyHttpTest.login(port, "127.0.0.1", "203.0.113.4"));
        assertEquals(401, TrustedProxyHttpTest.login(port, "127.0.0.1", "203.0.113.5"));
        assertEquals(429, TrustedProxyHttpTest.login(port, "127.0.0.1", "203.0.113.6"));
    }
}
