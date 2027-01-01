package com.myapp.worktrack_backend.registration.auth;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** WORKTRACK_FORWARD_HEADERS_STRATEGY=native: X-Forwarded-For counts, but only from a proxy that Tomcat trusts. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "spring.datasource.url=jdbc:h2:mem:worktrack_proxy;MODE=MySQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "worktrack.client-limit.logins=2", "server.forward-headers-strategy=native"})
class TrustedProxyHttpTest {
    @Value("${local.server.port}") int port;

    static int login(int port, String from, String forwardedFor) throws Exception {
        return RawHttp.send(port, from, "POST", "/login", "{\"work_email\":\"" + UUID.randomUUID() + "@example.com\",\"password\":\"wrong\"}", "X-Forwarded-For: " + forwardedFor).status();
    }

    /** The test itself is the proxy: loopback addresses are trusted by default. */
    @Test
    void clientsBehindATrustedProxyAreCountedSeparately() throws Exception {
        assertEquals(401, login(port, "127.0.0.1", "203.0.113.1"));
        assertEquals(401, login(port, "127.0.0.1", "203.0.113.1"));
        assertEquals(429, login(port, "127.0.0.1", "203.0.113.1"));
        assertEquals(401, login(port, "127.0.0.1", "203.0.113.2"));
    }

    /** A proxy that appends the real address leaves forged values on the left. */
    @Test
    void forgedValuesInFrontOfTheRealAddressAreIgnored() throws Exception {
        assertEquals(401, login(port, "127.0.0.1", "198.51.100.1, 203.0.113.3"));
        assertEquals(401, login(port, "127.0.0.1", "198.51.100.2, 203.0.113.3"));
        assertEquals(429, login(port, "127.0.0.1", "198.51.100.3, 203.0.113.3"));
    }
}
