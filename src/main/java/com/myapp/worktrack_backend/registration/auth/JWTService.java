package com.myapp.worktrack_backend.registration.auth;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.SignatureAlgorithm;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.Key;
import java.security.MessageDigest;
import java.util.Base64;
import java.util.Date;

@Component
public class JWTService {
    @Value("${jwt.secret}")
    private String secret;

    private static final String PASSWORD_CLAIM = "pwf";
    private static final long EXPIRATION_MILLIS = 2 * 60 * 60 * 1000;

    private Key getSigningKey() {
        return Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
    }

    /** The token stays valid only while the employee keeps the password it was issued for. */
    public String generateToken(Long employeeId, String passwordHash) {
        Date now = new Date();
        Date expiry = new Date(now.getTime()+EXPIRATION_MILLIS);

        return Jwts.builder().setSubject(String.valueOf(employeeId)).claim(PASSWORD_CLAIM, passwordFingerprint(passwordHash)).setIssuedAt(now).setExpiration(expiry).signWith(getSigningKey(), SignatureAlgorithm.HS256).compact();
    }

    public String validateAndExtract(String token) {
        return Jwts.parserBuilder().setSigningKey(getSigningKey()).build().parseClaimsJws(token).getBody().getSubject();
    }

    /** True if the password changed after the token was issued, or the token predates this check. */
    public boolean isPasswordOutdated(String token, String currentPasswordHash) {
        String claim = Jwts.parserBuilder().setSigningKey(getSigningKey()).build().parseClaimsJws(token).getBody().get(PASSWORD_CLAIM, String.class);
        return claim == null || !MessageDigest.isEqual(
                claim.getBytes(StandardCharsets.UTF_8), passwordFingerprint(currentPasswordHash).getBytes(StandardCharsets.UTF_8));
    }

    /** Keyed, so the token reveals nothing about the stored hash. BCrypt salts make every stored hash unique. */
    private String passwordFingerprint(String passwordHash) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            byte[] digest = mac.doFinal(("password-fingerprint:" + passwordHash).getBytes(StandardCharsets.UTF_8));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(digest);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }
}
