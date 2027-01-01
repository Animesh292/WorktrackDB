package com.myapp.worktrack_backend.registration.dto;

import java.util.List;

/** The signed-in employee. Super-Admins usually belong to no department. */
public record MyProfileDTO(String empId, String role, String firstName, String lastName, List<MyDepartmentDTO> departments) {
}
