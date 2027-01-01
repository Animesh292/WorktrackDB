package com.myapp.worktrack_backend.registration.dto;

/** The only place where a temporary password appears after a reset. Only its hash is stored. */
public record TemporaryPasswordDTO(
        String empId,
        String workEmail,
        String temporaryPassword
) {
    /** Keeps the password out of logs. */
    @Override
    public String toString() {
        return "TemporaryPasswordDTO[empId=" + empId + "]";
    }
}
