package com.myapp.worktrack_backend.registration.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** The details of a workspace. All of them are replaced, so a missing one becomes empty. */
public record SaveWorkspaceRequestDTO(
        @NotBlank(message = "Name must not be blank")
        @Size(max = 255, message = "Name must be 255 characters or less")
        String workspaceName,
        @Size(max = 255, message = "City must be 255 characters or less")
        String city,
        @Size(max = 255, message = "State must be 255 characters or less")
        String state,
        @Size(max = 255, message = "Country must be 255 characters or less")
        String country,
        @Size(max = 255, message = "Address must be 255 characters or less")
        String address,
        @Size(max = 255, message = "Headquarters must be 255 characters or less")
        String headquartersName
) {}
