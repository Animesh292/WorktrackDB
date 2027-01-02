package com.myapp.worktrack_backend.registration.service;

import com.myapp.worktrack_backend.registration.dto.MyProjectPermissionsDTO;
import com.myapp.worktrack_backend.registration.exceptionhandler.ProjectClosedException;
import jakarta.persistence.LockModeType;
import jakarta.persistence.EntityManager;
import com.myapp.worktrack_backend.registration.entity.*;
import com.myapp.worktrack_backend.registration.repository.EmployeeWorkspaceRepo;
import com.myapp.worktrack_backend.registration.repository.ProjectMemberRepo;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;

import java.util.EnumSet;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * Centralized evaluator for project-level permissions.
 *
 * Rules:
 * - Inactive employees have no permissions.
 * - Super-Admin has global bypass for all project permissions.
 * - Admin assigned to the project's workspace + department has managerial authority.
 * - Staff (and other employees) must have an active ProjectMember record granting the requested permission.
 */
@Service
public class ProjectPermissionService {

    private static final Map<ProjectMemberRole, Set<ProjectPermission>> ROLE_PERMISSIONS = Map.of(
            ProjectMemberRole.OWNER, EnumSet.allOf(ProjectPermission.class),

            ProjectMemberRole.MANAGER, EnumSet.of(
                    ProjectPermission.VIEW_PROJECT,
                    ProjectPermission.UPDATE_PROJECT_METADATA,
                    ProjectPermission.MANAGE_MEMBERS,
                    ProjectPermission.CREATE_WORK_ITEMS,
                    ProjectPermission.UPDATE_OWN_WORK_ITEMS,
                    ProjectPermission.UPDATE_ANY_WORK_ITEMS,
                    ProjectPermission.ASSIGN_WORK_ITEMS,
                    ProjectPermission.CHANGE_WORK_ITEM_STATUS,
                    ProjectPermission.MANAGE_BACKLOG,
                    ProjectPermission.MANAGE_SPRINTS,
                    ProjectPermission.REVIEW_WORK,
                    ProjectPermission.VIEW_REPORTS,
                    ProjectPermission.COMMENT,
                    ProjectPermission.MANAGE_ATTACHMENTS
            ),

            ProjectMemberRole.CONTRIBUTOR, EnumSet.of(
                    ProjectPermission.VIEW_PROJECT,
                    ProjectPermission.CREATE_WORK_ITEMS,
                    ProjectPermission.UPDATE_OWN_WORK_ITEMS,
                    ProjectPermission.CHANGE_WORK_ITEM_STATUS,
                    ProjectPermission.COMMENT,
                    ProjectPermission.VIEW_REPORTS
            ),

            ProjectMemberRole.VIEWER, EnumSet.of(
                    ProjectPermission.VIEW_PROJECT,
                    ProjectPermission.COMMENT,
                    ProjectPermission.VIEW_REPORTS
            )
    );

    private final ProjectMemberRepo projectMemberRepo;
    private final EmployeeWorkspaceRepo employeeWorkspaceRepo;
    private final EntityManager entityManager;

    public ProjectPermissionService(ProjectMemberRepo projectMemberRepo,
                                  EmployeeWorkspaceRepo employeeWorkspaceRepo,
                                  EntityManager entityManager) {
        this.projectMemberRepo = projectMemberRepo;
        this.employeeWorkspaceRepo = employeeWorkspaceRepo;
        this.entityManager = entityManager;
    }

    public boolean hasPermission(Employee actor, Project project, ProjectPermission permission) {
        if (actor == null || !"Active".equalsIgnoreCase(actor.getEmployeeStatus())) {
            return false;
        }

        // 1. Super-Admin everywhere, 2. Admin in the project's department
        if (hasOversight(actor, project)) {
            return true;
        }

        // 3. Project Member role check
        Optional<ProjectMember> membership = projectMemberRepo.findByProjectProjectIdAndEmployeeEmployeeIdAndStatus(
                project.getProjectId(),
                actor.getEmployeeId(),
                "ACTIVE"
        );

        if (membership.isEmpty()) {
            return false;
        }

        Set<ProjectPermission> permissions = ROLE_PERMISSIONS.getOrDefault(membership.get().getRole(), Set.of());
        return permissions.contains(permission);
    }

    /** Super-Admin, or an Admin assigned to the project's workspace and department. */
    public boolean hasOversight(Employee actor, Project project) {
        if ("Super-Admin".equalsIgnoreCase(actor.getRole())) {
            return true;
        }
        return "Admin".equalsIgnoreCase(actor.getRole()) && employeeWorkspaceRepo.isAssignedToWorkspaceAndDepartment(
                actor.getEmpId(), project.getWorkspace().getWId(), project.getDeptId()) > 0;
    }

    /** Only an OWNER, an Admin in scope or a Super-Admin may grant or remove the OWNER role. */
    public boolean canManageOwners(Employee actor, Project project) {
        return hasOversight(actor, project)
                || projectMemberRepo.findActiveRole(project.getProjectId(), actor.getEmployeeId()).orElse(null) == ProjectMemberRole.OWNER;
    }

    public void assertCanManageOwners(Employee actor, Project project) {
        if (!canManageOwners(actor, project)) {
            throw new AccessDeniedException("Only a project OWNER, an Admin of the department or a Super-Admin can grant or remove the OWNER role");
        }
    }

    /** An assignee must be able to open the project and work on the item. */
    public void assertCanWorkOnItems(Employee assignee, Project project) {
        if (!hasPermission(assignee, project, ProjectPermission.UPDATE_OWN_WORK_ITEMS)) {
            throw new IllegalArgumentException(personIn(project, assignee.getEmpId()) + " must be a member of this project and at least a contributor to be given work");
        }
    }

    public boolean inDepartment(Employee employee, Project project) {
        return employeeWorkspaceRepo.isAssignedToWorkspaceAndDepartment(employee.getEmpId(), project.getWorkspace().getWId(), project.getDeptId()) > 0;
    }

    /** For messages: the name of somebody who appears in the project. Of anybody else only the id, so that nobody learns names by trying ids. */
    public String personIn(Project project, String empId) {
        return projectMemberRepo.findPeople(project.getProjectId()).stream().filter(p -> empId.equals(p.getEmpId()))
                .map(p -> (Objects.toString(p.getFirstName(), "") + " " + Objects.toString(p.getLastName(), "")).trim())
                .filter(name -> !name.isEmpty()).findFirst().orElse(empId);
    }

    /** For messages, such as "Engineering, Bengaluru". */
    public String placeOf(Project project) {
        Department department = departmentOf(project);
        return (department == null ? project.getDeptId() : department.getDeptName()) + ", " + project.getWorkspace().getWorkspaceName();
    }

    public MyProjectPermissionsDTO myPermissions(Employee actor, Project project) {
        assertPermission(actor, project, ProjectPermission.VIEW_PROJECT);
        boolean oversight = hasOversight(actor, project);
        ProjectMemberRole role = getProjectRole(actor, project).orElse(null);
        Set<ProjectPermission> granted = oversight ? EnumSet.allOf(ProjectPermission.class) : ROLE_PERMISSIONS.getOrDefault(role, Set.of());
        return new MyProjectPermissionsDTO(project.getProjectId(), role == null ? null : role.name(),
                granted.stream().sorted().map(Enum::name).toList(),
                oversight || role == ProjectMemberRole.OWNER, oversight, isClosed(project) || departmentInactive(project), departmentInactive(project));
    }

    private static boolean isClosed(Project project) {
        return Set.of("COMPLETED", "CANCELLED", "RETIRED").contains(project.getStatus());
    }

    /** A project rests while its department or workspace is inactive and continues as it was when both are active again. */
    public boolean departmentInactive(Project project) {
        if (project.getWorkspace() == null) {
            return false;
        }
        Department department = departmentOf(project);
        return department != null && !("Active".equalsIgnoreCase(department.getStatus()) && "Active".equalsIgnoreCase(department.getWorkspace().getStatus()));
    }

    private Department departmentOf(Project project) {
        DepartmentWorkspace id = new DepartmentWorkspace();
        id.setWId(project.getWorkspace().getWId());
        id.setDeptId(project.getDeptId());
        return entityManager.find(Department.class, id);
    }

    /** Replaces what was read before the project lock was granted. */
    public void reload(Object entity) {
        entityManager.refresh(entity);
    }

    public void assertPermission(Employee actor, Project project, ProjectPermission permission) {
        if (!hasPermission(actor, project, permission)) {
            throw new AccessDeniedException("You do not have permission '" + permission.name() + "' on this project");
        }
    }

    /**
     * Call before changing anything inside a project, after checking the actor's permission. Locks the project row
     * until the transaction ends, so changes to one project happen one after the other, and refuses the change when
     * the project is closed or retired, or its department is inactive.
     *
     * Read everything the change depends on after this call, in a READ_COMMITTED transaction: under MySQL's default
     * REPEATABLE_READ it would come from a snapshot taken before the lock was granted.
     */
    public void lockOpenProject(Project project) {
        lockProject(project);
        if (isClosed(project)) {
            throw new ProjectClosedException("This project is " + project.getStatus() + " and can no longer be changed");
        }
        if (departmentInactive(project)) {
            throw new ProjectClosedException("The department or workspace of this project is inactive, so the project cannot be changed");
        }
    }

    public void lockProject(Project project) {
        entityManager.refresh(project, LockModeType.PESSIMISTIC_WRITE);
    }

    public Optional<ProjectMemberRole> getProjectRole(Employee actor, Project project) {
        if (actor == null || project == null) {
            return Optional.empty();
        }
        return projectMemberRepo.findByProjectProjectIdAndEmployeeEmployeeIdAndStatus(
                project.getProjectId(),
                actor.getEmployeeId(),
                "ACTIVE"
        ).map(ProjectMember::getRole);
    }
}
