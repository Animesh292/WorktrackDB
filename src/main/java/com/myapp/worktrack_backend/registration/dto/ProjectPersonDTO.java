package com.myapp.worktrack_backend.registration.dto;

/** The name behind an employee id. Both names are null for an account without a registration, such as the first Super-Admin. */
public record ProjectPersonDTO(
        String empId,
        String firstName,
        String lastName
) {}
