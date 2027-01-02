package com.myapp.worktrack_backend.registration.dto;

/** Whether a project key is free in a department. The suggestion is the key itself, or the next similar one that is free. */
public record ProjectKeyCheckDTO(
        String projectKey,
        boolean available,
        String suggestion
) {}
