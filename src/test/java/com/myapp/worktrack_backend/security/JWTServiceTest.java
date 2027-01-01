package com.myapp.worktrack_backend.security;

import com.myapp.worktrack_backend.registration.auth.JWTService;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.nio.charset.StandardCharsets;
import java.util.Date;

import static org.junit.jupiter.api.Assertions.*;

class JWTServiceTest {
    private static final String SECRET = "unit-test-signing-secret-of-at-least-32-bytes";
    private final JWTService jwt = new JWTService();

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(jwt, "secret", SECRET);
    }

    @Test
    void tokenIsOutdatedAsSoonAsTheStoredPasswordHashChanges() {
        String token = jwt.generateToken(7L, "hash-1");
        assertEquals("7", jwt.validateAndExtract(token));
        assertFalse(jwt.isPasswordOutdated(token, "hash-1"));
        assertTrue(jwt.isPasswordOutdated(token, "hash-2"));
    }

    @Test
    void tokenIssuedBeforeThisCheckExistedIsOutdated() {
        String old = Jwts.builder().setSubject("7").setExpiration(new Date(System.currentTimeMillis() + 60_000))
                .signWith(Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8))).compact();
        assertTrue(jwt.isPasswordOutdated(old, "hash-1"));
    }
}
