package com.myapp.worktrack_backend.registration.dto;

import java.util.List;

/** One employee in the list of people, with the departments the reader may see. A Super-Admin usually belongs to none. */
public record EmployeeListDTO(
        String empId,
        String firstName,
        String lastName,
        String role,
        String employeeStatus,
        long openItems,
        long inReviewItems,
        long blockedItems,
        long overdueItems,
        long completedItems,
        List<MyDepartmentDTO> departments
) {
    public static EmployeeListDTO of(EmployeeProgressDTO e, List<MyDepartmentDTO> departments) {
        return new EmployeeListDTO(e.empId(), e.firstName(), e.lastName(), e.role(), e.employeeStatus(), e.openItems(), e.inReviewItems(),
                e.blockedItems(), e.overdueItems(), e.completedItems(), departments);
    }
}
