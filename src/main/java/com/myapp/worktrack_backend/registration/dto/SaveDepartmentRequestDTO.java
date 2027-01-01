package com.myapp.worktrack_backend.registration.dto;

import jakarta.validation.constraints.*;

import java.math.BigDecimal;

/** The settings of a department. All of them are replaced, so a missing budget means that there is none. */
public record SaveDepartmentRequestDTO(
        @NotBlank(message = "Name must not be blank")
        @Size(max = 255, message = "Name must be 255 characters or less")
        String deptName,

        @NotNull(message = "Capacity is required")
        @Min(value = 1, message = "Capacity must be at least 1")
        @Max(value = 100000, message = "Capacity must be at most 100000")
        Integer capacity,

        @DecimalMin(value = "0", message = "Budget must not be negative")
        @Digits(integer = 10, fraction = 2, message = "Budget must have at most 10 digits and 2 decimals")
        BigDecimal budget
) {}
