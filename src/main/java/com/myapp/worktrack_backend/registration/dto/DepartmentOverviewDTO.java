package com.myapp.worktrack_backend.registration.dto;

import java.math.BigDecimal;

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
        long pendingReviews,
        String status,
        Integer capacity,
        BigDecimal budget,
        long restingProjects // unfinished projects that nobody can work on, because the department is inactive
) {}
