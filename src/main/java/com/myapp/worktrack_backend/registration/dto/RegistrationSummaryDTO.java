package com.myapp.worktrack_backend.registration.dto;

import com.myapp.worktrack_backend.registration.entity.Registration;

/** What an approver needs to decide. Birth date and gender are left out on purpose. */
public record RegistrationSummaryDTO(
        String registrationUUID,
        String firstName,
        String lastName,
        String workEmail,
        String phoneNumber,
        Integer workspaceId,
        String departmentId,
        float experience,
        String status
) {
    public static RegistrationSummaryDTO fromEntity(Registration r) {
        return new RegistrationSummaryDTO(r.getRegistrationUUID(), r.getFirstName(), r.getLastName(), r.getWorkEmail(),
                r.getPhnNum(), r.getWorkspaceId(), r.getDepartmentId(), r.getExperience(), r.getApplicationStatus());
    }
}
