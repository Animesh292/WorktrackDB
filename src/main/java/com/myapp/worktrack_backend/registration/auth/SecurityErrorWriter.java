package com.myapp.worktrack_backend.registration.auth;

import com.myapp.worktrack_backend.registration.exceptionhandler.ApiError;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Map;

/** Writes the standard ApiError body for requests rejected by the security filters, before any controller runs. */
public final class SecurityErrorWriter {
    private static final JsonMapper MAPPER = JsonMapper.builder().build();

    private SecurityErrorWriter() {
    }

    public static void write(HttpServletRequest request, HttpServletResponse response, HttpStatus status, String code, String message) throws IOException {
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.getWriter().write(MAPPER.writeValueAsString(
                new ApiError(Instant.now(), status.value(), code, message, request.getRequestURI(), Map.of())));
    }
}
