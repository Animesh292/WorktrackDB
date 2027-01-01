package com.myapp.worktrack_backend.registration.dto;

import java.time.LocalDate;

/**
 * One project in an overview. The lead is the longest-serving active OWNER. Cancelled items are in no figure.
 * health is null unless the project is ACTIVE in an active department. myRole is null for somebody who is not a member.
 */
public record ProjectHealthDTO(
        Long projectId,
        String projectKey,
        String name,
        String status,
        String health,
        int workspaceId,
        String workspaceName,
        String deptId,
        String deptName,
        String leadEmpId,
        String leadFirstName,
        String leadLastName,
        long members,
        long totalItems,
        long completedItems,
        long blockedItems,
        long overdueItems,
        LocalDate startDate,
        LocalDate targetEndDate,
        String myRole
) {}
