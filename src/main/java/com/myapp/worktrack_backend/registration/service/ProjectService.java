package com.myapp.worktrack_backend.registration.service;

import org.springframework.transaction.annotation.Isolation;
import java.time.LocalDate;
import com.myapp.worktrack_backend.registration.exceptionhandler.ActiveSprintBlocksClosingException;
import com.myapp.worktrack_backend.registration.entity.ProjectPermission;
import com.myapp.worktrack_backend.registration.entity.SprintState;
import com.myapp.worktrack_backend.registration.repository.SprintRepo;
import com.myapp.worktrack_backend.registration.dto.MyProjectResponseDTO;
import com.myapp.worktrack_backend.registration.event.Changes;
import com.myapp.worktrack_backend.registration.auth.AuthenticatedEmployeeDetails;
import com.myapp.worktrack_backend.registration.dto.*;
import com.myapp.worktrack_backend.registration.entity.*;
import com.myapp.worktrack_backend.registration.exceptionhandler.*;
import com.myapp.worktrack_backend.registration.repository.*;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Service for Project CRUD and lifecycle management.
 *
 * Authorization rules:
 *   CREATE:  Super-Admin (any workspace) OR Admin assigned to target workspace+dept
 *   READ and UPDATE of one project: ProjectPermissionService, as for everything inside a project
 *   STATUS:  Super-Admin OR Admin in same dept scope (transitions validated)
 *
 * Valid status transitions:
 *   DRAFT    → ACTIVE, CANCELLED
 *   ACTIVE   → COMPLETED, CANCELLED, RETIRED
 *   RETIRED  → ACTIVE (restored), CANCELLED
 *   COMPLETED / CANCELLED → (terminal — no further transitions)
 */
@Service
public class ProjectService {

    // Valid status transitions: key = current status, value = allowed next statuses
    private static final Map<String, Set<String>> ALLOWED_TRANSITIONS = Map.of(
            "DRAFT",     Set.of("ACTIVE", "CANCELLED"),
            "ACTIVE",    Set.of("COMPLETED", "CANCELLED", "RETIRED"),
            "RETIRED",   Set.of("ACTIVE", "CANCELLED"),
            "COMPLETED", Set.of(),
            "CANCELLED", Set.of()
    );

    private final ProjectRepo projectRepo;
    private final WorkspaceRepo workspaceRepo;
    private final DepartmentRepo departmentRepo;
    private final EmployeeWorkspaceRepo employeeWorkspaceRepo;
    private final AuthenticatedEmployeeDetails authEmpDetails;
    private final ProjectMemberRepo projectMemberRepo;
    private final SprintRepo sprintRepo;
    private final ProjectPermissionService projectPermissionService;
    private final ProjectActivity activity;

    public ProjectService(ProjectRepo projectRepo,
                          WorkspaceRepo workspaceRepo,
                          DepartmentRepo departmentRepo,
                          EmployeeWorkspaceRepo employeeWorkspaceRepo,
                          AuthenticatedEmployeeDetails authEmpDetails,
                          ProjectMemberRepo projectMemberRepo,
                          SprintRepo sprintRepo,
                          ProjectPermissionService projectPermissionService,
                          ProjectActivity activity) {
        this.projectRepo = projectRepo;
        this.workspaceRepo = workspaceRepo;
        this.departmentRepo = departmentRepo;
        this.employeeWorkspaceRepo = employeeWorkspaceRepo;
        this.authEmpDetails = authEmpDetails;
        this.projectMemberRepo = projectMemberRepo;
        this.sprintRepo = sprintRepo;
        this.projectPermissionService = projectPermissionService;
        this.activity = activity;
    }

    // ── CREATE ────────────────────────────────────────────────────────────────

    @Transactional
    public ProjectResponseDTO createProject(CreateProjectRequestDTO request) {
        Employee actor = authEmpDetails.getAuthEmployeeDetails();

        // Resolve and validate workspace
        Workspace workspace = workspaceRepo.findById(request.workspaceId())
                .orElseThrow(() -> new WorkspaceNotFound("Workspace not found: " + request.workspaceId()));
        if (!"Active".equalsIgnoreCase(workspace.getStatus())) {
            throw new WorkspaceIsInactiveException("Workspace is inactive");
        }

        // Resolve and validate department
        DepartmentWorkspace dw = new DepartmentWorkspace();
        dw.setWId(request.workspaceId());
        dw.setDeptId(request.deptId());
        Department department = departmentRepo.findById(dw)
                .orElseThrow(() -> new DepartmentNotFoundException(
                        "Department not found: " + request.deptId() + " in workspace " + request.workspaceId()));
        if (!"Active".equalsIgnoreCase(department.getStatus())) {
            throw new DepartmentIsInactiveException("Department is inactive");
        }

        // Authorization: Super-Admin unrestricted; Admin must be in same workspace+dept
        authorizeProjectWrite(actor, request.workspaceId(), request.deptId());

        validateDates(request.startDate(), request.targetEndDate());

        // Unique project key within (workspace, dept)
        if (projectRepo.existsByProjectKeyAndWorkspaceWIdAndDeptId(
                request.projectKey(), request.workspaceId(), request.deptId())) {
            throw new DuplicateProjectKeyException(
                    "Project key '" + request.projectKey() + "' already exists in this department");
        }

        Project project = new Project();
        project.setProjectKey(request.projectKey());
        project.setName(request.name());
        project.setDescription(request.description());
        project.setWorkspace(workspace);
        project.setDeptId(request.deptId());
        project.setCreatedByEmpId(actor.getEmpId());
        project.setStatus("DRAFT");
        project.setStartDate(request.startDate());
        project.setTargetEndDate(request.targetEndDate());

        Project saved = projectRepo.save(project);

        // Auto-assign creator as initial OWNER in project_members
        ProjectMember owner = new ProjectMember();
        owner.setProject(saved);
        owner.setEmployee(actor);
        owner.setRole(ProjectMemberRole.OWNER);
        owner.setStatus("ACTIVE");
        owner.setAddedByEmpId(actor.getEmpId());
        projectMemberRepo.save(owner);

        activity.record(saved.getProjectId(), ProjectActivity.PROJECT, saved.getProjectId(), "PROJECT_CREATED", actor,
                actor.getEmpId() + " created project " + saved.getProjectKey(), null, saved.getStatus());

        return toResponseDTO(saved);
    }

    /** Only for who may create a project there, because the answer tells which keys exist. Keys differ by more than upper and lower case. */
    @Transactional(readOnly = true)
    public ProjectKeyCheckDTO checkProjectKey(int workspaceId, String deptId, String requested) {
        authorizeProjectWrite(authEmpDetails.getAuthEmployeeDetails(), workspaceId, deptId);
        String key = requested.trim().toUpperCase(Locale.ROOT);
        if (!key.matches("[A-Z0-9_-]{1,50}")) {
            throw new IllegalArgumentException("A project key has 1 to 50 letters, digits, hyphens or underscores");
        }
        // WEB is followed by WEB2, and WEB2 by WEB3
        String stem = key.replaceFirst("[0-9]{1,6}$", "");
        long number = stem.length() == key.length() ? 1 : Long.parseLong(key.substring(stem.length()));
        Set<String> taken = new HashSet<>();
        projectRepo.findKeysStartingWith(stem, workspaceId, deptId).forEach(k -> taken.add(k.toUpperCase(Locale.ROOT)));
        String suggestion = key;
        while (taken.contains(suggestion)) {
            number++;
            String end = String.valueOf(number);
            suggestion = stem.substring(0, Math.min(stem.length(), 50 - end.length())) + end;
        }
        return new ProjectKeyCheckDTO(key, !taken.contains(key), suggestion);
    }

    // ── READ ──────────────────────────────────────────────────────────────────

    @Transactional(readOnly = true)
    public ProjectResponseDTO getProject(Long projectId) {
        Employee actor = authEmpDetails.getAuthEmployeeDetails();
        Project project = projectRepo.findById(projectId)
                .orElseThrow(() -> new ProjectNotFoundException("Project not found: " + projectId));

        projectPermissionService.assertPermission(actor, project, ProjectPermission.VIEW_PROJECT);
        return toResponseDTO(project);
    }

    /** Projects the caller is an active member of, whatever the caller's system role. */
    @Transactional(readOnly = true)
    public Page<MyProjectResponseDTO> getMyProjects(String status, Pageable pageable) {
        Employee actor = authEmpDetails.getAuthEmployeeDetails();
        String statusFilter = status == null || status.isBlank() ? null : status;
        if (statusFilter != null && !ALLOWED_TRANSITIONS.containsKey(statusFilter)) {
            throw new IllegalArgumentException("Invalid value '" + statusFilter + "'");
        }
        return projectRepo.findMyProjects(actor.getEmployeeId(), statusFilter, pageable)
                .map(p -> new MyProjectResponseDTO(toResponseDTO(p.getProject()), p.getRole().name()));
    }

    @Transactional(readOnly = true)
    public Page<ProjectResponseDTO> getProjectsByDepartment(int workspaceId, String deptId, Pageable pageable) {
        Employee actor = authEmpDetails.getAuthEmployeeDetails();

        if ("Super-Admin".equals(actor.getRole())) {
            // Super-Admin can query any dept
        } else if ("Admin".equals(actor.getRole())) {
            // Admin must be assigned to this workspace+dept
            if (employeeWorkspaceRepo.isAssignedToWorkspaceAndDepartment(
                    actor.getEmpId(), workspaceId, deptId) == 0) {
                throw new AccessDeniedException("Insufficient scope to view projects in this department");
            }
        } else {
            // Staff members can only see projects they belong to
            throw new AccessDeniedException("Staff members cannot list all department projects. Access via project membership.");
        }

        return projectRepo.findByWorkspaceWIdAndDeptId(workspaceId, deptId, pageable)
                .map(this::toResponseDTO);
    }

    @Transactional(readOnly = true)
    public Page<ProjectResponseDTO> getAllProjectsInWorkspace(int workspaceId, Pageable pageable) {
        Employee actor = authEmpDetails.getAuthEmployeeDetails();
        if (!"Super-Admin".equals(actor.getRole())) {
            throw new AccessDeniedException("Only Super-Admin can list all projects across a workspace");
        }
        // Validate workspace exists
        workspaceRepo.findById(workspaceId)
                .orElseThrow(() -> new WorkspaceNotFound("Workspace not found: " + workspaceId));
        return projectRepo.findByWorkspaceWId(workspaceId, pageable).map(this::toResponseDTO);
    }

    // ── UPDATE ────────────────────────────────────────────────────────────────

    /** Details may be changed by the project's OWNER and MANAGER, an Admin in scope and a Super-Admin. */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public ProjectResponseDTO updateProject(Long projectId, UpdateProjectRequestDTO request) {
        Employee actor = authEmpDetails.getAuthEmployeeDetails();
        Project project = projectRepo.findById(projectId)
                .orElseThrow(() -> new ProjectNotFoundException("Project not found: " + projectId));
        projectPermissionService.assertPermission(actor, project, ProjectPermission.UPDATE_PROJECT_METADATA);
        projectPermissionService.lockOpenProject(project);

        // Apply only non-null updates (partial update pattern)
        String name = request.name() != null ? request.name() : project.getName();
        String description = request.description() != null ? request.description() : project.getDescription();
        LocalDate start = request.startDate() != null ? request.startDate() : project.getStartDate();
        LocalDate target = request.targetEndDate() != null ? request.targetEndDate() : project.getTargetEndDate();
        LocalDate completion = request.actualCompletionDate() != null ? request.actualCompletionDate() : project.getActualCompletionDate();
        if (name.isBlank()) {
            throw new IllegalArgumentException("Project name must not be blank");
        }
        validateDates(start, target);
        validateCompletionDate(start, completion);

        Changes changes = new Changes()
                .add("name", project.getName(), name)
                .add("description", project.getDescription(), description)
                .add("startDate", project.getStartDate(), start)
                .add("targetEndDate", project.getTargetEndDate(), target)
                .add("actualCompletionDate", project.getActualCompletionDate(), completion);
        project.setName(name);
        project.setDescription(description);
        project.setStartDate(start);
        project.setTargetEndDate(target);
        project.setActualCompletionDate(completion);
        Project saved = projectRepo.save(project);
        activity.recordEdit(projectId, ProjectActivity.PROJECT, projectId, "PROJECT_UPDATED", actor, "the project", changes);
        return toResponseDTO(saved);
    }

    /** The status decides whether the project can still be changed at all, so it stays with Admin and Super-Admin. */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public ProjectResponseDTO updateProjectStatus(Long projectId, String newStatus) {
        Employee actor = authEmpDetails.getAuthEmployeeDetails();
        Project project = projectRepo.findById(projectId)
                .orElseThrow(() -> new ProjectNotFoundException("Project not found: " + projectId));
        authorizeProjectWrite(actor, project.getWorkspace().getWId(), project.getDeptId());
        projectPermissionService.lockProject(project);

        // Validate transition
        String oldStatus = project.getStatus();
        Set<String> allowed = ALLOWED_TRANSITIONS.getOrDefault(oldStatus, Set.of());
        if (!allowed.contains(newStatus)) {
            throw new InvalidProjectStatusTransitionException(
                    "Cannot transition project from '" + oldStatus + "' to '" + newStatus + "'");
        }
        if ("ACTIVE".equals(newStatus) && projectPermissionService.departmentInactive(project)) {
            throw new DepartmentIsInactiveException("The department or workspace of this project is inactive");
        }
        boolean stopping = !"ACTIVE".equals(newStatus);
        if (stopping && sprintRepo.existsByProjectProjectIdAndState(projectId, SprintState.ACTIVE)) {
            throw new ActiveSprintBlocksClosingException("Complete or cancel the active sprint before closing or retiring the project");
        }
        if ("COMPLETED".equals(newStatus)) {
            // A date entered before completion is kept
            LocalDate completion = project.getActualCompletionDate() != null ? project.getActualCompletionDate() : LocalDate.now();
            validateCompletionDate(project.getStartDate(), completion);
            project.setActualCompletionDate(completion);
        } else if ("CANCELLED".equals(newStatus)) {
            project.setActualCompletionDate(null);
        }

        project.setStatus(newStatus);
        Project saved = projectRepo.save(project);
        activity.record(projectId, ProjectActivity.PROJECT, projectId, "PROJECT_STATUS_CHANGED", actor,
                actor.getEmpId() + " changed the project status from " + oldStatus + " to " + newStatus, oldStatus, newStatus);
        return toResponseDTO(saved);
    }

    static void validateDates(LocalDate start, LocalDate target) {
        if (start != null && target != null && target.isBefore(start)) {
            throw new IllegalArgumentException("Target end date must be on or after the start date");
        }
    }

    static void validateCompletionDate(LocalDate start, LocalDate completion) {
        if (completion == null) {
            return;
        }
        if (completion.isAfter(LocalDate.now())) {
            throw new IllegalArgumentException("Actual completion date must not be in the future");
        }
        if (start != null && completion.isBefore(start)) {
            throw new IllegalArgumentException("Actual completion date must be on or after the start date");
        }
    }

    // ── Authorization helpers ─────────────────────────────────────────────────

    /**
     * Authorizes creating a project and changing its status.
     * Super-Admin: unrestricted.
     * Admin: must be assigned to the target workspace+dept.
     * Staff: denied.
     */
    private void authorizeProjectWrite(Employee actor, int workspaceId, String deptId) {
        if ("Super-Admin".equals(actor.getRole())) {
            return; // unrestricted
        }
        if ("Admin".equals(actor.getRole())) {
            if (employeeWorkspaceRepo.isAssignedToWorkspaceAndDepartment(
                    actor.getEmpId(), workspaceId, deptId) == 0) {
                throw new AccessDeniedException("Admin does not have scope over workspace "
                        + workspaceId + " / department " + deptId);
            }
            return;
        }
        throw new AccessDeniedException("Insufficient role to manage projects");
    }

    // ── Mapper ────────────────────────────────────────────────────────────────

    private ProjectResponseDTO toResponseDTO(Project p) {
        return new ProjectResponseDTO(
                p.getProjectId(),
                p.getProjectKey(),
                p.getName(),
                p.getDescription(),
                p.getWorkspace().getWId(),
                p.getWorkspace().getWorkspaceName(),
                p.getDeptId(),
                p.getCreatedByEmpId(),
                p.getStatus(),
                p.getStartDate(),
                p.getTargetEndDate(),
                p.getActualCompletionDate(),
                p.getCreatedAt(),
                p.getUpdatedAt()
        );
    }
}
