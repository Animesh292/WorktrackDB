package com.myapp.worktrack_backend.registration.controller;

import com.myapp.worktrack_backend.registration.dto.*;
import com.myapp.worktrack_backend.registration.service.ApplicationStateService;
import com.myapp.worktrack_backend.registration.service.WorkspaceAdminService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** Everything here needs a Super-Admin, which the services check. */
@RestController
@RequestMapping("/admin/workspaces")
public class WorkspaceAdminController {
    private final WorkspaceAdminService workspaces;
    private final ApplicationStateService accounts;

    public WorkspaceAdminController(WorkspaceAdminService workspaces, ApplicationStateService accounts) {
        this.workspaces = workspaces;
        this.accounts = accounts;
    }

    @GetMapping
    public ResponseEntity<List<WorkspaceOverviewDTO>> getWorkspaces() {
        return ResponseEntity.ok(workspaces.getWorkspaces());
    }

    @PostMapping
    public ResponseEntity<WorkspaceOverviewDTO> createWorkspace(@Valid @RequestBody SaveWorkspaceRequestDTO request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(workspaces.createWorkspace(request));
    }

    @PutMapping("/{workspaceId}")
    public ResponseEntity<WorkspaceOverviewDTO> updateWorkspace(@PathVariable int workspaceId, @Valid @RequestBody SaveWorkspaceRequestDTO request) {
        return ResponseEntity.ok(workspaces.updateWorkspace(workspaceId, request));
    }

    @PatchMapping("/{workspaceId}/status")
    public ResponseEntity<WorkspaceOverviewDTO> changeWorkspaceStatus(@PathVariable int workspaceId, @Valid @RequestBody WorkspaceStatusUpdateDTO request) {
        return ResponseEntity.ok(workspaces.changeStatus(workspaceId, request.newStatus()));
    }

    /** Only while the workspace has no active Admin. Afterwards people register and are approved. */
    @PostMapping("/{workspaceId}/departments/{deptId}/first-admin")
    public ResponseEntity<EmployeeCreationDTO> addFirstAdmin(@PathVariable int workspaceId, @PathVariable String deptId, @Valid @RequestBody FirstAdminRequestDTO request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(accounts.addFirstAdmin(workspaceId, deptId, request));
    }
}
