package com.myapp.worktrack_backend.registration.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

public record DepartmentStatusUpdateDTO(
        @NotNull(message = "New status is required")
        @Pattern(regexp = "Active|Inactive", message = "Status must be Active or Inactive")
        String newStatus
) {}
