package com.myapp.worktrack_backend.registration.dto;

import java.util.List;

/** A history entry with its project and the names behind the employee ids in it. */
public record AuditEntryDTO(
        ActivityLogResponseDTO entry,
        String projectKey,
        String projectName,
        List<ProjectPersonDTO> people
) {}
