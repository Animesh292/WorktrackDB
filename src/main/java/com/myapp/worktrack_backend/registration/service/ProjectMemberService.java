package com.myapp.worktrack_backend.registration.service;

import java.util.List;
import com.myapp.worktrack_backend.registration.exceptionhandler.LastOwnerException;
import com.myapp.worktrack_backend.registration.dto.TransferOwnershipRequestDTO;
import com.myapp.worktrack_backend.registration.dto.MyProjectPermissionsDTO;
import org.springframework.transaction.annotation.Isolation;
import com.myapp.worktrack_backend.registration.auth.AuthenticatedEmployeeDetails;
import com.myapp.worktrack_backend.registration.dto.AddProjectMemberRequestDTO;
import com.myapp.worktrack_backend.registration.dto.ProjectMemberResponseDTO;
import com.myapp.worktrack_backend.registration.dto.ProjectPersonDTO;
import com.myapp.worktrack_backend.registration.dto.UpdateMemberRoleRequestDTO;
import com.myapp.worktrack_backend.registration.entity.Employee;
import com.myapp.worktrack_backend.registration.entity.Project;
import com.myapp.worktrack_backend.registration.entity.ProjectMember;
import com.myapp.worktrack_backend.registration.entity.ProjectMemberRole;
import com.myapp.worktrack_backend.registration.entity.ProjectPermission;
import com.myapp.worktrack_backend.registration.exceptionhandler.DuplicateMembershipException;
import com.myapp.worktrack_backend.registration.exceptionhandler.EmployeeNotFoundException;
import com.myapp.worktrack_backend.registration.exceptionhandler.ProjectMemberNotFoundException;
import com.myapp.worktrack_backend.registration.exceptionhandler.ProjectNotFoundException;
import com.myapp.worktrack_backend.registration.repository.EmployeeRepo;
import com.myapp.worktrack_backend.registration.repository.EmployeeWorkspaceRepo;
import com.myapp.worktrack_backend.registration.repository.ProjectMemberRepo;
import com.myapp.worktrack_backend.registration.repository.ProjectRepo;
import com.myapp.worktrack_backend.registration.dto.ProjectCandidateDTO;
import com.myapp.worktrack_backend.registration.repository.DashboardRepo;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;
import java.util.Optional;
import java.util.Set;

@Service
public class ProjectMemberService {

    private final ProjectMemberRepo projectMemberRepo;
    private final ProjectRepo projectRepo;
    private final EmployeeRepo employeeRepo;
    private final EmployeeWorkspaceRepo employeeWorkspaceRepo;
    private final ProjectPermissionService projectPermissionService;
    private final AuthenticatedEmployeeDetails authEmpDetails;
    private final ProjectActivity activity;
    private final WorkItemService workItemService;
    private final ProjectNotifier notifier;
    private final DashboardRepo dashboardRepo;

    public ProjectMemberService(ProjectMemberRepo projectMemberRepo,
                                ProjectRepo projectRepo,
                                EmployeeRepo employeeRepo,
                                EmployeeWorkspaceRepo employeeWorkspaceRepo,
                                ProjectPermissionService projectPermissionService,
                                AuthenticatedEmployeeDetails authEmpDetails,
                                ProjectActivity activity,
                                WorkItemService workItemService,
                                ProjectNotifier notifier,
                                DashboardRepo dashboardRepo) {
        this.projectMemberRepo = projectMemberRepo;
        this.projectRepo = projectRepo;
        this.employeeRepo = employeeRepo;
        this.employeeWorkspaceRepo = employeeWorkspaceRepo;
        this.projectPermissionService = projectPermissionService;
        this.authEmpDetails = authEmpDetails;
        this.activity = activity;
        this.workItemService = workItemService;
        this.notifier = notifier;
        this.dashboardRepo = dashboardRepo;
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public ProjectMemberResponseDTO addMember(Long projectId, AddProjectMemberRequestDTO dto) {
        Employee actor = authEmpDetails.getAuthEmployeeDetails();
        Project project = projectRepo.findById(projectId)
                .orElseThrow(() -> new ProjectNotFoundException("Project not found with id: " + projectId));

        // Check permission: actor must have MANAGE_MEMBERS on this project
        projectPermissionService.assertPermission(actor, project, ProjectPermission.MANAGE_MEMBERS);
        projectPermissionService.lockOpenProject(project);

        // Look up target employee
        Employee targetEmployee = employeeRepo.findByEmpId(dto.empId())
                .orElseThrow(() -> new EmployeeNotFoundException("Employee not found with empId: " + dto.empId()));

        assertEligible(targetEmployee, project);

        ProjectMemberRole newRole = ProjectMemberRole.valueOf(dto.role());
        if (newRole == ProjectMemberRole.OWNER) {
            projectPermissionService.assertCanManageOwners(actor, project);
        }

        // Check for existing membership
        Optional<ProjectMember> existingOpt = projectMemberRepo.findByProjectProjectIdAndEmployeeEmployeeId(
                projectId, targetEmployee.getEmployeeId()
        );

        ProjectMember member;
        if (existingOpt.isPresent()) {
            member = existingOpt.get();
            if ("ACTIVE".equalsIgnoreCase(member.getStatus())) {
                throw new DuplicateMembershipException(String.format(
                        "%s is already a member of %s",
                        projectPermissionService.personIn(project, targetEmployee.getEmpId()), project.getName()
                ));
            }
            // Reactivate previously removed member
            member.setStatus("ACTIVE");
            member.setRole(newRole);
            member.setAddedByEmpId(actor.getEmpId());
        } else {
            member = new ProjectMember();
            member.setProject(project);
            member.setEmployee(targetEmployee);
            member.setRole(newRole);
            member.setStatus("ACTIVE");
            member.setAddedByEmpId(actor.getEmpId());
        }

        ProjectMember saved = projectMemberRepo.save(member);
        record(actor, saved, "MEMBER_ADDED", actor.getEmpId() + " added " + targetEmployee.getEmpId() + " as " + newRole, null, newRole.name());
        notifier.memberChanged(actor, saved, "You were added to " + project.getName() + " as " + newRole);
        return toResponse(saved);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public ProjectMemberResponseDTO removeMember(Long projectId, Long memberId) {
        Employee actor = authEmpDetails.getAuthEmployeeDetails();
        Project project = projectRepo.findById(projectId)
                .orElseThrow(() -> new ProjectNotFoundException("Project not found with id: " + projectId));

        projectPermissionService.assertPermission(actor, project, ProjectPermission.MANAGE_MEMBERS);
        projectPermissionService.lockOpenProject(project);

        ProjectMember member = projectMemberRepo.findByIdAndProjectProjectId(memberId, projectId)
                .orElseThrow(() -> new ProjectMemberNotFoundException("Project member not found with id: " + memberId + " in project: " + projectId));
        projectPermissionService.reload(member);

        if ("REMOVED".equalsIgnoreCase(member.getStatus())) {
            return toResponse(member);
        }
        if (member.getRole() == ProjectMemberRole.OWNER) {
            projectPermissionService.assertCanManageOwners(actor, project);
            assertNotLastOwner(member);
        }

        member.setStatus("REMOVED");
        ProjectMember saved = projectMemberRepo.save(member);
        record(actor, saved, "MEMBER_REMOVED", actor.getEmpId() + " removed " + member.getEmployee().getEmpId(), String.valueOf(member.getRole()), null);
        releaseItems(actor, project, member);
        return toResponse(saved);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public ProjectMemberResponseDTO updateMemberRole(Long projectId, Long memberId, UpdateMemberRoleRequestDTO dto) {
        Employee actor = authEmpDetails.getAuthEmployeeDetails();
        Project project = projectRepo.findById(projectId)
                .orElseThrow(() -> new ProjectNotFoundException("Project not found with id: " + projectId));

        projectPermissionService.assertPermission(actor, project, ProjectPermission.MANAGE_MEMBERS);
        projectPermissionService.lockOpenProject(project);

        ProjectMember member = projectMemberRepo.findByIdAndProjectProjectId(memberId, projectId)
                .orElseThrow(() -> new ProjectMemberNotFoundException("Project member not found with id: " + memberId + " in project: " + projectId));
        projectPermissionService.reload(member);

        if ("REMOVED".equalsIgnoreCase(member.getStatus())) {
            throw new IllegalArgumentException("Cannot update role of a removed member. Please re-add them instead.");
        }

        ProjectMemberRole oldRole = member.getRole();
        ProjectMemberRole newRole = ProjectMemberRole.valueOf(dto.role());
        if (oldRole == newRole) {
            return toResponse(member);
        }
        if (oldRole == ProjectMemberRole.OWNER || newRole == ProjectMemberRole.OWNER) {
            projectPermissionService.assertCanManageOwners(actor, project);
        }
        if (oldRole == ProjectMemberRole.OWNER) {
            assertNotLastOwner(member);
        }
        if (newRole == ProjectMemberRole.OWNER) {
            assertEligible(member.getEmployee(), project);
        }
        ProjectMember saved = changeRole(actor, member, newRole);
        releaseItems(actor, project, saved);
        return toResponse(saved);
    }

    /** Makes one member OWNER and gives the previous OWNER another role, both or neither. */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public List<ProjectMemberResponseDTO> transferOwnership(Long projectId, TransferOwnershipRequestDTO dto) {
        Employee actor = authEmpDetails.getAuthEmployeeDetails();
        Project project = projectRepo.findById(projectId)
                .orElseThrow(() -> new ProjectNotFoundException("Project not found with id: " + projectId));
        projectPermissionService.assertCanManageOwners(actor, project);
        projectPermissionService.lockOpenProject(project);
        projectPermissionService.assertCanManageOwners(actor, project); // may have changed while waiting for the lock

        String currentEmpId = dto.currentOwnerEmpId() == null || dto.currentOwnerEmpId().isBlank() ? actor.getEmpId() : dto.currentOwnerEmpId();
        ProjectMember current = activeMember(projectId, currentEmpId);
        ProjectMember next = activeMember(projectId, dto.newOwnerEmpId());
        if (current.getRole() != ProjectMemberRole.OWNER) {
            throw new IllegalArgumentException(projectPermissionService.personIn(project, currentEmpId) + " is not an owner of this project");
        }
        if (current.getId().equals(next.getId())) {
            throw new IllegalArgumentException("Ownership must be transferred to another member");
        }
        assertEligible(next.getEmployee(), project);

        ProjectMemberRole previousOwnerRole = dto.previousOwnerRole() == null ? ProjectMemberRole.MANAGER : ProjectMemberRole.valueOf(dto.previousOwnerRole());
        if (next.getRole() != ProjectMemberRole.OWNER) {
            changeRole(actor, next, ProjectMemberRole.OWNER);
        }
        changeRole(actor, current, previousOwnerRole);
        releaseItems(actor, project, current);
        return List.of(toResponse(next), toResponse(current));
    }

    @Transactional(readOnly = true)
    public MyProjectPermissionsDTO getMyPermissions(Long projectId) {
        Employee actor = authEmpDetails.getAuthEmployeeDetails();
        Project project = projectRepo.findById(projectId)
                .orElseThrow(() -> new ProjectNotFoundException("Project not found with id: " + projectId));
        return projectPermissionService.myPermissions(actor, project);
    }

    private ProjectMember activeMember(Long projectId, String empId) {
        ProjectMember member = projectMemberRepo.findByProjectProjectIdAndEmployeeEmpIdAndStatus(projectId, empId, "ACTIVE")
                .orElseThrow(() -> new ProjectMemberNotFoundException("Employee '" + empId + "' is not an active member of project " + projectId));
        projectPermissionService.reload(member);
        return member;
    }

    private ProjectMember changeRole(Employee actor, ProjectMember member, ProjectMemberRole newRole) {
        ProjectMemberRole oldRole = member.getRole();
        member.setRole(newRole);
        ProjectMember saved = projectMemberRepo.save(member);
        record(actor, saved, "MEMBER_ROLE_CHANGED", actor.getEmpId() + " changed the role of " + member.getEmployee().getEmpId()
                + " from " + oldRole + " to " + newRole, String.valueOf(oldRole), newRole.name());
        notifier.memberChanged(actor, saved, "Your role in " + saved.getProject().getName() + " is now " + newRole);
        return saved;
    }

    /** Someone who left the project or became VIEWER cannot work on items any more, so their open items become unassigned. */
    private void releaseItems(Employee actor, Project project, ProjectMember member) {
        if (!projectPermissionService.hasPermission(member.getEmployee(), project, ProjectPermission.UPDATE_OWN_WORK_ITEMS)) {
            workItemService.unassignOpenItems(actor, project, member.getEmployee());
        }
    }

    private void record(Employee actor, ProjectMember member, String action, String description, String oldRole, String newRole) {
        activity.record(member.getProject().getProjectId(), ProjectActivity.PROJECT_MEMBER, member.getId(), action, actor, description, oldRole, newRole);
    }

    private void assertNotLastOwner(ProjectMember member) {
        if (projectMemberRepo.countOtherActiveOwners(member.getProject().getProjectId(), member.getId()) == 0) {
            throw new LastOwnerException("This is the last active OWNER. Transfer the ownership first");
        }
    }

    private void assertEligible(Employee targetEmployee, Project project) {
        // Validate target is Active
        if (!"Active".equalsIgnoreCase(targetEmployee.getEmployeeStatus())) {
            throw new IllegalArgumentException("Only active employees can be added to projects. Target status: " + targetEmployee.getEmployeeStatus());
        }

        // Validate target belongs to the same workspace and department as the project
        if (!projectPermissionService.inDepartment(targetEmployee, project)) {
            throw new IllegalArgumentException(projectPermissionService.personIn(project, targetEmployee.getEmpId()) + " does not belong to " + projectPermissionService.placeOf(project));
        }
    }

    private ProjectMemberResponseDTO toResponse(ProjectMember member) {
        return ProjectMemberResponseDTO.fromEntity(member, projectPermissionService.inDepartment(member.getEmployee(), member.getProject()));
    }

    @Transactional(readOnly = true)
    public Page<ProjectMemberResponseDTO> getProjectMembers(Long projectId, Pageable pageable) {
        Employee actor = authEmpDetails.getAuthEmployeeDetails();
        Project project = projectRepo.findById(projectId)
                .orElseThrow(() -> new ProjectNotFoundException("Project not found with id: " + projectId));

        projectPermissionService.assertPermission(actor, project, ProjectPermission.VIEW_PROJECT);

        Page<ProjectMember> members = projectMemberRepo.findByProjectProjectIdAndStatus(projectId, "ACTIVE", pageable);
        Set<String> inDepartment = members.isEmpty() ? Set.of() : employeeWorkspaceRepo.findAssignedAmong(project.getWorkspace().getWId(), project.getDeptId(),
                members.stream().map(m -> m.getEmployee().getEmpId()).toList());
        return members.map(m -> ProjectMemberResponseDTO.fromEntity(m, inDepartment.contains(m.getEmployee().getEmpId())));
    }

    /** Active people of the project's department who are not members yet. */
    @Transactional(readOnly = true)
    public Page<ProjectCandidateDTO> getCandidates(Long projectId, String q, Pageable pageable) {
        Employee actor = authEmpDetails.getAuthEmployeeDetails();
        Project project = projectRepo.findById(projectId)
                .orElseThrow(() -> new ProjectNotFoundException("Project not found with id: " + projectId));
        projectPermissionService.assertPermission(actor, project, ProjectPermission.MANAGE_MEMBERS);
        return dashboardRepo.candidates(projectId, q == null || q.isBlank() ? null : q.trim().toLowerCase(Locale.ROOT), PageRequest.of(pageable.getPageNumber(), pageable.getPageSize()));
    }

    /** Names for the employee ids in a project, for everyone who may see the project and so already sees the ids. */
    @Transactional(readOnly = true)
    public List<ProjectPersonDTO> getPeople(Long projectId) {
        Employee actor = authEmpDetails.getAuthEmployeeDetails();
        Project project = projectRepo.findById(projectId)
                .orElseThrow(() -> new ProjectNotFoundException("Project not found with id: " + projectId));
        projectPermissionService.assertPermission(actor, project, ProjectPermission.VIEW_PROJECT);
        return projectMemberRepo.findPeople(projectId).stream()
                .map(p -> new ProjectPersonDTO(p.getEmpId(), p.getFirstName(), p.getLastName())).toList();
    }

    @Transactional(readOnly = true)
    public ProjectMemberResponseDTO getMyMembership(Long projectId) {
        Employee actor = authEmpDetails.getAuthEmployeeDetails();
        Project project = projectRepo.findById(projectId)
                .orElseThrow(() -> new ProjectNotFoundException("Project not found with id: " + projectId));

        return projectMemberRepo.findByProjectProjectIdAndEmployeeEmployeeIdAndStatus(
                projectId, actor.getEmployeeId(), "ACTIVE"
        ).map(this::toResponse)
        .orElseThrow(() -> new ProjectMemberNotFoundException("You are not an active member of project ID: " + projectId));
    }
}
