package com.myapp.worktrack_backend.registration.dto;

import java.util.List;

/** A history entry with its project or department, the names behind the employee ids in it, and its rollback. */
public record AuditEntryDTO(
        ActivityLogResponseDTO entry,
        String projectKey,
        String projectName,
        Integer workspaceId,
        String deptId,
        String deptName,
        String ipAddress, // only for an Admin or Super-Admin
        Long rollbackOf,
        RollbackDTO rollback,
        List<ProjectPersonDTO> people
) {}
