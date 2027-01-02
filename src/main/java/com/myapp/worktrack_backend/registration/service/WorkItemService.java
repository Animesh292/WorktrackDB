package com.myapp.worktrack_backend.registration.service;

import org.springframework.transaction.annotation.Isolation;
import java.util.Set;
import java.util.Objects;
import java.time.LocalDate;
import com.myapp.worktrack_backend.registration.event.Changes;
import com.myapp.worktrack_backend.registration.auth.AuthenticatedEmployeeDetails;
import com.myapp.worktrack_backend.registration.dto.*;
import com.myapp.worktrack_backend.registration.entity.*;
import com.myapp.worktrack_backend.registration.exceptionhandler.EmployeeNotFoundException;
import com.myapp.worktrack_backend.registration.exceptionhandler.InvalidHierarchyException;
import com.myapp.worktrack_backend.registration.exceptionhandler.InvalidWorkItemStatusTransitionException;
import com.myapp.worktrack_backend.registration.exceptionhandler.ProjectNotFoundException;
import com.myapp.worktrack_backend.registration.exceptionhandler.SprintNotFoundException;
import com.myapp.worktrack_backend.registration.exceptionhandler.WorkItemNotFoundException;
import com.myapp.worktrack_backend.registration.repository.EmployeeRepo;
import com.myapp.worktrack_backend.registration.repository.EmployeeWorkspaceRepo;
import com.myapp.worktrack_backend.registration.repository.ProjectRepo;
import com.myapp.worktrack_backend.registration.repository.SprintRepo;
import com.myapp.worktrack_backend.registration.repository.WorkItemRepo;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
public class WorkItemService {

    private final WorkItemRepo workItemRepo;
    private final ProjectRepo projectRepo;
    private final EmployeeRepo employeeRepo;
    private final EmployeeWorkspaceRepo employeeWorkspaceRepo;
    private final ProjectPermissionService projectPermissionService;
    private final AuthenticatedEmployeeDetails authEmpDetails;
    private final SprintRepo sprintRepo;
    private final ProjectActivity activity;
    private final ProjectNotifier notifier;

    public WorkItemService(WorkItemRepo workItemRepo,
                           ProjectRepo projectRepo,
                           EmployeeRepo employeeRepo,
                           EmployeeWorkspaceRepo employeeWorkspaceRepo,
                           ProjectPermissionService projectPermissionService,
                           AuthenticatedEmployeeDetails authEmpDetails,
                           SprintRepo sprintRepo,
                           ProjectActivity activity,
                           ProjectNotifier notifier) {
        this.workItemRepo = workItemRepo;
        this.projectRepo = projectRepo;
        this.employeeRepo = employeeRepo;
        this.employeeWorkspaceRepo = employeeWorkspaceRepo;
        this.projectPermissionService = projectPermissionService;
        this.authEmpDetails = authEmpDetails;
        this.sprintRepo = sprintRepo;
        this.activity = activity;
        this.notifier = notifier;
    }

    // ── CREATE ────────────────────────────────────────────────────────────────

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public WorkItemResponseDTO createWorkItem(Long projectId, CreateWorkItemRequestDTO request) {
        Employee actor = authEmpDetails.getAuthEmployeeDetails();
        Project project = getProjectOrThrow(projectId);

        projectPermissionService.assertPermission(actor, project, ProjectPermission.CREATE_WORK_ITEMS);
        projectPermissionService.lockOpenProject(project); // also makes the next item number unique
        validateDates(request.startDate(), request.dueDate());

        WorkItemType type = WorkItemType.valueOf(request.type());
        WorkItem parent = null;
        if (request.parentId() != null) {
            parent = workItemRepo.findByIdAndProjectProjectId(request.parentId(), projectId)
                    .orElseThrow(() -> new WorkItemNotFoundException("Parent work item not found with id: " + request.parentId()));
        }
        validateHierarchy(type, parent, null);

        Employee assignee = null;
        if (request.assigneeEmpId() != null && !request.assigneeEmpId().isBlank()) {
            projectPermissionService.assertPermission(actor, project, ProjectPermission.ASSIGN_WORK_ITEMS);
            assignee = resolveAndValidateAssignee(request.assigneeEmpId(), project);
        }

        if (request.sprintId() != null) {
            validateSprintPlacement(actor, project, request.sprintId());
        }

        WorkItemPriority priority = request.priority() != null ?
                WorkItemPriority.valueOf(request.priority()) : WorkItemPriority.MEDIUM;

        int nextNumber = workItemRepo.findMaxItemNumberByProjectId(projectId) + 1;
        String itemKey = project.getProjectKey() + "-" + nextNumber;

        WorkItem workItem = new WorkItem();
        workItem.setProject(project);
        workItem.setItemKey(itemKey);
        workItem.setItemNumber(nextNumber);
        workItem.setTitle(request.title());
        workItem.setDescription(request.description());
        workItem.setType(type);
        workItem.setStatus(WorkItemStatus.BACKLOG);
        workItem.setPriority(priority);
        workItem.setEstimationPoints(request.estimationPoints());
        workItem.setParent(parent);
        workItem.setAssignee(assignee);
        workItem.setReporterEmpId(actor.getEmpId());
        workItem.setSprintId(request.sprintId());
        workItem.setAcceptanceCriteria(request.acceptanceCriteria());
        workItem.setStartDate(request.startDate());
        workItem.setDueDate(request.dueDate());
        workItem.setBoardPosition(workItemRepo.findMaxBoardPositionByProjectId(projectId) + PLACE_GAP);

        WorkItem saved = workItemRepo.save(workItem);
        activity.record(projectId, ProjectActivity.WORK_ITEM, saved.getId(), "ITEM_CREATED", actor,
                actor.getEmpId() + " created " + itemKey, null, itemKey);
        if (assignee != null) {
            recordAssignment(actor, saved, null, assignee);
            notifier.assigned(actor, saved, null, assignee);
        }
        if (request.sprintId() != null) {
            activity.recordSprintChange(actor, saved, null, request.sprintId());
        }
        return WorkItemResponseDTO.fromEntity(saved);
    }

    // ── READ ──────────────────────────────────────────────────────────────────

    @Transactional(readOnly = true)
    public WorkItemResponseDTO getWorkItem(Long projectId, Long itemId) {
        Employee actor = authEmpDetails.getAuthEmployeeDetails();
        Project project = getProjectOrThrow(projectId);

        projectPermissionService.assertPermission(actor, project, ProjectPermission.VIEW_PROJECT);

        WorkItem item = workItemRepo.findByIdAndProjectProjectId(itemId, projectId)
                .orElseThrow(() -> new WorkItemNotFoundException("Work item not found with id: " + itemId));

        return WorkItemResponseDTO.fromEntity(item);
    }

    @Transactional(readOnly = true)
    public Page<WorkItemResponseDTO> getWorkItems(Long projectId, WorkItemFilter filter, Pageable pageable) {
        Employee actor = authEmpDetails.getAuthEmployeeDetails();
        Project project = getProjectOrThrow(projectId);
        projectPermissionService.assertPermission(actor, project, ProjectPermission.VIEW_PROJECT);

        Specification<WorkItem> inProject = (root, query, cb) -> cb.equal(root.get("project").get("projectId"), projectId);
        Page<WorkItem> items = workItemRepo.findAll(inProject.and(filter.toSpecification()), pageable);
        Map<Long, WorkItemRepo.Parts> parts = new HashMap<>();
        if (items.hasContent()) {
            workItemRepo.countParts(items.map(WorkItem::getId).toList()).forEach(p -> parts.put(p.getParentId(), p));
        }
        return items.map(item -> {
            WorkItemRepo.Parts own = parts.get(item.getId());
            return WorkItemResponseDTO.fromEntity(item, own == null ? 0 : (int) own.getTotal(), own == null ? 0 : (int) own.getDone());
        });
    }

    @Transactional(readOnly = true)
    public Page<WorkItemResponseDTO> getBacklog(Long projectId, Pageable pageable) {
        Employee actor = authEmpDetails.getAuthEmployeeDetails();
        Project project = getProjectOrThrow(projectId);

        projectPermissionService.assertPermission(actor, project, ProjectPermission.VIEW_PROJECT);

        return workItemRepo.findByProjectProjectIdAndSprintIdIsNull(projectId, pageable)
                .map(WorkItemResponseDTO::fromEntity);
    }

    @Transactional(readOnly = true)
    public List<WorkItemResponseDTO> getChildren(Long projectId, Long parentId) {
        Employee actor = authEmpDetails.getAuthEmployeeDetails();
        Project project = getProjectOrThrow(projectId);

        projectPermissionService.assertPermission(actor, project, ProjectPermission.VIEW_PROJECT);

        // Verify parent belongs to project
        workItemRepo.findByIdAndProjectProjectId(parentId, projectId)
                .orElseThrow(() -> new WorkItemNotFoundException("Parent work item not found with id: " + parentId));

        return workItemRepo.findByParentId(parentId).stream()
                .map(WorkItemResponseDTO::fromEntity)
                .toList();
    }

    // ── UPDATE ────────────────────────────────────────────────────────────────

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public WorkItemResponseDTO updateWorkItem(Long projectId, Long itemId, UpdateWorkItemRequestDTO request) {
        Employee actor = authEmpDetails.getAuthEmployeeDetails();
        Project project = getProjectOrThrow(projectId);
        WorkItem item = lockForChange(actor, project, itemId, ProjectPermission.UPDATE_OWN_WORK_ITEMS);

        Set<String> clear = request.clear() == null ? Set.of() : request.clear();
        String title = request.title() != null && !request.title().isBlank() ? request.title() : item.getTitle();
        String description = value("description", request.description(), item.getDescription(), clear);
        WorkItemPriority priority = request.priority() != null && !request.priority().isBlank() ?
                WorkItemPriority.valueOf(request.priority()) : item.getPriority();
        Integer points = value("estimationPoints", request.estimationPoints(), item.getEstimationPoints(), clear);
        String criteria = value("acceptanceCriteria", request.acceptanceCriteria(), item.getAcceptanceCriteria(), clear);
        LocalDate start = value("startDate", request.startDate(), item.getStartDate(), clear);
        LocalDate due = value("dueDate", request.dueDate(), item.getDueDate(), clear);
        WorkItem newParent = clear.contains("parentId") ? null : item.getParent();
        if (request.parentId() != null) {
            newParent = workItemRepo.findByIdAndProjectProjectId(request.parentId(), projectId)
                    .orElseThrow(() -> new WorkItemNotFoundException("Parent work item not found with id: " + request.parentId()));
            validateHierarchy(item.getType(), newParent, item.getId());
        }

        Changes dates = new Changes().add("startDate", item.getStartDate(), start).add("dueDate", item.getDueDate(), due);
        if (!dates.isEmpty()) {
            validateDates(start, due);
        }
        Changes changes = new Changes()
                .add("title", item.getTitle(), title)
                .add("description", item.getDescription(), description)
                .add("priority", item.getPriority(), priority)
                .add("estimationPoints", item.getEstimationPoints(), points)
                .add("parent", item.getParent() == null ? null : item.getParent().getItemKey(), newParent == null ? null : newParent.getItemKey())
                .add("acceptanceCriteria", item.getAcceptanceCriteria(), criteria)
                .add("startDate", item.getStartDate(), start)
                .add("dueDate", item.getDueDate(), due);

        item.setTitle(title);
        item.setDescription(description);
        item.setPriority(priority);
        item.setEstimationPoints(points);
        item.setParent(newParent);
        item.setAcceptanceCriteria(criteria);
        item.setStartDate(start);
        item.setDueDate(due);
        WorkItem saved = workItemRepo.save(item);
        activity.recordEdit(projectId, ProjectActivity.WORK_ITEM, itemId, "ITEM_UPDATED", actor, item.getItemKey(), changes);
        return WorkItemResponseDTO.fromEntity(saved);
    }

    /** Free room between two neighbours, so that most moves write one row. */
    private static final long PLACE_GAP = 1L << 16;

    /**
     * Puts an item directly before or after another one of the project. There is one order per project: the board shows
     * it per status and the plan per sprint, so the two never contradict each other. It is not in the audit log, because
     * nothing about the work changes.
     */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void placeWorkItem(Long projectId, Long itemId, PlaceWorkItemRequestDTO request) {
        Employee actor = authEmpDetails.getAuthEmployeeDetails();
        Project project = getProjectOrThrow(projectId);
        projectPermissionService.assertPermission(actor, project, ProjectPermission.MANAGE_BACKLOG);
        if ((request.beforeItemId() == null) == (request.afterItemId() == null)) {
            throw new IllegalArgumentException("Give either beforeItemId or afterItemId");
        }
        Long neighbour = request.beforeItemId() != null ? request.beforeItemId() : request.afterItemId();
        if (neighbour.equals(itemId)) {
            throw new IllegalArgumentException("An item cannot be placed next to itself");
        }
        projectPermissionService.lockOpenProject(project);
        getItemOrThrow(projectId, itemId);
        getItemOrThrow(projectId, neighbour);

        List<WorkItemRepo.Place> others = workItemRepo.findPlaces(projectId).stream().filter(p -> !p.getId().equals(itemId)).toList();
        int index = 0;
        while (!others.get(index).getId().equals(neighbour)) {
            index++;
        }
        if (request.afterItemId() != null) {
            index++;
        }
        long next = index < others.size() ? others.get(index).getPosition() : others.get(others.size() - 1).getPosition() + 2 * PLACE_GAP;
        long previous = index > 0 ? others.get(index - 1).getPosition() : next - 2 * PLACE_GAP;
        if (next - previous >= 2) {
            workItemRepo.setBoardPosition(itemId, previous + (next - previous) / 2);
            return;
        }
        // No room, or nobody has arranged this project yet
        List<Long> order = new ArrayList<>(others.stream().map(WorkItemRepo.Place::getId).toList());
        order.add(index, itemId);
        for (int i = 0; i < order.size(); i++) {
            workItemRepo.setBoardPosition(order.get(i), (i + 1) * PLACE_GAP);
        }
    }

    private static <T> T value(String field, T requested, T current, Set<String> clear) {
        if (requested != null) {
            return requested;
        }
        return clear.contains(field) ? null : current;
    }

    /**
     * The assignee moves an item up to IN_REVIEW. Completing it, or reopening a completed one, needs REVIEW_WORK.
     * Cancelling, and everything on other people's items, needs UPDATE_ANY_WORK_ITEMS.
     */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public WorkItemResponseDTO updateStatus(Long projectId, Long itemId, ChangeWorkItemStatusRequestDTO request) {
        Employee actor = authEmpDetails.getAuthEmployeeDetails();
        Project project = getProjectOrThrow(projectId);
        WorkItem item = lockForChange(actor, project, itemId, ProjectPermission.CHANGE_WORK_ITEM_STATUS);

        WorkItemStatus oldStatus = item.getStatus();
        WorkItemStatus nextStatus = WorkItemStatus.valueOf(request.newStatus());
        if (oldStatus == nextStatus) {
            return WorkItemResponseDTO.fromEntity(item);
        }
        if (oldStatus == WorkItemStatus.COMPLETED || nextStatus == WorkItemStatus.COMPLETED) {
            projectPermissionService.assertPermission(actor, project, ProjectPermission.REVIEW_WORK);
        }
        if (oldStatus == WorkItemStatus.CANCELLED || nextStatus == WorkItemStatus.CANCELLED) {
            projectPermissionService.assertPermission(actor, project, ProjectPermission.UPDATE_ANY_WORK_ITEMS);
        }
        if (!oldStatus.canTransitionTo(nextStatus)) {
            throw new InvalidWorkItemStatusTransitionException(String.format(
                    "Invalid status transition from '%s' to '%s'", oldStatus, nextStatus
            ));
        }

        item.setStatus(nextStatus);
        if (oldStatus.isFinished() && !nextStatus.isFinished() && item.getSprintId() != null
                && sprintRepo.findById(item.getSprintId()).map(s -> s.getState().isClosed()).orElse(false)) {
            activity.recordSprintChange(actor, item, item.getSprintId(), null);
            item.setSprintId(null); // reopened work is planned again, its old sprint is over
        }
        WorkItem saved = workItemRepo.save(item);
        activity.record(projectId, ProjectActivity.WORK_ITEM, itemId, "ITEM_STATUS_CHANGED", actor,
                actor.getEmpId() + " moved " + item.getItemKey() + " from " + oldStatus + " to " + nextStatus, oldStatus.name(), nextStatus.name());
        notifier.statusChanged(actor, saved);
        return WorkItemResponseDTO.fromEntity(saved);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public WorkItemResponseDTO assignWorkItem(Long projectId, Long itemId, AssignWorkItemRequestDTO request) {
        Employee actor = authEmpDetails.getAuthEmployeeDetails();
        Project project = getProjectOrThrow(projectId);
        projectPermissionService.assertPermission(actor, project, ProjectPermission.ASSIGN_WORK_ITEMS);
        projectPermissionService.lockOpenProject(project);
        WorkItem item = getItemOrThrow(projectId, itemId);

        Employee oldAssignee = item.getAssignee();
        Employee newAssignee = request.assigneeEmpId() == null || request.assigneeEmpId().isBlank() ? null
                : resolveAndValidateAssignee(request.assigneeEmpId(), project);
        if (Objects.equals(empId(oldAssignee), empId(newAssignee))) {
            return WorkItemResponseDTO.fromEntity(item);
        }

        item.setAssignee(newAssignee);
        WorkItem saved = workItemRepo.save(item);
        recordAssignment(actor, saved, oldAssignee, newAssignee);
        notifier.assigned(actor, saved, oldAssignee, newAssignee);
        return WorkItemResponseDTO.fromEntity(saved);
    }

    /** Takes open items from someone who can no longer work on them. Call with the project locked. */
    public void unassignOpenItems(Employee actor, Project project, Employee formerAssignee) {
        for (WorkItem item : workItemRepo.findByProjectProjectIdAndAssigneeEmployeeIdAndStatusNotIn(
                project.getProjectId(), formerAssignee.getEmployeeId(), List.of(WorkItemStatus.COMPLETED, WorkItemStatus.CANCELLED))) {
            item.setAssignee(null);
            workItemRepo.save(item);
            recordAssignment(actor, item, formerAssignee, null);
        }
    }

    // ── VALIDATION & HELPERS ──────────────────────────────────────────────────

    private Project getProjectOrThrow(Long projectId) {
        return projectRepo.findById(projectId)
                .orElseThrow(() -> new ProjectNotFoundException("Project not found with id: " + projectId));
    }

    /**
     * Without UPDATE_ANY_WORK_ITEMS only the assignee may change an item. Having reported it is not enough.
     * The permission is checked before the project is locked and the item is read.
     */
    private WorkItem lockForChange(Employee actor, Project project, Long itemId, ProjectPermission ownItemPermission) {
        projectPermissionService.assertPermission(actor, project, ownItemPermission);
        projectPermissionService.lockOpenProject(project);
        WorkItem item = getItemOrThrow(project.getProjectId(), itemId);
        if (!actor.getEmpId().equals(empId(item.getAssignee()))) {
            projectPermissionService.assertPermission(actor, project, ProjectPermission.UPDATE_ANY_WORK_ITEMS);
        }
        return item;
    }

    private WorkItem getItemOrThrow(Long projectId, Long itemId) {
        return workItemRepo.findByIdAndProjectProjectId(itemId, projectId)
                .orElseThrow(() -> new WorkItemNotFoundException("Work item not found with id: " + itemId));
    }

    private void recordAssignment(Employee actor, WorkItem item, Employee from, Employee to) {
        activity.record(item.getProject().getProjectId(), ProjectActivity.WORK_ITEM, item.getId(), "ITEM_ASSIGNED", actor,
                to == null ? actor.getEmpId() + " unassigned " + item.getItemKey() : actor.getEmpId() + " assigned " + item.getItemKey() + " to " + to.getEmpId(),
                empId(from), empId(to));
    }

    private static String empId(Employee employee) {
        return employee == null ? null : employee.getEmpId();
    }

    static void validateDates(LocalDate start, LocalDate due) {
        if (start != null && due != null && due.isBefore(start)) {
            throw new IllegalArgumentException("Due date must be on or after the start date");
        }
    }

    /** Creating an item directly in a sprint follows the same rules as adding an existing item to it. */
    private void validateSprintPlacement(Employee actor, Project project, Long sprintId) {
        projectPermissionService.assertPermission(actor, project, ProjectPermission.MANAGE_SPRINTS);
        Sprint sprint = sprintRepo.findByIdAndProjectProjectId(sprintId, project.getProjectId())
                .orElseThrow(() -> new SprintNotFoundException("Sprint not found with id: " + sprintId));
        if (sprint.getState().isClosed()) {
            throw new IllegalArgumentException("Cannot add work items to a completed or cancelled sprint");
        }
    }

    private Employee resolveAndValidateAssignee(String empId, Project project) {
        Employee assignee = employeeRepo.findByEmpId(empId)
                .orElseThrow(() -> new EmployeeNotFoundException("Assignee employee not found with empId: " + empId));

        if (!"Active".equalsIgnoreCase(assignee.getEmployeeStatus())) {
            throw new IllegalArgumentException("Cannot assign work item to inactive employee: " + empId);
        }

        boolean inScope = employeeWorkspaceRepo.isAssignedToWorkspaceAndDepartment(
                assignee.getEmpId(),
                project.getWorkspace().getWId(),
                project.getDeptId()
        ) > 0;

        if (!inScope) {
            throw new IllegalArgumentException(String.format(
                    "Assignee '%s' does not belong to project workspace %d and department '%s'",
                    empId, project.getWorkspace().getWId(), project.getDeptId()
            ));
        }
        projectPermissionService.assertCanWorkOnItems(assignee, project);
        return assignee;
    }

    public void validateHierarchy(WorkItemType childType, WorkItem parent, Long currentItemId) {
        if (parent == null) {
            return;
        }

        if (currentItemId != null && currentItemId.equals(parent.getId())) {
            throw new InvalidHierarchyException("A work item cannot be its own parent");
        }

        WorkItemType parentType = parent.getType();

        switch (childType) {
            case MISSION -> throw new InvalidHierarchyException("MISSION is a top-level item and cannot have a parent");
            case CAPABILITY -> {
                if (parentType != WorkItemType.MISSION) {
                    throw new InvalidHierarchyException("CAPABILITY parent must be a MISSION, but got " + parentType);
                }
            }
            case USER_OUTCOME -> {
                if (parentType != WorkItemType.CAPABILITY && parentType != WorkItemType.MISSION) {
                    throw new InvalidHierarchyException("USER_OUTCOME parent must be a CAPABILITY or MISSION, but got " + parentType);
                }
            }
            case WORK_ITEM -> {
                if (parentType != WorkItemType.USER_OUTCOME && parentType != WorkItemType.CAPABILITY && parentType != WorkItemType.MISSION) {
                    throw new InvalidHierarchyException("WORK_ITEM parent must be a USER_OUTCOME, CAPABILITY or MISSION, but got " + parentType);
                }
            }
            case ACTION_STEP -> {
                if (parentType != WorkItemType.WORK_ITEM && parentType != WorkItemType.DEFECT && parentType != WorkItemType.USER_OUTCOME) {
                    throw new InvalidHierarchyException("ACTION_STEP parent must be a WORK_ITEM, DEFECT or USER_OUTCOME, but got " + parentType);
                }
            }
            case DEFECT -> {
                if (parentType != WorkItemType.CAPABILITY && parentType != WorkItemType.USER_OUTCOME && parentType != WorkItemType.WORK_ITEM) {
                    throw new InvalidHierarchyException("DEFECT parent must be a CAPABILITY, USER_OUTCOME or WORK_ITEM, but got " + parentType);
                }
            }
            case DISCOVERY -> {
                if (parentType != WorkItemType.MISSION && parentType != WorkItemType.CAPABILITY) {
                    throw new InvalidHierarchyException("DISCOVERY parent must be a MISSION or CAPABILITY, but got " + parentType);
                }
            }
            case ENHANCEMENT -> {
                if (parentType != WorkItemType.CAPABILITY && parentType != WorkItemType.USER_OUTCOME) {
                    throw new InvalidHierarchyException("ENHANCEMENT parent must be a CAPABILITY or USER_OUTCOME, but got " + parentType);
                }
            }
            case CHECKPOINT -> {
                if (parentType != WorkItemType.MISSION) {
                    throw new InvalidHierarchyException("CHECKPOINT parent must be a MISSION, but got " + parentType);
                }
            }
        }
    }
}
