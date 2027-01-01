package com.myapp.worktrack_backend.registration.dto;

import lombok.Data;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

@Data
public class ApprovalRequestDTO {
    @NotBlank @Pattern(regexp = "Staff|Admin|Super-Admin", message = "Role must be one of: Staff, Admin, Super-Admin")
    private String role;
    @NotBlank @Size(max = 5) private String departmentId;
    @Positive private int workspaceId;
}
