package com.myapp.worktrack_backend.registration.service;

import com.myapp.worktrack_backend.registration.repository.ActivityLogRepo;
import com.myapp.worktrack_backend.registration.event.Changes;
import tools.jackson.databind.json.JsonMapper;
import java.util.Optional;
import java.util.Objects;
import java.util.Locale;
import java.util.LinkedHashSet;
import java.time.LocalDate;
import com.myapp.worktrack_backend.registration.auth.AuthenticatedEmployeeDetails;
import com.myapp.worktrack_backend.registration.dto.*;
import com.myapp.worktrack_backend.registration.entity.*;
import com.myapp.worktrack_backend.registration.exceptionhandler.ActiveSprintExistsException;
import com.myapp.worktrack_backend.registration.exceptionhandler.InvalidSprintStateTransitionException;
import com.myapp.worktrack_backend.registration.exceptionhandler.ProjectNotFoundException;
import com.myapp.worktrack_backend.registration.exceptionhandler.SprintNotFoundException;
import com.myapp.worktrack_backend.registration.exceptionhandler.WorkItemNotFoundException;
import com.myapp.worktrack_backend.registration.repository.ProjectRepo;
import com.myapp.worktrack_backend.registration.repository.SprintRepo;
import com.myapp.worktrack_backend.registration.repository.WorkItemRepo;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;

@Service
public class SprintService {
    private static final JsonMapper JSON = JsonMapper.builder().build();

    private final SprintRepo sprintRepo;
    private final ProjectRepo projectRepo;
    private final WorkItemRepo workItemRepo;
    private final ProjectPermissionService projectPermissionService;
    private final AuthenticatedEmployeeDetails authEmpDetails;
    private final ProjectActivity activity;
    private final ActivityLogRepo activityLogRepo;
    private final ProjectNotifier notifier;

    public SprintService(SprintRepo sprintRepo,
                         ProjectRepo projectRepo,
                         WorkItemRepo workItemRepo,
                         ProjectPermissionService projectPermissionService,
                         AuthenticatedEmployeeDetails authEmpDetails,
                         ProjectActivity activity,
                         ActivityLogRepo activityLogRepo,
                         ProjectNotifier notifier) {
        this.sprintRepo = sprintRepo;
        this.projectRepo = projectRepo;
        this.workItemRepo = workItemRepo;
        this.projectPermissionService = projectPermissionService;
        this.authEmpDetails = authEmpDetails;
        this.activity = activity;
        this.activityLogRepo = activityLogRepo;
        this.notifier = notifier;
    }

    // ── CREATE ────────────────────────────────────────────────────────────────

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public SprintResponseDTO createSprint(Long projectId, CreateSprintRequestDTO request) {
        Employee actor = authEmpDetails.getAuthEmployeeDetails();
        Project project = getProjectOrThrow(projectId);

        projectPermissionService.assertPermission(actor, project, ProjectPermission.MANAGE_SPRINTS);
        projectPermissionService.lockOpenProject(project);

        if (request.endDate().isBefore(request.startDate())) {
            throw new IllegalArgumentException("Sprint end date must be on or after start date");
        }

        Sprint sprint = new Sprint();
        sprint.setProject(project);
        sprint.setName(request.name());
        sprint.setGoal(request.goal());
        sprint.setStartDate(request.startDate());
        sprint.setEndDate(request.endDate());
        sprint.setState(SprintState.PLANNED);
        sprint.setCreatedByEmpId(actor.getEmpId());

        Sprint saved = sprintRepo.save(sprint);
        record(actor, saved, "SPRINT_CREATED", "created", null, saved.getName());
        return SprintResponseDTO.fromEntity(saved);
    }

    // ── READ ──────────────────────────────────────────────────────────────────

    @Transactional(readOnly = true)
    public SprintResponseDTO getSprint(Long projectId, Long sprintId) {
        Employee actor = authEmpDetails.getAuthEmployeeDetails();
        Project project = getProjectOrThrow(projectId);

        projectPermissionService.assertPermission(actor, project, ProjectPermission.VIEW_PROJECT);

        Sprint sprint = sprintRepo.findByIdAndProjectProjectId(sprintId, projectId)
                .orElseThrow(() -> new SprintNotFoundException("Sprint not found with id: " + sprintId));

        return SprintResponseDTO.fromEntity(sprint);
    }

    @Transactional(readOnly = true)
    public SprintResponseDTO getActiveSprint(Long projectId) {
        Employee actor = authEmpDetails.getAuthEmployeeDetails();
        Project project = getProjectOrThrow(projectId);

        projectPermissionService.assertPermission(actor, project, ProjectPermission.VIEW_PROJECT);

        Sprint activeSprint = sprintRepo.findByProjectProjectIdAndState(projectId, SprintState.ACTIVE)
                .orElseThrow(() -> new SprintNotFoundException("No active sprint for project ID: " + projectId));

        return SprintResponseDTO.fromEntity(activeSprint);
    }

    @Transactional(readOnly = true)
    public Page<SprintResponseDTO> getSprints(Long projectId, String state, Pageable pageable) {
        Employee actor = authEmpDetails.getAuthEmployeeDetails();
        Project project = getProjectOrThrow(projectId);

        projectPermissionService.assertPermission(actor, project, ProjectPermission.VIEW_PROJECT);

        if (state != null && !state.isBlank()) {
            SprintState sprintState = SprintState.valueOf(state);
            return sprintRepo.findByProjectProjectIdAndState(projectId, sprintState, pageable)
                    .map(SprintResponseDTO::fromEntity);
        }

        return sprintRepo.findByProjectProjectId(projectId, pageable)
                .map(SprintResponseDTO::fromEntity);
    }

    @Transactional(readOnly = true)
    public Page<WorkItemResponseDTO> getSprintWorkItems(Long projectId, Long sprintId, Pageable pageable) {
        Employee actor = authEmpDetails.getAuthEmployeeDetails();
        Project project = getProjectOrThrow(projectId);

        projectPermissionService.assertPermission(actor, project, ProjectPermission.VIEW_PROJECT);

        sprintRepo.findByIdAndProjectProjectId(sprintId, projectId)
                .orElseThrow(() -> new SprintNotFoundException("Sprint not found with id: " + sprintId));

        return workItemRepo.findByProjectProjectIdAndSprintId(projectId, sprintId, pageable)
                .map(WorkItemResponseDTO::fromEntity);
    }

    /** A closed sprint shows the figures stored when it was closed, whatever happened to its items afterwards. */
    @Transactional(readOnly = true)
    public SprintReportDTO getSprintReport(Long projectId, Long sprintId) {
        Employee actor = authEmpDetails.getAuthEmployeeDetails();
        Project project = getProjectOrThrow(projectId);
        projectPermissionService.assertPermission(actor, project, ProjectPermission.VIEW_REPORTS);

        Sprint sprint = sprintRepo.findByIdAndProjectProjectId(sprintId, projectId)
                .orElseThrow(() -> new SprintNotFoundException("Sprint not found with id: " + sprintId));
        Optional<SprintReportDTO.Figures> stored = !sprint.getState().isClosed() ? Optional.empty()
                : activityLogRepo.findFirstByEntityTypeAndEntityIdAndActionInOrderByIdDesc(
                        ProjectActivity.SPRINT, sprintId, List.of("SPRINT_COMPLETED", "SPRINT_CANCELLED"))
                .map(entry -> JSON.readValue(entry.getNewValue(), SprintReportDTO.Figures.class));
        return new SprintReportDTO(SprintResponseDTO.fromEntity(sprint), stored.isPresent(), stored.orElseGet(
                () -> SprintReportDTO.Figures.of(workItemRepo.findByProjectProjectIdAndSprintId(projectId, sprintId), null)));
    }

    // ── UPDATE ────────────────────────────────────────────────────────────────

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public SprintResponseDTO updateSprint(Long projectId, Long sprintId, UpdateSprintRequestDTO request) {
        Employee actor = authEmpDetails.getAuthEmployeeDetails();
        Project project = getProjectOrThrow(projectId);

        projectPermissionService.assertPermission(actor, project, ProjectPermission.MANAGE_SPRINTS);
        projectPermissionService.lockOpenProject(project);

        Sprint sprint = sprintRepo.findByIdAndProjectProjectId(sprintId, projectId)
                .orElseThrow(() -> new SprintNotFoundException("Sprint not found with id: " + sprintId));

        if (sprint.getState().isClosed()) {
            throw new IllegalArgumentException("Cannot update a completed or cancelled sprint");
        }

        String name = request.name() != null && !request.name().isBlank() ? request.name() : sprint.getName();
        String goal = request.goal() != null ? request.goal() : sprint.getGoal();
        LocalDate start = request.startDate() != null ? request.startDate() : sprint.getStartDate();
        LocalDate end = request.endDate() != null ? request.endDate() : sprint.getEndDate();
        if (end.isBefore(start)) {
            throw new IllegalArgumentException("Sprint end date must be on or after start date");
        }

        Changes changes = new Changes()
                .add("name", sprint.getName(), name)
                .add("goal", sprint.getGoal(), goal)
                .add("startDate", sprint.getStartDate(), start)
                .add("endDate", sprint.getEndDate(), end);
        sprint.setName(name);
        sprint.setGoal(goal);
        sprint.setStartDate(start);
        sprint.setEndDate(end);
        Sprint saved = sprintRepo.save(sprint);
        activity.recordEdit(projectId, ProjectActivity.SPRINT, sprintId, "SPRINT_UPDATED", actor, "sprint " + name, changes);
        return SprintResponseDTO.fromEntity(saved);
    }

    // ── LIFECYCLE ─────────────────────────────────────────────────────────────

    // READ_COMMITTED: under MySQL's default REPEATABLE_READ the check below would read a snapshot taken before
    // the project lock was granted, and miss a sprint started by the previous lock holder.
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public SprintResponseDTO startSprint(Long projectId, Long sprintId) {
        Employee actor = authEmpDetails.getAuthEmployeeDetails();
        // Acquire pessimistic write lock on the project to serialize concurrent startSprint attempts
        Project project = projectRepo.findByIdForUpdate(projectId)
                .orElseThrow(() -> new ProjectNotFoundException("Project not found with id: " + projectId));

        projectPermissionService.assertPermission(actor, project, ProjectPermission.MANAGE_SPRINTS);
        projectPermissionService.lockOpenProject(project);

        Sprint sprint = sprintRepo.findByIdAndProjectProjectId(sprintId, projectId)
                .orElseThrow(() -> new SprintNotFoundException("Sprint not found with id: " + sprintId));

        if (sprint.getState() != SprintState.PLANNED) {
            throw new InvalidSprintStateTransitionException(
                    "Only PLANNED sprints can be started. Current state: " + sprint.getState());
        }

        // Invariant: Exactly ONE active sprint per project
        boolean hasActive = sprintRepo.existsByProjectProjectIdAndState(projectId, SprintState.ACTIVE);
        if (hasActive) {
            throw new ActiveSprintExistsException(
                    "Project already has an active sprint. Complete or cancel it before starting another.");
        }

        sprint.setState(SprintState.ACTIVE);
        Sprint saved = sprintRepo.save(sprint);
        record(actor, saved, "SPRINT_STARTED", "started", SprintState.PLANNED.name(), SprintState.ACTIVE.name());
        notifier.sprintChanged(actor, project, saved.getName(), "started");
        return SprintResponseDTO.fromEntity(saved);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public SprintResponseDTO completeSprint(Long projectId, Long sprintId, CompleteSprintRequestDTO request) {
        Employee actor = authEmpDetails.getAuthEmployeeDetails();
        Project project = getProjectOrThrow(projectId);

        projectPermissionService.assertPermission(actor, project, ProjectPermission.MANAGE_SPRINTS);
        projectPermissionService.lockOpenProject(project);

        Sprint sprint = sprintRepo.findByIdAndProjectProjectId(sprintId, projectId)
                .orElseThrow(() -> new SprintNotFoundException("Sprint not found with id: " + sprintId));

        if (sprint.getState() != SprintState.ACTIVE) {
            throw new InvalidSprintStateTransitionException(
                    "Only ACTIVE sprints can be completed. Current state: " + sprint.getState());
        }

        Long targetSprintId = request != null ? request.targetSprintId() : null;

        if (targetSprintId != null) {
            Sprint targetSprint = sprintRepo.findByIdAndProjectProjectId(targetSprintId, projectId)
                    .orElseThrow(() -> new SprintNotFoundException("Target sprint not found with id: " + targetSprintId));
            if (targetSprint.getState() != SprintState.PLANNED) {
                throw new IllegalArgumentException("Target sprint for roll-over must be in PLANNED state");
            }
        }

        return close(actor, sprint, SprintState.COMPLETED, targetSprintId);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public SprintResponseDTO cancelSprint(Long projectId, Long sprintId) {
        Employee actor = authEmpDetails.getAuthEmployeeDetails();
        Project project = getProjectOrThrow(projectId);

        projectPermissionService.assertPermission(actor, project, ProjectPermission.MANAGE_SPRINTS);
        projectPermissionService.lockOpenProject(project);

        Sprint sprint = sprintRepo.findByIdAndProjectProjectId(sprintId, projectId)
                .orElseThrow(() -> new SprintNotFoundException("Sprint not found with id: " + sprintId));

        if (sprint.getState().isClosed()) {
            throw new InvalidSprintStateTransitionException(
                    "Cannot cancel sprint in state: " + sprint.getState());
        }

        return close(actor, sprint, SprintState.CANCELLED, null);
    }

    /** Finished items stay in the sprint as its history. Unfinished ones go to the given sprint, or to the backlog. */
    private SprintResponseDTO close(Employee actor, Sprint sprint, SprintState state, Long targetSprintId) {
        List<WorkItem> items = workItemRepo.findByProjectProjectIdAndSprintId(sprint.getProject().getProjectId(), sprint.getId());
        String figures = JSON.writeValueAsString(SprintReportDTO.Figures.of(items, targetSprintId));
        for (WorkItem item : items) {
            if (!isFinished(item)) {
                moveToSprint(actor, item, targetSprintId);
            }
        }
        sprint.setState(state);
        Sprint saved = sprintRepo.save(sprint);
        String verb = state.name().toLowerCase(Locale.ROOT);
        record(actor, saved, "SPRINT_" + state, verb, null, figures);
        notifier.sprintChanged(actor, sprint.getProject(), saved.getName(), verb);
        return SprintResponseDTO.fromEntity(saved);
    }

    // ── WORK ITEM SPRINT ASSOCIATION ──────────────────────────────────────────

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public List<WorkItemResponseDTO> addWorkItemsToSprint(Long projectId, Long sprintId, AddWorkItemsToSprintRequestDTO request) {
        Employee actor = authEmpDetails.getAuthEmployeeDetails();
        Project project = getProjectOrThrow(projectId);

        projectPermissionService.assertPermission(actor, project, ProjectPermission.MANAGE_SPRINTS);
        projectPermissionService.lockOpenProject(project);

        Sprint sprint = sprintRepo.findByIdAndProjectProjectId(sprintId, projectId)
                .orElseThrow(() -> new SprintNotFoundException("Sprint not found with id: " + sprintId));

        if (sprint.getState().isClosed()) {
            throw new IllegalArgumentException("Cannot add work items to a completed or cancelled sprint");
        }

        List<WorkItemResponseDTO> results = new ArrayList<>();
        for (Long itemId : new LinkedHashSet<>(request.workItemIds())) {
            WorkItem item = workItemRepo.findByIdAndProjectProjectId(itemId, projectId)
                    .orElseThrow(() -> new WorkItemNotFoundException("Work item not found with id: " + itemId + " in project " + projectId));
            if (isFinished(item)) {
                throw new IllegalArgumentException("Work item " + item.getItemKey() + " is finished and cannot be planned into a sprint");
            }
            results.add(WorkItemResponseDTO.fromEntity(moveToSprint(actor, item, sprintId)));
        }

        return results;
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public WorkItemResponseDTO removeWorkItemFromSprint(Long projectId, Long sprintId, Long workItemId) {
        Employee actor = authEmpDetails.getAuthEmployeeDetails();
        Project project = getProjectOrThrow(projectId);

        projectPermissionService.assertPermission(actor, project, ProjectPermission.MANAGE_SPRINTS);
        projectPermissionService.lockOpenProject(project);

        Sprint sprint = sprintRepo.findByIdAndProjectProjectId(sprintId, projectId)
                .orElseThrow(() -> new SprintNotFoundException("Sprint not found with id: " + sprintId));
        if (sprint.getState().isClosed()) {
            throw new IllegalArgumentException("Cannot remove work items from a completed or cancelled sprint");
        }

        WorkItem item = workItemRepo.findByIdAndProjectProjectId(workItemId, projectId)
                .orElseThrow(() -> new WorkItemNotFoundException("Work item not found with id: " + workItemId));

        if (item.getSprintId() != null && item.getSprintId().equals(sprintId)) {
            return WorkItemResponseDTO.fromEntity(moveToSprint(actor, item, null));
        }

        return WorkItemResponseDTO.fromEntity(item);
    }

    /** Call with the project locked. */
    WorkItem moveToSprint(Employee actor, WorkItem item, Long sprintId) {
        Long from = item.getSprintId();
        if (Objects.equals(from, sprintId)) {
            return item;
        }
        item.setSprintId(sprintId);
        WorkItem saved = workItemRepo.save(item);
        activity.recordSprintChange(actor, item, from, sprintId);
        return saved;
    }

    private static boolean isFinished(WorkItem item) {
        return item.getStatus() != null && item.getStatus().isFinished();
    }

    private void record(Employee actor, Sprint sprint, String action, String verb, String oldValue, String newValue) {
        activity.record(sprint.getProject().getProjectId(), ProjectActivity.SPRINT, sprint.getId(), action, actor,
                actor.getEmpId() + " " + verb + " sprint " + sprint.getName(), oldValue, newValue);
    }

    private Project getProjectOrThrow(Long projectId) {
        return projectRepo.findById(projectId)
                .orElseThrow(() -> new ProjectNotFoundException("Project not found with id: " + projectId));
    }
}
