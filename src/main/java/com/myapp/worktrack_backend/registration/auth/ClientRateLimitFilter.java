package com.myapp.worktrack_backend.registration.auth;

import com.myapp.worktrack_backend.registration.exceptionhandler.TooManyLoginAttemptsException;
import com.myapp.worktrack_backend.registration.service.LoginAttemptLimiter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.net.InetAddress;
import java.time.Clock;
import java.time.Duration;
import java.util.Arrays;
import java.util.HexFormat;

/**
 * Limits login and registration requests per client address, so that one password cannot be tried on many accounts
 * and the public registration form cannot be flooded. Every request counts, also a successful one, because many
 * people can share the address of an office. Counts are in memory, see {@link LoginAttemptLimiter}.
 *
 * The address is the one the server sees. Behind a reverse proxy set WORKTRACK_FORWARD_HEADERS_STRATEGY, otherwise all
 * clients count as one.
 */
@Component
public class ClientRateLimitFilter extends OncePerRequestFilter {
    private final LoginAttemptLimiter logins;
    private final LoginAttemptLimiter registrations;

    @Autowired
    public ClientRateLimitFilter(@Value("${worktrack.client-limit.logins:100}") int maxLogins,
                                 @Value("${worktrack.client-limit.login-window:PT15M}") Duration loginWindow,
                                 @Value("${worktrack.client-limit.registrations:20}") int maxRegistrations,
                                 @Value("${worktrack.client-limit.registration-window:PT1H}") Duration registrationWindow) {
        this.logins = new LoginAttemptLimiter(maxLogins, loginWindow, Clock.systemUTC());
        this.registrations = new LoginAttemptLimiter(maxRegistrations, registrationWindow, Clock.systemUTC());
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain) throws ServletException, IOException {
        LoginAttemptLimiter limiter = !"POST".equals(request.getMethod()) ? null : switch (request.getServletPath()) {
            case "/login" -> logins;
            case "/register" -> registrations;
            default -> null;
        };
        if (limiter != null) {
            try {
                limiter.registerAttempt(client(request.getRemoteAddr()));
            } catch (TooManyLoginAttemptsException e) {
                response.setHeader(HttpHeaders.RETRY_AFTER, String.valueOf(e.getRetryAfterSeconds()));
                SecurityErrorWriter.write(request, response, HttpStatus.TOO_MANY_REQUESTS, "TOO_MANY_REQUESTS", "Too many requests from this address. Please try again later.");
                return;
            }
        }
        chain.doFilter(request, response);
    }

    /** An IPv6 client usually controls a whole /64 network, so that network counts as one client. */
    static String client(String address) throws IOException {
        if (address.indexOf(':') < 0) {
            return address;
        }
        byte[] bytes = InetAddress.getByName(address).getAddress(); // a literal address, so no name lookup happens
        return HexFormat.of().formatHex(bytes.length == 16 ? Arrays.copyOf(bytes, 8) : bytes);
    }
}
