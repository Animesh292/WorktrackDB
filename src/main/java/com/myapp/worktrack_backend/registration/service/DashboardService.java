package com.myapp.worktrack_backend.registration.service;

import java.util.ArrayList;
import java.util.Locale;
import java.util.Set;
import com.myapp.worktrack_backend.registration.repository.ActivityLogRepo;
import com.myapp.worktrack_backend.registration.repository.DashboardRepo;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.domain.Sort;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Page;
import com.myapp.worktrack_backend.registration.auth.AuthenticatedEmployeeDetails;
import com.myapp.worktrack_backend.registration.dto.*;
import com.myapp.worktrack_backend.registration.entity.*;
import com.myapp.worktrack_backend.registration.exceptionhandler.DepartmentNotFoundException;
import com.myapp.worktrack_backend.registration.exceptionhandler.ProjectNotFoundException;
import com.myapp.worktrack_backend.registration.repository.*;
import com.myapp.worktrack_backend.registration.repository.projection.AssigneeCountProjection;
import com.myapp.worktrack_backend.registration.repository.projection.StatusCountProjection;
import com.myapp.worktrack_backend.registration.repository.projection.TypeCountProjection;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Service for Scoped Executive and Personal Dashboards & Analytics (Section 16).
 * Uses DB-level aggregations and projections (no table scans in application memory).
 */
@Service
@Transactional(readOnly = true)
public class DashboardService {

    private static final List<WorkItemStatus> FINISHED_STATUSES = List.of(
            WorkItemStatus.COMPLETED,
            WorkItemStatus.CANCELLED
    );

    private final ProjectRepo projectRepo;
    private final WorkItemRepo workItemRepo;
    private final SprintRepo sprintRepo;
    private final EmployeeRepo employeeRepo;
    private final WorkspaceRepo workspaceRepo;
    private final DepartmentRepo departmentRepo;
    private final EmployeeWorkspaceRepo employeeWorkspaceRepo;
    private final ProjectMemberRepo projectMemberRepo;
    private final DashboardRepo dashboardRepo;
    private final ActivityLogRepo activityLogRepo;
    private final ProjectPermissionService projectPermissionService;
    private final AuthenticatedEmployeeDetails authEmpDetails;

    public DashboardService(ProjectRepo projectRepo,
                            WorkItemRepo workItemRepo,
                            SprintRepo sprintRepo,
                            EmployeeRepo employeeRepo,
                            WorkspaceRepo workspaceRepo,
                            DepartmentRepo departmentRepo,
                            EmployeeWorkspaceRepo employeeWorkspaceRepo,
                            ProjectMemberRepo projectMemberRepo,
                            DashboardRepo dashboardRepo,
                            ActivityLogRepo activityLogRepo,
                            ProjectPermissionService projectPermissionService,
                            AuthenticatedEmployeeDetails authEmpDetails) {
        this.projectRepo = projectRepo;
        this.workItemRepo = workItemRepo;
        this.sprintRepo = sprintRepo;
        this.employeeRepo = employeeRepo;
        this.workspaceRepo = workspaceRepo;
        this.departmentRepo = departmentRepo;
        this.employeeWorkspaceRepo = employeeWorkspaceRepo;
        this.projectMemberRepo = projectMemberRepo;
        this.dashboardRepo = dashboardRepo;
        this.activityLogRepo = activityLogRepo;
        this.projectPermissionService = projectPermissionService;
        this.authEmpDetails = authEmpDetails;
    }

    public SuperAdminDashboardDTO getSuperAdminDashboard() {
        Employee actor = authEmpDetails.getAuthEmployeeDetails();
        assertSuperAdmin(actor);

        long totalWorkspaces = workspaceRepo.count();
        long totalDepartments = departmentRepo.count();
        long totalEmployees = employeeRepo.count();
        Map<String, Long> employeesByStatus = toMap(employeeRepo.countAllGroupedByEmployeeStatus());

        long totalProjects = projectRepo.count();
        Map<String, Long> projectsByStatus = toMap(projectRepo.countAllGroupedByStatus());

        long activeSprints = sprintRepo.countByState(SprintState.ACTIVE);
        long plannedSprints = sprintRepo.countByState(SprintState.PLANNED);
        long blockedItems = workItemRepo.countByStatus(WorkItemStatus.BLOCKED);
        long overdueItems = workItemRepo.countByDueDateBeforeAndStatusNotIn(LocalDate.now(), FINISHED_STATUSES);

        return new SuperAdminDashboardDTO(
                totalWorkspaces,
                totalDepartments,
                totalEmployees,
                employeesByStatus,
                totalProjects,
                projectsByStatus,
                activeSprints,
                plannedSprints,
                blockedItems,
                overdueItems,
                workItemRepo.countByStatus(WorkItemStatus.IN_REVIEW)
        );
    }

    public DepartmentDashboardDTO getDepartmentDashboard(int workspaceId, String deptId) {
        Employee actor = authEmpDetails.getAuthEmployeeDetails();

        Department dept = assertDepartmentAccess(actor, workspaceId, deptId);

        String hodEmpId = dept.getDepartmentHead() != null ? dept.getDepartmentHead().getEmpId() : null;
        long totalEmployeesInDept = employeeWorkspaceRepo.countWorkDeptEmployees(deptId, workspaceId);
        long totalProjects = projectRepo.countByWorkspaceWIdAndDeptId(workspaceId, deptId);

        Map<String, Long> projectsByStatus = toMap(projectRepo.countByDeptGroupedByStatus(workspaceId, deptId));
        Map<String, Long> workItemsByStatus = toMap(workItemRepo.countByDepartmentGroupedByStatus(workspaceId, deptId));

        Map<String, Long> workload = new HashMap<>();
        for (AssigneeCountProjection p : workItemRepo.countWorkloadByDepartment(workspaceId, deptId)) {
            if (p.getAssigneeEmpId() != null) {
                workload.put(p.getAssigneeEmpId(), p.getCount());
            }
        }

        long activeSprints = sprintRepo.countByProjectWorkspaceWIdAndProjectDeptIdAndState(workspaceId, deptId, SprintState.ACTIVE);
        long blockedItems = workItemRepo.countByProjectWorkspaceWIdAndProjectDeptIdAndStatus(workspaceId, deptId, WorkItemStatus.BLOCKED);
        long overdueItems = workItemRepo.countByProjectWorkspaceWIdAndProjectDeptIdAndDueDateBeforeAndStatusNotIn(
                workspaceId, deptId, LocalDate.now(), FINISHED_STATUSES);

        return new DepartmentDashboardDTO(
                workspaceId,
                deptId,
                dept.getDeptName(),
                hodEmpId,
                totalEmployeesInDept,
                totalProjects,
                projectsByStatus,
                workItemsByStatus,
                workload,
                activeSprints,
                blockedItems,
                overdueItems,
                workItemRepo.countByProjectWorkspaceWIdAndProjectDeptIdAndStatus(workspaceId, deptId, WorkItemStatus.IN_REVIEW)
        );
    }

    public StaffDashboardDTO getStaffDashboard() {
        Employee actor = authEmpDetails.getAuthEmployeeDetails();

        long myProjects = projectMemberRepo.countByEmployeeEmployeeIdAndStatus(actor.getEmployeeId(), "ACTIVE");
        Map<String, Long> myItemsByStatus = toMap(workItemRepo.countByAssigneeGroupedByStatus(actor.getEmpId()));

        long myAssignedItems = myItemsByStatus.values().stream().mapToLong(Long::longValue).sum();
        long myReportedItems = workItemRepo.countByReporterEmpId(actor.getEmpId());
        long myBlockedItems = workItemRepo.countByAssigneeEmpIdAndStatus(actor.getEmpId(), WorkItemStatus.BLOCKED);
        long myOverdueItems = workItemRepo.countByAssigneeEmpIdAndDueDateBeforeAndStatusNotIn(
                actor.getEmpId(), LocalDate.now(), FINISHED_STATUSES);

        // Current sprint items assigned to me in active sprints on projects where I am an active member
        long myActiveSprintItems = workItemRepo.countActiveSprintItemsForStaff(actor.getEmpId(), actor.getEmployeeId());

        return new StaffDashboardDTO(
                actor.getEmpId(),
                myProjects,
                myAssignedItems,
                myItemsByStatus,
                myReportedItems,
                myActiveSprintItems,
                myBlockedItems,
                myOverdueItems,
                workItemRepo.count((w, query, cb) -> cb.and(cb.equal(w.get("status"), WorkItemStatus.IN_REVIEW),
                        ProjectScope.reviewableBy(actor).openOnly().contains(w.get("project").get("projectId"), query, cb)))
        );
    }

    public ProjectMetricsDTO getProjectMetrics(Long projectId) {
        Employee actor = authEmpDetails.getAuthEmployeeDetails();
        Project project = projectRepo.findById(projectId)
                .orElseThrow(() -> new ProjectNotFoundException("Project not found with id: " + projectId));

        projectPermissionService.assertPermission(actor, project, ProjectPermission.VIEW_PROJECT);

        Map<String, Long> itemsByStatus = toMap(workItemRepo.countByProjectGroupedByStatus(projectId));
        Map<String, Long> itemsByType = toTypeMap(workItemRepo.countByProjectGroupedByType(projectId));

        long totalItems = itemsByStatus.values().stream().mapToLong(Long::longValue).sum();
        long totalPoints = workItemRepo.sumEstimationPointsByProjectId(projectId);
        long completedPoints = workItemRepo.sumCompletedEstimationPointsByProjectId(projectId);
        double completionRate = totalPoints > 0 ? ((double) completedPoints / totalPoints) * 100.0 : 0.0;

        Optional<Sprint> activeSprintOpt = sprintRepo.findByProjectProjectIdAndState(projectId, SprintState.ACTIVE);
        Long activeSprintId = activeSprintOpt.map(Sprint::getId).orElse(null);
        String activeSprintName = activeSprintOpt.map(Sprint::getName).orElse(null);

        return new ProjectMetricsDTO(
                projectId,
                project.getProjectKey(),
                project.getName(),
                project.getStatus(),
                totalItems,
                itemsByStatus,
                itemsByType,
                totalPoints,
                completedPoints,
                Math.round(completionRate * 10.0) / 10.0,
                activeSprintId,
                activeSprintName
        );
    }

    // ── Lists behind the figures, filtered and paged by the database ──────────

    public Page<WorkItemResponseDTO> getMyWorkItems(WorkItemScope scope, boolean includeClosedProjects, WorkItemFilter filter, Pageable pageable) {
        Employee actor = authEmpDetails.getAuthEmployeeDetails();
        Specification<WorkItem> mine = switch (scope) {
            case ASSIGNED -> (w, query, cb) -> cb.equal(w.get("assignee").get("employeeId"), actor.getEmployeeId());
            case REPORTED -> (w, query, cb) -> cb.equal(w.get("reporterEmpId"), actor.getEmpId());
            case ALL -> (w, query, cb) -> cb.conjunction();
            case REVIEW -> (w, query, cb) -> cb.equal(w.get("status"), WorkItemStatus.IN_REVIEW);
        };
        ProjectScope projects = scope == WorkItemScope.REVIEW ? ProjectScope.reviewableBy(actor) : ProjectScope.visibleTo(actor);
        return workItems(projects, includeClosedProjects, mine.and(filter.toSpecification()), pageable);
    }

    public Page<ActivityLogResponseDTO> getMyActivity(Pageable pageable) {
        return activity(ProjectScope.visibleTo(authEmpDetails.getAuthEmployeeDetails()), pageable);
    }

    public Page<WorkItemResponseDTO> getDepartmentWorkItems(int workspaceId, String deptId, boolean includeClosedProjects, WorkItemFilter filter, Pageable pageable) {
        assertDepartmentAccess(authEmpDetails.getAuthEmployeeDetails(), workspaceId, deptId);
        return workItems(ProjectScope.department(workspaceId, deptId), includeClosedProjects, filter.toSpecification(), pageable);
    }

    public Page<ActivityLogResponseDTO> getDepartmentActivity(int workspaceId, String deptId, Pageable pageable) {
        assertDepartmentAccess(authEmpDetails.getAuthEmployeeDetails(), workspaceId, deptId);
        return activity(ProjectScope.department(workspaceId, deptId), pageable);
    }

    public Page<EmployeeProgressDTO> getDepartmentEmployees(int workspaceId, String deptId, Pageable pageable) {
        assertDepartmentAccess(authEmpDetails.getAuthEmployeeDetails(), workspaceId, deptId);
        return dashboardRepo.employeeProgress(workspaceId, deptId, LocalDate.now(), unsorted(pageable));
    }

    /** A Super-Admin finds everybody, also those who belong to no department. An Admin finds the people of the departments they look after. */
    @Transactional(readOnly = true)
    public Page<EmployeeListDTO> getEmployees(Integer workspaceId, String deptId, String q, Pageable pageable) {
        Employee actor = authEmpDetails.getAuthEmployeeDetails();
        boolean everywhere = "Super-Admin".equalsIgnoreCase(actor.getRole());
        if (!everywhere && !"Admin".equalsIgnoreCase(actor.getRole())) {
            throw new AccessDeniedException("Only administrators can list employees");
        }
        String department = deptId == null || deptId.isBlank() ? null : deptId;
        if (department != null && workspaceId == null) {
            throw new IllegalArgumentException("deptId needs a workspaceId, because departments of different workspaces can have the same id");
        }
        String text = q == null || q.isBlank() ? null : q.trim().toLowerCase(Locale.ROOT);
        Page<EmployeeProgressDTO> page = dashboardRepo.people(workspaceId, department, everywhere ? null : actor.getEmpId(), text, LocalDate.now(), unsorted(pageable));
        if (page.isEmpty()) {
            return page.map(e -> EmployeeListDTO.of(e, List.of()));
        }
        Set<MyDepartmentDTO> visible = everywhere ? null : Set.copyOf(employeeWorkspaceRepo.findDepartmentsOf(actor.getEmpId()));
        Map<String, List<MyDepartmentDTO>> departments = new HashMap<>();
        for (EmployeeWorkspaceRepo.Assignment a : employeeWorkspaceRepo.findDepartmentsOfAll(page.map(EmployeeProgressDTO::empId).getContent())) {
            MyDepartmentDTO d = new MyDepartmentDTO(a.getWorkspaceId(), a.getWorkspaceName(), a.getDeptId(), a.getDeptName());
            if (everywhere || visible.contains(d)) {
                departments.computeIfAbsent(a.getEmpId(), id -> new ArrayList<>()).add(d);
            }
        }
        return page.map(e -> EmployeeListDTO.of(e, departments.getOrDefault(e.empId(), List.of())));
    }

    public Page<ActiveSprintProgressDTO> getDepartmentSprints(int workspaceId, String deptId, Pageable pageable) {
        assertDepartmentAccess(authEmpDetails.getAuthEmployeeDetails(), workspaceId, deptId);
        return dashboardRepo.activeSprints(workspaceId, deptId, unsorted(pageable));
    }

    public Page<DepartmentOverviewDTO> getDepartmentOverview(Pageable pageable) {
        assertSuperAdmin(authEmpDetails.getAuthEmployeeDetails());
        return dashboardRepo.departments(LocalDate.now(), unsorted(pageable));
    }

    private Page<WorkItemResponseDTO> workItems(ProjectScope projects, boolean includeClosedProjects, Specification<WorkItem> which, Pageable pageable) {
        ProjectScope scope = includeClosedProjects ? projects : projects.openOnly();
        Specification<WorkItem> inScope = (w, query, cb) -> scope.contains(w.get("project").get("projectId"), query, cb);
        return workItemRepo.findAll(inScope.and(which), pageable).map(WorkItemResponseDTO::fromEntity);
    }

    private Page<ActivityLogResponseDTO> activity(ProjectScope projects, Pageable pageable) {
        Specification<ActivityLog> inScope = (log, query, cb) -> projects.contains(log.get("projectId"), query, cb);
        return activityLogRepo.findAll(inScope, PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(), Sort.by("id").descending()))
                .map(ActivityLogResponseDTO::fromEntity);
    }

    /** These overviews have a fixed order. */
    private static Pageable unsorted(Pageable pageable) {
        return PageRequest.of(pageable.getPageNumber(), pageable.getPageSize());
    }

    private static void assertSuperAdmin(Employee actor) {
        if (!"Super-Admin".equalsIgnoreCase(actor.getRole())) {
            throw new AccessDeniedException("Only Super-Admin can access the global executive dashboard");
        }
    }

    private Department assertDepartmentAccess(Employee actor, int workspaceId, String deptId) {
        if ("Super-Admin".equalsIgnoreCase(actor.getRole())) {
            // Super-Admin has global bypass
        } else if ("Admin".equalsIgnoreCase(actor.getRole())) {
            boolean inScope = employeeWorkspaceRepo.isAssignedToWorkspaceAndDepartment(actor.getEmpId(), workspaceId, deptId) > 0;
            if (!inScope) {
                throw new AccessDeniedException("Admin is not assigned to workspace " + workspaceId + " and department " + deptId);
            }
        } else {
            throw new AccessDeniedException("Staff members cannot access departmental executive dashboards");
        }

        DepartmentWorkspace dw = new DepartmentWorkspace();
        dw.setWId(workspaceId);
        dw.setDeptId(deptId);
        return departmentRepo.findById(dw)
                .orElseThrow(() -> new DepartmentNotFoundException("Department not found: " + deptId + " in workspace " + workspaceId));
    }

    private Map<String, Long> toMap(List<StatusCountProjection> projections) {
        Map<String, Long> map = new HashMap<>();
        if (projections != null) {
            for (StatusCountProjection p : projections) {
                if (p.getStatus() != null) {
                    map.put(p.getStatus().toString(), p.getCount());
                }
            }
        }
        return map;
    }

    private Map<String, Long> toTypeMap(List<TypeCountProjection> projections) {
        Map<String, Long> map = new HashMap<>();
        if (projections != null) {
            for (TypeCountProjection p : projections) {
                if (p.getType() != null) {
                    map.put(p.getType().toString(), p.getCount());
                }
            }
        }
        return map;
    }
}
