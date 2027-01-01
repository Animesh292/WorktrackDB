package com.myapp.worktrack_backend.registration.controller;

import com.myapp.worktrack_backend.registration.dto.AssignDeptHeadRequestDTO;
import com.myapp.worktrack_backend.registration.dto.CreateDepartmentRequestDTO;
import com.myapp.worktrack_backend.registration.dto.DepartmentResponseDTO;
import com.myapp.worktrack_backend.registration.dto.DepartmentStatusUpdateDTO;
import com.myapp.worktrack_backend.registration.dto.SaveDepartmentRequestDTO;
import org.springframework.http.HttpStatus;
import com.myapp.worktrack_backend.registration.service.DepartmentAdminService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/**
 * Admin-level department management endpoints.
 *
 * All endpoints require a valid JWT (authenticated).
 * Service layer enforces Super-Admin role for HOD assignment.
 *
 * PUT  /admin/workspaces/{workspaceId}/departments/{deptId}/head  — assign HOD
 * DELETE /admin/workspaces/{workspaceId}/departments/{deptId}/head — clear HOD
 */
@RestController
@RequestMapping("/admin/workspaces/{workspaceId}/departments")
public class DepartmentAdminController {

    private final DepartmentAdminService departmentAdminService;

    public DepartmentAdminController(DepartmentAdminService departmentAdminService) {
        this.departmentAdminService = departmentAdminService;
    }

    /** Everything here needs a Super-Admin. A department is never deleted, only made inactive. */
    @PostMapping
    public ResponseEntity<DepartmentResponseDTO> createDepartment(@PathVariable int workspaceId, @Valid @RequestBody CreateDepartmentRequestDTO request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(departmentAdminService.createDepartment(workspaceId, request));
    }

    @PutMapping("/{deptId}")
    public ResponseEntity<DepartmentResponseDTO> updateDepartment(@PathVariable int workspaceId, @PathVariable String deptId, @Valid @RequestBody SaveDepartmentRequestDTO request) {
        return ResponseEntity.ok(departmentAdminService.updateDepartment(workspaceId, deptId, request));
    }

    @PatchMapping("/{deptId}/status")
    public ResponseEntity<DepartmentResponseDTO> changeDepartmentStatus(@PathVariable int workspaceId, @PathVariable String deptId, @Valid @RequestBody DepartmentStatusUpdateDTO request) {
        return ResponseEntity.ok(departmentAdminService.changeStatus(workspaceId, deptId, request.newStatus()));
    }

    /**
     * Assign an eligible employee as Department Head (HOD).
     * Actor must be an active Super-Admin.
     * HOD candidate must be: Active, Admin role, in same workspace.
     */
    @PutMapping("/{deptId}/head")
    public ResponseEntity<DepartmentResponseDTO> assignDepartmentHead(
            @PathVariable int workspaceId,
            @PathVariable String deptId,
            @Valid @RequestBody AssignDeptHeadRequestDTO request) {
        DepartmentResponseDTO response = departmentAdminService
                .assignDepartmentHead(workspaceId, deptId, request.empId());
        return ResponseEntity.ok(response);
    }

    /**
     * Clear the Department Head from a department.
     * Actor must be an active Super-Admin.
     */
    @DeleteMapping("/{deptId}/head")
    public ResponseEntity<DepartmentResponseDTO> clearDepartmentHead(
            @PathVariable int workspaceId,
            @PathVariable String deptId) {
        DepartmentResponseDTO response = departmentAdminService
                .clearDepartmentHead(workspaceId, deptId);
        return ResponseEntity.ok(response);
    }
}
