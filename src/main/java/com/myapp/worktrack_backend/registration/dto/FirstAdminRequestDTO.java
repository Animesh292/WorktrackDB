package com.myapp.worktrack_backend.registration.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record FirstAdminRequestDTO(
        @NotBlank(message = "First name is required") @Size(max = 255, message = "First name must be 255 characters or less")
        String firstName,
        @NotBlank(message = "Last name is required") @Size(max = 255, message = "Last name must be 255 characters or less")
        String lastName,
        @NotBlank(message = "Work email is required") @Email(message = "Work email must be a valid address") @Size(max = 255, message = "Work email must be 255 characters or less")
        String workEmail
) {}
