package com.myapp.worktrack_backend.registration.controller;

import com.myapp.worktrack_backend.registration.dto.EmployeeListDTO;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.data.web.PageableDefault;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Page;
import com.myapp.worktrack_backend.registration.service.WorkItemScope;
import com.myapp.worktrack_backend.registration.service.WorkItemFilter;
import com.myapp.worktrack_backend.registration.dto.DepartmentOverviewDTO;
import com.myapp.worktrack_backend.registration.dto.ActiveSprintProgressDTO;
import com.myapp.worktrack_backend.registration.dto.EmployeeProgressDTO;
import com.myapp.worktrack_backend.registration.dto.ActivityLogResponseDTO;
import com.myapp.worktrack_backend.registration.dto.WorkItemResponseDTO;
import com.myapp.worktrack_backend.registration.dto.DepartmentDashboardDTO;
import com.myapp.worktrack_backend.registration.dto.ProjectMetricsDTO;
import com.myapp.worktrack_backend.registration.dto.StaffDashboardDTO;
import com.myapp.worktrack_backend.registration.dto.SuperAdminDashboardDTO;
import com.myapp.worktrack_backend.registration.service.DashboardService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST controller for Role-Scoped Dashboards and Analytics (Section 16).
 */
@RestController
public class DashboardController {

    private final DashboardService dashboardService;

    public DashboardController(DashboardService dashboardService) {
        this.dashboardService = dashboardService;
    }

    @GetMapping("/dashboards/super-admin")
    public ResponseEntity<SuperAdminDashboardDTO> getSuperAdminDashboard() {
        SuperAdminDashboardDTO response = dashboardService.getSuperAdminDashboard();
        return ResponseEntity.ok(response);
    }

    @GetMapping("/dashboards/department/{workspaceId}/{deptId}")
    public ResponseEntity<DepartmentDashboardDTO> getDepartmentDashboard(
            @PathVariable int workspaceId,
            @PathVariable String deptId) {
        DepartmentDashboardDTO response = dashboardService.getDepartmentDashboard(workspaceId, deptId);
        return ResponseEntity.ok(response);
    }

    @GetMapping("/dashboards/staff")
    public ResponseEntity<StaffDashboardDTO> getStaffDashboard() {
        StaffDashboardDTO response = dashboardService.getStaffDashboard();
        return ResponseEntity.ok(response);
    }

    @GetMapping("/dashboards/super-admin/departments")
    public ResponseEntity<Page<DepartmentOverviewDTO>> getDepartmentOverview(@PageableDefault(size = 50) Pageable pageable) {
        return ResponseEntity.ok(dashboardService.getDepartmentOverview(pageable));
    }

    @GetMapping("/dashboards/department/{workspaceId}/{deptId}/work-items")
    public ResponseEntity<Page<WorkItemResponseDTO>> getDepartmentWorkItems(
            @PathVariable int workspaceId, @PathVariable String deptId,
            @RequestParam(defaultValue = "false") boolean includeClosedProjects,
            @ModelAttribute WorkItemFilter filter,
            @PageableDefault(size = 20) Pageable pageable) {
        return ResponseEntity.ok(dashboardService.getDepartmentWorkItems(workspaceId, deptId, includeClosedProjects, filter, pageable));
    }

    /** People of all departments the caller looks after, or of one workspace or department. */
    @GetMapping("/dashboards/employees")
    public ResponseEntity<Page<EmployeeListDTO>> getEmployees(
            @RequestParam(required = false) Integer workspaceId, @RequestParam(required = false) String deptId, @RequestParam(required = false) String q,
            @PageableDefault(size = 20) Pageable pageable) {
        return ResponseEntity.ok(dashboardService.getEmployees(workspaceId, deptId, q, pageable));
    }

    @GetMapping("/dashboards/department/{workspaceId}/{deptId}/employees")
    public ResponseEntity<Page<EmployeeProgressDTO>> getDepartmentEmployees(
            @PathVariable int workspaceId, @PathVariable String deptId, @PageableDefault(size = 20) Pageable pageable) {
        return ResponseEntity.ok(dashboardService.getDepartmentEmployees(workspaceId, deptId, pageable));
    }

    @GetMapping("/dashboards/department/{workspaceId}/{deptId}/sprints")
    public ResponseEntity<Page<ActiveSprintProgressDTO>> getDepartmentSprints(
            @PathVariable int workspaceId, @PathVariable String deptId, @PageableDefault(size = 20) Pageable pageable) {
        return ResponseEntity.ok(dashboardService.getDepartmentSprints(workspaceId, deptId, pageable));
    }

    @GetMapping("/dashboards/department/{workspaceId}/{deptId}/activity")
    public ResponseEntity<Page<ActivityLogResponseDTO>> getDepartmentActivity(
            @PathVariable int workspaceId, @PathVariable String deptId, @PageableDefault(size = 30) Pageable pageable) {
        return ResponseEntity.ok(dashboardService.getDepartmentActivity(workspaceId, deptId, pageable));
    }

    @GetMapping("/dashboards/staff/work-items")
    public ResponseEntity<Page<WorkItemResponseDTO>> getMyWorkItems(
            @RequestParam(defaultValue = "ASSIGNED") WorkItemScope scope,
            @RequestParam(defaultValue = "false") boolean includeClosedProjects,
            @ModelAttribute WorkItemFilter filter,
            @PageableDefault(size = 20) Pageable pageable) {
        return ResponseEntity.ok(dashboardService.getMyWorkItems(scope, includeClosedProjects, filter, pageable));
    }

    @GetMapping("/dashboards/staff/activity")
    public ResponseEntity<Page<ActivityLogResponseDTO>> getMyActivity(@PageableDefault(size = 30) Pageable pageable) {
        return ResponseEntity.ok(dashboardService.getMyActivity(pageable));
    }

    @GetMapping("/projects/{projectId}/metrics")
    public ResponseEntity<ProjectMetricsDTO> getProjectMetrics(@PathVariable Long projectId) {
        ProjectMetricsDTO response = dashboardService.getProjectMetrics(projectId);
        return ResponseEntity.ok(response);
    }
}
