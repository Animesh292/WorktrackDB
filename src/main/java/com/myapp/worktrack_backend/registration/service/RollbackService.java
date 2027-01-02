package com.myapp.worktrack_backend.registration.service;

import com.myapp.worktrack_backend.registration.auth.AuthenticatedEmployeeDetails;
import com.myapp.worktrack_backend.registration.dto.*;
import com.myapp.worktrack_backend.registration.entity.*;
import com.myapp.worktrack_backend.registration.event.Changes;
import com.myapp.worktrack_backend.registration.exceptionhandler.*;
import com.myapp.worktrack_backend.registration.repository.*;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;

/**
 * Undoes one action from the audit log. It is allowed for 24 hours after the action, once, and only while nobody has
 * changed the same thing again. An Admin does it in their departments and a Super-Admin everywhere, and both still need
 * the right to do the opposite action themselves.
 *
 * Entries are never changed or removed. The rollback is a change like any other and gets its own entry, which points to
 * the one it undid. Nothing is deleted either: what was created is cancelled.
 */
@Service
public class RollbackService {
    static final Duration WINDOW = Duration.ofHours(24);

    /**
     * Left out on purpose: approving and rejecting applications (the account or the answer to the applicant exists),
     * terminations (final by rule), password resets (the old password is not kept), comments (their text is never
     * stored in the history), and reopening a sprint.
     */
    private static final Set<String> SUPPORTED = Set.of(
            "PROJECT_CREATED", "PROJECT_UPDATED", "PROJECT_STATUS_CHANGED",
            "MEMBER_ADDED", "MEMBER_REMOVED", "MEMBER_ROLE_CHANGED",
            "ITEM_CREATED", "ITEM_UPDATED", "ITEM_STATUS_CHANGED", "ITEM_ASSIGNED", "ITEM_SPRINT_CHANGED",
            "SPRINT_CREATED", "SPRINT_UPDATED", "SPRINT_STARTED", "SPRINT_COMPLETED", "SPRINT_CANCELLED",
            "WORKSPACE_CREATED", "WORKSPACE_UPDATED", "WORKSPACE_STATUS_CHANGED",
            "DEPARTMENT_CREATED", "DEPARTMENT_UPDATED", "DEPARTMENT_STATUS_CHANGED", "DEPARTMENT_HEAD_CHANGED",
            "EMPLOYEE_SUSPENDED", "EMPLOYEE_ACTIVATED", "EMPLOYEE_ROLE_CHANGED");
    private static final JsonMapper JSON = JsonMapper.builder().build();

    private final ActivityLogRepo activityLogRepo;
    private final ProjectRepo projectRepo;
    private final ProjectMemberRepo projectMemberRepo;
    private final WorkItemRepo workItemRepo;
    private final SprintRepo sprintRepo;
    private final EmployeeRepo employeeRepo;
    private final DepartmentRepo departmentRepo;
    private final WorkspaceRepo workspaceRepo;
    private final EmployeeWorkspaceRepo employeeWorkspaceRepo;
    private final ProjectService projectService;
    private final ProjectMemberService memberService;
    private final WorkItemService workItemService;
    private final SprintService sprintService;
    private final DepartmentAdminService departmentService;
    private final WorkspaceAdminService workspaceService;
    private final EmployeeLifecycleService lifecycleService;
    private final ProjectPermissionService permissions;
    private final ProjectActivity activity;
    private final ProjectNotifier notifier;
    private final AuthenticatedEmployeeDetails authEmpDetails;

    public RollbackService(ActivityLogRepo activityLogRepo, ProjectRepo projectRepo, ProjectMemberRepo projectMemberRepo,
                           WorkItemRepo workItemRepo, SprintRepo sprintRepo, EmployeeRepo employeeRepo, DepartmentRepo departmentRepo, WorkspaceRepo workspaceRepo,
                           EmployeeWorkspaceRepo employeeWorkspaceRepo, ProjectService projectService, ProjectMemberService memberService,
                           WorkItemService workItemService, SprintService sprintService, DepartmentAdminService departmentService, WorkspaceAdminService workspaceService,
                           EmployeeLifecycleService lifecycleService, ProjectPermissionService permissions, ProjectActivity activity,
                           ProjectNotifier notifier, AuthenticatedEmployeeDetails authEmpDetails) {
        this.activityLogRepo = activityLogRepo;
        this.projectRepo = projectRepo;
        this.projectMemberRepo = projectMemberRepo;
        this.workItemRepo = workItemRepo;
        this.sprintRepo = sprintRepo;
        this.employeeRepo = employeeRepo;
        this.departmentRepo = departmentRepo;
        this.workspaceRepo = workspaceRepo;
        this.employeeWorkspaceRepo = employeeWorkspaceRepo;
        this.projectService = projectService;
        this.memberService = memberService;
        this.workItemService = workItemService;
        this.sprintService = sprintService;
        this.departmentService = departmentService;
        this.workspaceService = workspaceService;
        this.lifecycleService = lifecycleService;
        this.permissions = permissions;
        this.activity = activity;
        this.notifier = notifier;
        this.authEmpDetails = authEmpDetails;
    }

    // ── Which entries ─────────────────────────────────────────────────────────

    /** What the audit log shows. Whether the thing was changed again is only checked when somebody tries. */
    static RollbackDTO state(ActivityLog log, ActivityLog undoneBy, boolean allowed, LocalDateTime now) {
        LocalDateTime until = log.getTimestamp().plus(WINDOW);
        if (undoneBy != null) {
            return new RollbackDTO("DONE", null, undoneBy.getActorEmpId(), undoneBy.getTimestamp());
        }
        if (!SUPPORTED.contains(log.getAction())) {
            return new RollbackDTO("NOT_SUPPORTED", null, null, null);
        }
        if (!now.isBefore(until)) {
            return new RollbackDTO("LOCKED", until, null, null);
        }
        return new RollbackDTO(allowed ? "POSSIBLE" : "NOT_ALLOWED", until, null, null);
    }

    /** Workspaces, departments and roles are managed by a Super-Admin, so an Admin cannot undo these. */
    static boolean needsSuperAdmin(ActivityLog log) {
        return ProjectActivity.WORKSPACE.equals(log.getEntityType()) || ProjectActivity.DEPARTMENT.equals(log.getEntityType()) || "EMPLOYEE_ROLE_CHANGED".equals(log.getAction());
    }

    // READ_COMMITTED: what is read after the lock must be the newest state
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void rollBack(Long entryId) {
        Employee actor = authEmpDetails.getAuthEmployeeDetails();
        ActivityLog log = activityLogRepo.findById(entryId)
                .orElseThrow(() -> new AuditEntryNotFoundException("Audit log entry not found"));
        Project project = log.getProjectId() == 0 ? null : projectRepo.findById(log.getProjectId())
                .orElseThrow(() -> new AuditEntryNotFoundException("Audit log entry not found"));
        authorize(actor, log, project);
        if (project != null) {
            permissions.lockProject(project);
        } else if (ProjectActivity.WORKSPACE.equals(log.getEntityType())) {
            workspaceRepo.findByIdForUpdate(log.getWorkspaceId());
        } else if (log.getWorkspaceId() != null) {
            departmentRepo.findByIdForUpdate(departmentId(log));
        }
        if (activityLogRepo.existsByRollbackOf(entryId)) {
            throw new RollbackNotPossibleException("This action was already rolled back");
        }
        if (!SUPPORTED.contains(log.getAction())) {
            throw new RollbackNotPossibleException("This kind of action cannot be rolled back");
        }
        if (!LocalDateTime.now().isBefore(log.getTimestamp().plus(WINDOW))) {
            throw new RollbackNotPossibleException("This action is locked, because it is more than 24 hours old");
        }

        switch (log.getEntityType()) {
            case ProjectActivity.PROJECT -> undoProject(actor, log, project);
            case ProjectActivity.PROJECT_MEMBER -> undoMember(log);
            case ProjectActivity.WORK_ITEM -> undoItem(actor, log, project);
            case ProjectActivity.SPRINT -> undoSprint(actor, log, project);
            case ProjectActivity.WORKSPACE -> undoWorkspace(log);
            case ProjectActivity.DEPARTMENT -> undoDepartment(log);
            case ProjectActivity.EMPLOYEE -> undoEmployee(log);
            default -> throw new RollbackNotPossibleException("This kind of action cannot be rolled back");
        }

        activityLogRepo.flush();
        ActivityLog done = (ProjectActivity.DEPARTMENT.equals(log.getEntityType())
                ? activityLogRepo.findFirstByWorkspaceIdAndDeptIdAndEntityTypeOrderByIdDesc(log.getWorkspaceId(), log.getDeptId(), log.getEntityType())
                : activityLogRepo.findFirstByProjectIdAndEntityTypeAndEntityIdOrderByIdDesc(log.getProjectId(), log.getEntityType(), log.getEntityId()))
                .filter(entry -> entry.getId() > entryId).orElseThrow(() -> new RollbackNotPossibleException("There is nothing to roll back"));
        done.setRollbackOf(entryId);
        activityLogRepo.saveAndFlush(done);
    }

    private void authorize(Employee actor, ActivityLog log, Project project) {
        boolean allowed = project != null ? permissions.hasOversight(actor, project) : "Super-Admin".equals(actor.getRole())
                || "Admin".equals(actor.getRole()) && log.getWorkspaceId() != null
                && employeeWorkspaceRepo.isAssignedToWorkspaceAndDepartment(actor.getEmpId(), log.getWorkspaceId(), log.getDeptId()) > 0;
        if (!allowed || needsSuperAdmin(log) && !"Super-Admin".equals(actor.getRole())) {
            throw new AccessDeniedException("Only an Admin of the department or a Super-Admin can roll back an action");
        }
    }

    // ── Projects ──────────────────────────────────────────────────────────────

    private void undoProject(Employee actor, ActivityLog log, Project project) {
        Long id = project.getProjectId();
        switch (log.getAction()) {
            case "PROJECT_CREATED" -> {
                expect("DRAFT", project.getStatus());
                projectService.updateProjectStatus(id, "CANCELLED");
            }
            case "PROJECT_STATUS_CHANGED" -> {
                expect(log.getNewValue(), project.getStatus());
                String back = log.getOldValue();
                if ("ACTIVE".equals(back) && permissions.departmentInactive(project)) {
                    throw new DepartmentIsInactiveException("The department or workspace of this project is inactive");
                }
                if (!"ACTIVE".equals(back) && sprintRepo.existsByProjectProjectIdAndState(id, SprintState.ACTIVE)) {
                    throw new ActiveSprintBlocksClosingException("Complete or cancel the active sprint first");
                }
                // Completing filled in the day, unless somebody had entered another one before
                if ("COMPLETED".equals(log.getNewValue()) && log.getTimestamp().toLocalDate().equals(project.getActualCompletionDate())) {
                    project.setActualCompletionDate(null);
                }
                project.setStatus(back);
                projectRepo.save(project);
                activity.record(id, ProjectActivity.PROJECT, id, "PROJECT_STATUS_CHANGED", actor,
                        actor.getEmpId() + " changed the project status from " + log.getNewValue() + " to " + back, log.getNewValue(), back);
            }
            default -> {
                permissions.lockOpenProject(project);
                Map<String, String> old = previous(log, Map.of("name", text(project.getName()), "description", text(project.getDescription()),
                        "startDate", text(project.getStartDate()), "targetEndDate", text(project.getTargetEndDate()),
                        "actualCompletionDate", text(project.getActualCompletionDate())));
                Changes changes = new Changes();
                if (old.containsKey("name")) {
                    changes.add("name", project.getName(), old.get("name"));
                    project.setName(old.get("name"));
                }
                if (old.containsKey("description")) {
                    changes.add("description", project.getDescription(), old.get("description"));
                    project.setDescription(old.get("description"));
                }
                if (old.containsKey("startDate")) {
                    changes.add("startDate", project.getStartDate(), date(old.get("startDate")));
                    project.setStartDate(date(old.get("startDate")));
                }
                if (old.containsKey("targetEndDate")) {
                    changes.add("targetEndDate", project.getTargetEndDate(), date(old.get("targetEndDate")));
                    project.setTargetEndDate(date(old.get("targetEndDate")));
                }
                if (old.containsKey("actualCompletionDate")) {
                    changes.add("actualCompletionDate", project.getActualCompletionDate(), date(old.get("actualCompletionDate")));
                    project.setActualCompletionDate(date(old.get("actualCompletionDate")));
                }
                ProjectService.validateDates(project.getStartDate(), project.getTargetEndDate());
                ProjectService.validateCompletionDate(project.getStartDate(), project.getActualCompletionDate());
                projectRepo.save(project);
                activity.recordEdit(id, ProjectActivity.PROJECT, id, "PROJECT_UPDATED", actor, "the project", changes);
            }
        }
    }

    private void undoMember(ActivityLog log) {
        ProjectMember member = projectMemberRepo.findByIdAndProjectProjectId(log.getEntityId(), log.getProjectId())
                .orElseThrow(() -> new ProjectMemberNotFoundException("Project member not found"));
        permissions.reload(member);
        boolean removed = "REMOVED".equalsIgnoreCase(member.getStatus());
        if ("MEMBER_REMOVED".equals(log.getAction())) {
            expect(true, removed);
            memberService.addMember(log.getProjectId(), new AddProjectMemberRequestDTO(member.getEmployee().getEmpId(), log.getOldValue()));
            return;
        }
        expect(false, removed);
        expect(log.getNewValue(), member.getRole().name());
        if ("MEMBER_ADDED".equals(log.getAction())) {
            memberService.removeMember(log.getProjectId(), member.getId());
        } else {
            memberService.updateMemberRole(log.getProjectId(), member.getId(), new UpdateMemberRoleRequestDTO(log.getOldValue()));
        }
    }

    // ── Work items ────────────────────────────────────────────────────────────

    private void undoItem(Employee actor, ActivityLog log, Project project) {
        permissions.lockOpenProject(project);
        Long projectId = project.getProjectId();
        WorkItem item = workItemRepo.findByIdAndProjectProjectId(log.getEntityId(), projectId)
                .orElseThrow(() -> new WorkItemNotFoundException("Work item not found"));
        permissions.reload(item);
        switch (log.getAction()) {
            case "ITEM_CREATED" -> {
                if (item.getStatus().isFinished()) {
                    throw new RollbackNotPossibleException("The item is already finished");
                }
                workItemService.updateStatus(projectId, item.getId(), new ChangeWorkItemStatusRequestDTO(WorkItemStatus.CANCELLED.name()));
            }
            case "ITEM_STATUS_CHANGED" -> undoItemStatus(actor, log, item);
            case "ITEM_ASSIGNED" -> {
                expect(log.getNewValue(), item.getAssignee() == null ? null : item.getAssignee().getEmpId());
                workItemService.assignWorkItem(projectId, item.getId(), new AssignWorkItemRequestDTO(log.getOldValue()));
            }
            case "ITEM_SPRINT_CHANGED" -> {
                expect(log.getNewValue(), item.getSprintId() == null ? null : item.getSprintId().toString());
                Long back = log.getOldValue() == null ? null : Long.valueOf(log.getOldValue());
                if (item.getStatus().isFinished()) {
                    throw new RollbackNotPossibleException("The item is finished, so it stays where it is");
                }
                if (back != null && closed(back)) {
                    throw new RollbackNotPossibleException("The earlier sprint is closed. Roll back the closing of the sprint instead");
                }
                sprintService.moveToSprint(actor, item, back);
            }
            default -> undoItemEdit(actor, log, item);
        }
    }

    private void undoItemStatus(Employee actor, ActivityLog log, WorkItem item) {
        expect(log.getNewValue(), item.getStatus().name());
        WorkItemStatus from = item.getStatus();
        WorkItemStatus back = WorkItemStatus.valueOf(log.getOldValue());
        if (!back.isFinished() && item.getSprintId() != null && closed(item.getSprintId())) {
            sprintService.moveToSprint(actor, item, null); // as when work is reopened
        }
        item.setStatus(back);
        WorkItem saved = workItemRepo.save(item);
        activity.record(log.getProjectId(), ProjectActivity.WORK_ITEM, item.getId(), "ITEM_STATUS_CHANGED", actor,
                actor.getEmpId() + " moved " + item.getItemKey() + " from " + from + " to " + back, from.name(), back.name());
        notifier.statusChanged(actor, saved);
    }

    private void undoItemEdit(Employee actor, ActivityLog log, WorkItem item) {
        String parentKey = item.getParent() == null ? null : item.getParent().getItemKey();
        Map<String, Optional<String>> now = new HashMap<>();
        now.put("title", text(item.getTitle()));
        now.put("description", text(item.getDescription()));
        now.put("priority", text(item.getPriority()));
        now.put("estimationPoints", text(item.getEstimationPoints()));
        now.put("parent", text(parentKey));
        now.put("acceptanceCriteria", text(item.getAcceptanceCriteria()));
        now.put("startDate", text(item.getStartDate()));
        now.put("dueDate", text(item.getDueDate()));
        Map<String, String> old = previous(log, now);
        Changes changes = new Changes();
        for (Map.Entry<String, String> field : old.entrySet()) {
            String value = field.getValue();
            switch (field.getKey()) {
                case "title" -> {
                    changes.add("title", item.getTitle(), value);
                    item.setTitle(value);
                }
                case "description" -> {
                    changes.add("description", item.getDescription(), value);
                    item.setDescription(value);
                }
                case "priority" -> {
                    changes.add("priority", item.getPriority(), WorkItemPriority.valueOf(value));
                    item.setPriority(WorkItemPriority.valueOf(value));
                }
                case "estimationPoints" -> {
                    Integer points = value == null ? null : Integer.valueOf(value);
                    changes.add("estimationPoints", item.getEstimationPoints(), points);
                    item.setEstimationPoints(points);
                }
                case "parent" -> {
                    WorkItem parent = value == null ? null : workItemRepo.findByProjectProjectIdAndItemKey(log.getProjectId(), value)
                            .orElseThrow(() -> new WorkItemNotFoundException("Parent work item not found"));
                    workItemService.validateHierarchy(item.getType(), parent, item.getId());
                    changes.add("parent", parentKey, value);
                    item.setParent(parent);
                }
                case "acceptanceCriteria" -> {
                    changes.add("acceptanceCriteria", item.getAcceptanceCriteria(), value);
                    item.setAcceptanceCriteria(value);
                }
                case "startDate" -> {
                    changes.add("startDate", item.getStartDate(), date(value));
                    item.setStartDate(date(value));
                }
                case "dueDate" -> {
                    changes.add("dueDate", item.getDueDate(), date(value));
                    item.setDueDate(date(value));
                }
                default -> throw new RollbackNotPossibleException("This kind of action cannot be rolled back");
            }
        }
        WorkItemService.validateDates(item.getStartDate(), item.getDueDate());
        workItemRepo.save(item);
        activity.recordEdit(log.getProjectId(), ProjectActivity.WORK_ITEM, item.getId(), "ITEM_UPDATED", actor, item.getItemKey(), changes);
    }

    // ── Sprints ───────────────────────────────────────────────────────────────

    private boolean closed(Long sprintId) {
        return sprintRepo.findById(sprintId).map(s -> s.getState().isClosed()).orElse(true);
    }

    private void undoSprint(Employee actor, ActivityLog log, Project project) {
        permissions.lockOpenProject(project);
        Long projectId = project.getProjectId();
        Sprint sprint = sprintRepo.findByIdAndProjectProjectId(log.getEntityId(), projectId)
                .orElseThrow(() -> new SprintNotFoundException("Sprint not found"));
        permissions.reload(sprint);
        switch (log.getAction()) {
            case "SPRINT_CREATED" -> {
                expect(SprintState.PLANNED, sprint.getState());
                sprintService.cancelSprint(projectId, sprint.getId());
            }
            case "SPRINT_STARTED" -> {
                expect(SprintState.ACTIVE, sprint.getState());
                reopen(actor, sprint, SprintState.PLANNED);
            }
            case "SPRINT_COMPLETED", "SPRINT_CANCELLED" -> undoSprintClosing(actor, log, sprint);
            default -> undoSprintEdit(actor, log, sprint);
        }
    }

    private void reopen(Employee actor, Sprint sprint, SprintState state) {
        String from = sprint.getState().name();
        sprint.setState(state);
        sprintRepo.save(sprint);
        activity.record(sprint.getProject().getProjectId(), ProjectActivity.SPRINT, sprint.getId(), "SPRINT_REOPENED", actor,
                actor.getEmpId() + " moved sprint " + sprint.getName() + " back from " + from + " to " + state, from, state.name());
    }

    /** Closing moved the unfinished items away just before its own entry was written. They come back, unless somebody moved them again. */
    private void undoSprintClosing(Employee actor, ActivityLog log, Sprint sprint) {
        expect(log.getAction(), "SPRINT_" + sprint.getState());
        Long projectId = log.getProjectId();
        SprintState before = activityLogRepo.findFirstByEntityTypeAndEntityIdAndActionInAndIdLessThanOrderByIdDesc(
                ProjectActivity.SPRINT, sprint.getId(), List.of("SPRINT_STARTED", "SPRINT_REOPENED"), log.getId())
                .map(entry -> SprintState.valueOf(entry.getNewValue())).orElse(SprintState.PLANNED);
        if (before == SprintState.ACTIVE && sprintRepo.existsByProjectProjectIdAndState(projectId, SprintState.ACTIVE)) {
            throw new ActiveSprintExistsException("Project already has an active sprint. Complete or cancel it first");
        }
        String sprintId = sprint.getId().toString();
        List<ActivityLog> moved = activityLogRepo.findTop500ByProjectIdAndIdLessThanOrderByIdDesc(projectId, log.getId()).stream()
                .takeWhile(e -> "ITEM_SPRINT_CHANGED".equals(e.getAction()) && sprintId.equals(e.getOldValue()) && e.getActorEmpId().equals(log.getActorEmpId())
                        && !e.getTimestamp().isBefore(log.getTimestamp().minusMinutes(1))).toList();
        reopen(actor, sprint, before);
        for (ActivityLog entry : moved) {
            WorkItem item = workItemRepo.findByIdAndProjectProjectId(entry.getEntityId(), projectId).orElse(null);
            if (item != null && !item.getStatus().isFinished()
                    && Objects.equals(entry.getNewValue(), item.getSprintId() == null ? null : item.getSprintId().toString())) {
                sprintService.moveToSprint(actor, item, sprint.getId());
            }
        }
        notifier.sprintChanged(actor, sprint.getProject(), sprint.getName(), "reopened");
    }

    private void undoSprintEdit(Employee actor, ActivityLog log, Sprint sprint) {
        if (sprint.getState().isClosed()) {
            throw new RollbackNotPossibleException("The sprint is closed");
        }
        Map<String, String> old = previous(log, Map.of("name", text(sprint.getName()), "goal", text(sprint.getGoal()),
                "startDate", text(sprint.getStartDate()), "endDate", text(sprint.getEndDate())));
        Changes changes = new Changes();
        if (old.containsKey("name")) {
            changes.add("name", sprint.getName(), old.get("name"));
            sprint.setName(old.get("name"));
        }
        if (old.containsKey("goal")) {
            changes.add("goal", sprint.getGoal(), old.get("goal"));
            sprint.setGoal(old.get("goal"));
        }
        if (old.containsKey("startDate")) {
            changes.add("startDate", sprint.getStartDate(), date(old.get("startDate")));
            sprint.setStartDate(date(old.get("startDate")));
        }
        if (old.containsKey("endDate")) {
            changes.add("endDate", sprint.getEndDate(), date(old.get("endDate")));
            sprint.setEndDate(date(old.get("endDate")));
        }
        if (sprint.getEndDate().isBefore(sprint.getStartDate())) {
            throw new IllegalArgumentException("Sprint end date must be on or after start date");
        }
        sprintRepo.save(sprint);
        activity.recordEdit(log.getProjectId(), ProjectActivity.SPRINT, sprint.getId(), "SPRINT_UPDATED", actor, "sprint " + sprint.getName(), changes);
    }

    // ── Workspaces ────────────────────────────────────────────────────────────

    private void undoWorkspace(ActivityLog log) {
        int id = log.getWorkspaceId();
        Workspace workspace = workspaceRepo.findById(id).orElseThrow(() -> new WorkspaceNotFound("Workspace not found"));
        permissions.reload(workspace);
        switch (log.getAction()) {
            case "WORKSPACE_CREATED" -> {
                expect("Active", WorkspaceAdminService.status(workspace));
                workspaceService.changeStatus(id, "Inactive");
            }
            case "WORKSPACE_STATUS_CHANGED" -> {
                expect(log.getNewValue(), WorkspaceAdminService.status(workspace));
                workspaceService.changeStatus(id, log.getOldValue());
            }
            default -> {
                Map<String, Optional<String>> now = new HashMap<>();
                now.put("name", text(workspace.getWorkspaceName()));
                now.put("city", text(workspace.getCity()));
                now.put("state", text(workspace.getState()));
                now.put("country", text(workspace.getCountry()));
                now.put("address", text(workspace.getAddress()));
                now.put("headquarters", text(workspace.getHeadquartersName()));
                Map<String, String> old = previous(log, now);
                now.forEach((field, value) -> {
                    if (!old.containsKey(field)) { // a field that was empty before is there with null
                        old.put(field, value.orElse(null));
                    }
                });
                if (old.get("name") == null) {
                    throw new RollbackNotPossibleException("The workspace had no name before, and needs one");
                }
                workspaceService.updateWorkspace(id, new SaveWorkspaceRequestDTO(old.get("name"), old.get("city"), old.get("state"), old.get("country"), old.get("address"), old.get("headquarters")));
            }
        }
    }

    // ── Departments and people ────────────────────────────────────────────────

    private static DepartmentWorkspace departmentId(ActivityLog log) {
        DepartmentWorkspace id = new DepartmentWorkspace();
        id.setWId(log.getWorkspaceId());
        id.setDeptId(log.getDeptId());
        return id;
    }

    private void undoDepartment(ActivityLog log) {
        Department department = departmentRepo.findById(departmentId(log))
                .orElseThrow(() -> new DepartmentNotFoundException("Department not found"));
        permissions.reload(department);
        int workspace = log.getWorkspaceId();
        String id = log.getDeptId();
        String status = "Active".equalsIgnoreCase(department.getStatus()) ? "Active" : "Inactive";
        switch (log.getAction()) {
            case "DEPARTMENT_CREATED" -> {
                expect("Active", status);
                departmentService.changeStatus(workspace, id, "Inactive");
            }
            case "DEPARTMENT_STATUS_CHANGED" -> {
                expect(log.getNewValue(), status);
                departmentService.changeStatus(workspace, id, log.getOldValue());
            }
            case "DEPARTMENT_HEAD_CHANGED" -> {
                expect(log.getNewValue(), department.getDepartmentHead() == null ? null : department.getDepartmentHead().getEmpId());
                if (log.getOldValue() == null) {
                    departmentService.clearDepartmentHead(workspace, id);
                } else {
                    departmentService.assignDepartmentHead(workspace, id, log.getOldValue());
                }
            }
            default -> {
                Map<String, String> old = previous(log, Map.of("name", text(department.getDeptName()), "capacity", text(department.getCapacity()),
                        "budget", text(DepartmentAdminService.money(department.getBudget()))));
                String name = old.getOrDefault("name", department.getDeptName());
                String capacity = old.containsKey("capacity") ? old.get("capacity") : String.valueOf(department.getCapacity());
                if (name == null || capacity == null || "null".equals(capacity)) {
                    throw new RollbackNotPossibleException("The department had no name or capacity before, and needs both");
                }
                BigDecimal budget = !old.containsKey("budget") ? department.getBudget() : old.get("budget") == null ? null : new BigDecimal(old.get("budget"));
                departmentService.updateDepartment(workspace, id, new SaveDepartmentRequestDTO(name, Integer.valueOf(capacity), budget));
            }
        }
    }

    private void undoEmployee(ActivityLog log) {
        Employee employee = employeeRepo.findById(log.getEntityId())
                .orElseThrow(() -> new EmployeeNotFoundException("Employee not found"));
        permissions.reload(employee);
        if ("EMPLOYEE_ROLE_CHANGED".equals(log.getAction())) {
            expect(log.getNewValue(), employee.getRole());
            lifecycleService.changeRole(employee.getEmpId(), log.getOldValue());
            return;
        }
        expect(log.getNewValue(), employee.getEmployeeStatus());
        if ("EMPLOYEE_SUSPENDED".equals(log.getAction())) {
            lifecycleService.employeeActivation(employee.getEmpId());
        } else {
            lifecycleService.employeeSuspensionService(employee.getEmpId());
        }
    }

    // ── Values ────────────────────────────────────────────────────────────────

    private static void expect(Object after, Object now) {
        if (!Objects.equals(after, now)) {
            throw new RollbackNotPossibleException("This was changed again in the meantime. Roll back the newer action first");
        }
    }

    /** The values before an edit, after checking that the edited fields still have the values it gave them. */
    private static Map<String, String> previous(ActivityLog log, Map<String, Optional<String>> now) {
        Map<String, String> after = fields(log.getNewValue());
        Map<String, String> before = fields(log.getUndoValue() == null ? log.getOldValue() : log.getUndoValue());
        after.forEach((field, value) -> expect(value, now.getOrDefault(field, Optional.empty()).orElse(null)));
        if (log.getUndoValue() == null && before.values().stream().anyMatch(v -> v != null && v.length() > 500)) {
            throw new RollbackNotPossibleException("The full text was not recorded at the time of this action");
        }
        return before;
    }

    private static Map<String, String> fields(String json) {
        return JSON.readValue(json, new TypeReference<LinkedHashMap<String, String>>() {});
    }

    private static Optional<String> text(Object value) {
        return Optional.ofNullable(Changes.text(value));
    }

    private static LocalDate date(String value) {
        return value == null ? null : LocalDate.parse(value);
    }
}
