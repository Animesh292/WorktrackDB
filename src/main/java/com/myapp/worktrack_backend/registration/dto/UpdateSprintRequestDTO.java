package com.myapp.worktrack_backend.registration.dto;

import jakarta.validation.constraints.Size;

import java.time.LocalDate;

public record UpdateSprintRequestDTO(
        @Size(max = 100, message = "Sprint name must not exceed 100 characters")
        String name,

        @Size(max = 16000, message = "Sprint goal must not exceed 16000 characters")
        String goal,

        LocalDate startDate,

        LocalDate endDate
) {}
