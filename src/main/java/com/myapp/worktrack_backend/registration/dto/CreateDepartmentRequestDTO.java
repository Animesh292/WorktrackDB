package com.myapp.worktrack_backend.registration.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

public record CreateDepartmentRequestDTO(
        @NotNull(message = "Department code is required")
        @Pattern(regexp = "[A-Z0-9]{1,5}", message = "Department code must be 1 to 5 capital letters or digits")
        String deptId,

        @NotNull(message = "Settings are required")
        @Valid
        SaveDepartmentRequestDTO settings
) {}
