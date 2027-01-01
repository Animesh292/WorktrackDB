package com.myapp.worktrack_backend.registration.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

public record CreateSprintRequestDTO(
        @NotBlank(message = "Sprint name is required")
        @Size(max = 100, message = "Sprint name must not exceed 100 characters")
        String name,

        @Size(max = 16000, message = "Sprint goal must not exceed 16000 characters")
        String goal,

        @NotNull(message = "Start date is required")
        LocalDate startDate,

        @NotNull(message = "End date is required")
        LocalDate endDate
) {}
