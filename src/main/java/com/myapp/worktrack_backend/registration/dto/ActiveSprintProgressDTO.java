package com.myapp.worktrack_backend.registration.dto;

import java.time.LocalDate;

/** Cancelled items count only in totalItems. */
public record ActiveSprintProgressDTO(
        Long sprintId,
        String sprintName,
        LocalDate endDate,
        Long projectId,
        String projectKey,
        String projectName,
        long totalItems,
        long completedItems,
        long cancelledItems,
        long blockedItems,
        long totalPoints,
        long completedPoints
) {}
