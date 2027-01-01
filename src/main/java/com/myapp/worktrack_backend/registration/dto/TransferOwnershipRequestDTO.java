package com.myapp.worktrack_backend.registration.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public record TransferOwnershipRequestDTO(
        @NotBlank(message = "New owner (newOwnerEmpId) is required")
        String newOwnerEmpId,

        /** Left out: the caller, who must then be an OWNER. */
        String currentOwnerEmpId,

        /** Left out: MANAGER. */
        @Pattern(regexp = "^(MANAGER|CONTRIBUTOR|VIEWER)$", message = "Previous owner's role must be one of: MANAGER, CONTRIBUTOR, VIEWER")
        String previousOwnerRole
) {}
