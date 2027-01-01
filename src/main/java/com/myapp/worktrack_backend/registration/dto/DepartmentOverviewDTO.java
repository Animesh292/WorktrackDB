package com.myapp.worktrack_backend.registration.dto;

/** One line of the Super-Admin overview. */
public record DepartmentOverviewDTO(
        int workspaceId,
        String workspaceName,
        String deptId,
        String deptName,
        String departmentHeadEmpId,
        String departmentHeadFirstName,
        String departmentHeadLastName,
        long employees,
        long openProjects,
        long activeSprints,
        long blockedItems,
        long overdueItems,
        long pendingReviews
) {}
