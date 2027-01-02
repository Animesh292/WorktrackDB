package com.myapp.worktrack_backend.registration.dto;

/** A workspace with its details and what belongs to it. */
public record WorkspaceOverviewDTO(
        int workspaceId,
        String workspaceName,
        String city,
        String state,
        String country,
        String address,
        String headquartersName,
        String status,
        long departments,
        long activeAdmins, // without one, no department can get a head
        long employees,
        long unfinishedProjects // drafts and active ones, also while they rest
) {}
