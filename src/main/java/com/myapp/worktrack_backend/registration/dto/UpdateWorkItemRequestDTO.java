package com.myapp.worktrack_backend.registration.dto;

import jakarta.validation.constraints.Pattern;
import java.util.Set;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

public record UpdateWorkItemRequestDTO(
        @Size(max = 255, message = "Title must not exceed 255 characters")
        String title,

        @Size(max = 16000, message = "Must not exceed 16000 characters")
        String description,

        String priority,

        @PositiveOrZero(message = "Estimation points must be zero or positive")
        Integer estimationPoints,

        Long parentId,

        @Size(max = 16000, message = "Must not exceed 16000 characters")
        String acceptanceCriteria,

        LocalDate startDate,

        LocalDate dueDate,

        /** Fields to empty, because null means "leave unchanged". */
        Set<@Pattern(regexp = "description|estimationPoints|parentId|acceptanceCriteria|startDate|dueDate",
                message = "Only description, estimationPoints, parentId, acceptanceCriteria, startDate and dueDate can be cleared") String> clear
) {
    public UpdateWorkItemRequestDTO(String title, String description, String priority, Integer estimationPoints, Long parentId,
                                    String acceptanceCriteria, LocalDate startDate, LocalDate dueDate) {
        this(title, description, priority, estimationPoints, parentId, acceptanceCriteria, startDate, dueDate, null);
    }
}
