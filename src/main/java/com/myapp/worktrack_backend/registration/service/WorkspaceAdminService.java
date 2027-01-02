package com.myapp.worktrack_backend.registration.service;

import com.myapp.worktrack_backend.registration.auth.AuthenticatedEmployeeDetails;
import com.myapp.worktrack_backend.registration.dto.SaveWorkspaceRequestDTO;
import com.myapp.worktrack_backend.registration.dto.WorkspaceOverviewDTO;
import com.myapp.worktrack_backend.registration.entity.Employee;
import com.myapp.worktrack_backend.registration.entity.Workspace;
import com.myapp.worktrack_backend.registration.event.Changes;
import com.myapp.worktrack_backend.registration.exceptionhandler.DuplicateWorkspaceException;
import com.myapp.worktrack_backend.registration.exceptionhandler.WorkspaceNotFound;
import com.myapp.worktrack_backend.registration.repository.WorkspaceRepo;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;

/** Workspaces are managed by a Super-Admin, like departments. They are never deleted, only made inactive. */
@Service
public class WorkspaceAdminService {
    private final WorkspaceRepo workspaceRepo;
    private final AuthenticatedEmployeeDetails authEmpDetails;
    private final ProjectActivity activity;

    public WorkspaceAdminService(WorkspaceRepo workspaceRepo, AuthenticatedEmployeeDetails authEmpDetails, ProjectActivity activity) {
        this.workspaceRepo = workspaceRepo;
        this.authEmpDetails = authEmpDetails;
        this.activity = activity;
    }

    @Transactional(readOnly = true)
    public List<WorkspaceOverviewDTO> getWorkspaces() {
        superAdmin();
        return workspaceRepo.overview(null);
    }

    @Transactional
    public WorkspaceOverviewDTO createWorkspace(SaveWorkspaceRequestDTO request) {
        Employee actor = superAdmin();
        assertNameIsFree(request.workspaceName().trim(), 0);
        Workspace workspace = new Workspace();
        apply(workspace, request);
        workspace.setStatus("Active");
        workspaceRepo.saveAndFlush(workspace);
        record(actor, workspace, "WORKSPACE_CREATED", "created workspace " + workspace.getWorkspaceName(), null, "Active");
        return overview(workspace);
    }

    @Transactional
    public WorkspaceOverviewDTO updateWorkspace(int workspaceId, SaveWorkspaceRequestDTO request) {
        Employee actor = superAdmin();
        Workspace workspace = lock(workspaceId);
        assertNameIsFree(request.workspaceName().trim(), workspaceId);
        Changes changes = new Changes()
                .add("name", workspace.getWorkspaceName(), request.workspaceName().trim())
                .add("city", workspace.getCity(), clean(request.city()))
                .add("state", workspace.getState(), clean(request.state()))
                .add("country", workspace.getCountry(), clean(request.country()))
                .add("address", workspace.getAddress(), clean(request.address()))
                .add("headquarters", workspace.getHeadquartersName(), clean(request.headquartersName()));
        if (!changes.isEmpty()) {
            apply(workspace, request);
            workspaceRepo.saveAndFlush(workspace);
            record(actor, workspace, "WORKSPACE_UPDATED", "changed " + changes.fields() + " of workspace " + workspace.getWorkspaceName(), changes.oldValues(), changes.newValues());
        }
        return overview(workspace);
    }

    /** While a workspace is inactive, its departments keep their own status, but all of them rest. */
    @Transactional
    public WorkspaceOverviewDTO changeStatus(int workspaceId, String newStatus) {
        Employee actor = superAdmin();
        Workspace workspace = lock(workspaceId);
        String oldStatus = status(workspace);
        if (!oldStatus.equals(newStatus)) {
            workspace.setStatus(newStatus);
            workspaceRepo.saveAndFlush(workspace);
            record(actor, workspace, "WORKSPACE_STATUS_CHANGED", "made workspace " + workspace.getWorkspaceName() + " " + newStatus.toLowerCase(Locale.ROOT), oldStatus, newStatus);
        }
        return overview(workspace);
    }

    static String status(Workspace workspace) {
        return "Active".equalsIgnoreCase(workspace.getStatus()) ? "Active" : "Inactive";
    }

    private Employee superAdmin() {
        Employee actor = authEmpDetails.getAuthEmployeeDetails();
        if (!"Super-Admin".equals(actor.getRole())) {
            throw new AccessDeniedException("Only a Super-Admin can manage workspaces");
        }
        return actor;
    }

    private Workspace lock(int workspaceId) {
        return workspaceRepo.findByIdForUpdate(workspaceId).orElseThrow(() -> new WorkspaceNotFound("Workspace not found"));
    }

    /** People choose a workspace by its name alone when they register. */
    private void assertNameIsFree(String name, int except) {
        if (workspaceRepo.countOthersNamed(name, except) > 0) {
            throw new DuplicateWorkspaceException("There is already a workspace named '" + name + "'");
        }
    }

    private static void apply(Workspace workspace, SaveWorkspaceRequestDTO request) {
        workspace.setWorkspaceName(request.workspaceName().trim());
        workspace.setCity(clean(request.city()));
        workspace.setState(clean(request.state()));
        workspace.setCountry(clean(request.country()));
        workspace.setAddress(clean(request.address()));
        workspace.setHeadquartersName(clean(request.headquartersName()));
    }

    private static String clean(String text) {
        return text == null || text.isBlank() ? null : text.trim();
    }

    private WorkspaceOverviewDTO overview(Workspace workspace) {
        return workspaceRepo.overview(workspace.getWId()).get(0);
    }

    private void record(Employee actor, Workspace workspace, String action, String description, String oldValue, String newValue) {
        activity.recordInDepartment(workspace.getWId(), null, ProjectActivity.WORKSPACE, (long) workspace.getWId(), action, actor, description, oldValue, newValue);
    }
}
