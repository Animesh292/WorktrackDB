package com.myapp.worktrack_backend.registration.dto;

import java.util.List;

/**
 * What the caller may do in a project, so that a client can hide what the server would refuse.
 * role is null for an Admin or Super-Admin who is not a member. readOnly means that nothing in the project can be
 * changed: it is closed or retired, or its department or workspace is inactive (departmentInactive).
 */
public record MyProjectPermissionsDTO(
        Long projectId,
        String role,
        List<String> permissions,
        boolean canManageOwners,
        boolean canChangeProjectStatus,
        boolean readOnly,
        boolean departmentInactive
) {}
