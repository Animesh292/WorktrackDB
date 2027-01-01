package com.myapp.worktrack_backend.registration.dto;

/** Work of one employee in the projects of a department. Closed projects count only for completed items. */
public record EmployeeProgressDTO(
        String empId,
        String firstName,
        String lastName,
        String role,
        String employeeStatus,
        long openItems,
        long inReviewItems,
        long blockedItems,
        long overdueItems,
        long completedItems
) {}
