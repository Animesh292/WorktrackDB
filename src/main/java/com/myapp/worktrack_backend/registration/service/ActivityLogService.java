package com.myapp.worktrack_backend.registration.service;

import com.myapp.worktrack_backend.registration.auth.AuthenticatedEmployeeDetails;
import com.myapp.worktrack_backend.registration.dto.ActivityLogResponseDTO;
import com.myapp.worktrack_backend.registration.entity.ActivityLog;
import com.myapp.worktrack_backend.registration.entity.Employee;
import com.myapp.worktrack_backend.registration.entity.Project;
import com.myapp.worktrack_backend.registration.entity.ProjectPermission;
import com.myapp.worktrack_backend.registration.event.ProjectActivityEvent;
import com.myapp.worktrack_backend.registration.exceptionhandler.ProjectNotFoundException;
import com.myapp.worktrack_backend.registration.repository.ActivityLogRepo;
import com.myapp.worktrack_backend.registration.repository.ProjectRepo;
import org.springframework.context.event.EventListener;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

@Service
public class ActivityLogService {

    private final ActivityLogRepo activityLogRepo;
    private final ProjectRepo projectRepo;
    private final ProjectPermissionService projectPermissionService;
    private final AuthenticatedEmployeeDetails authEmpDetails;

    public ActivityLogService(ActivityLogRepo activityLogRepo,
                              ProjectRepo projectRepo,
                              ProjectPermissionService projectPermissionService,
                              AuthenticatedEmployeeDetails authEmpDetails) {
        this.activityLogRepo = activityLogRepo;
        this.projectRepo = projectRepo;
        this.projectPermissionService = projectPermissionService;
        this.authEmpDetails = authEmpDetails;
    }

    @EventListener
    @Transactional // joins the change that is being recorded, so both are saved or neither
    public void handleActivityEvent(ProjectActivityEvent event) {
        if (event == null || event.projectId() == null) {
            return;
        }

        ActivityLog log = new ActivityLog();
        log.setProjectId(event.projectId());
        log.setEntityType(event.entityType());
        log.setEntityId(event.entityId());
        log.setAction(event.action());
        log.setActorEmpId(event.actorEmpId());
        log.setDescription(ProjectActivityEvent.shorten(event.description(), 500));
        log.setOldValue(event.oldValue());
        log.setNewValue(event.newValue());
        log.setUndoValue(event.undoValue());
        log.setWorkspaceId(event.workspaceId());
        log.setDeptId(event.deptId());
        log.setIpAddress(clientAddress());

        activityLogRepo.save(log);
    }

    /** The address the server sees, as for the login limit. Behind a proxy it needs WORKTRACK_FORWARD_HEADERS_STRATEGY. */
    private static String clientAddress() {
        return RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes request
                ? ProjectActivityEvent.shorten(request.getRequest().getRemoteAddr(), 45) : null;
    }

    @Transactional(readOnly = true)
    public Page<ActivityLogResponseDTO> getProjectActivity(Long projectId, Pageable pageable) {
        Employee actor = authEmpDetails.getAuthEmployeeDetails();
        Project project = projectRepo.findById(projectId)
                .orElseThrow(() -> new ProjectNotFoundException("Project not found with id: " + projectId));

        projectPermissionService.assertPermission(actor, project, ProjectPermission.VIEW_PROJECT);

        return activityLogRepo.findByProjectIdOrderByTimestampDescIdDesc(projectId, pageable)
                .map(ActivityLogResponseDTO::fromEntity);
    }

    @Transactional(readOnly = true)
    public Page<ActivityLogResponseDTO> getEntityActivity(Long projectId, String entityType, Long entityId, Pageable pageable) {
        Employee actor = authEmpDetails.getAuthEmployeeDetails();
        Project project = projectRepo.findById(projectId)
                .orElseThrow(() -> new ProjectNotFoundException("Project not found with id: " + projectId));

        projectPermissionService.assertPermission(actor, project, ProjectPermission.VIEW_PROJECT);

        return activityLogRepo.findByProjectIdAndEntityTypeAndEntityIdOrderByTimestampDescIdDesc(projectId, entityType, entityId, pageable)
                .map(ActivityLogResponseDTO::fromEntity);
    }
}
