package com.myapp.worktrack_backend.registration.service;

import com.myapp.worktrack_backend.registration.entity.WorkItem;
import com.myapp.worktrack_backend.registration.entity.Employee;
import com.myapp.worktrack_backend.registration.event.Changes;
import com.myapp.worktrack_backend.registration.event.ProjectActivityEvent;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;

/**
 * Writes the project history. The listeners run in the caller's transaction, so a change and its history
 * entry are saved together or not at all.
 */
@Component
public class ProjectActivity {
    public static final String PROJECT = "PROJECT";
    public static final String PROJECT_MEMBER = "PROJECT_MEMBER";
    public static final String WORK_ITEM = "WORK_ITEM";
    public static final String SPRINT = "SPRINT";
    public static final String WORKSPACE = "WORKSPACE";
    public static final String DEPARTMENT = "DEPARTMENT";
    public static final String EMPLOYEE = "EMPLOYEE";
    public static final String REGISTRATION = "REGISTRATION";

    private final ApplicationEventPublisher events;

    public ProjectActivity(ApplicationEventPublisher events) {
        this.events = events;
    }

    public void record(Long projectId, String entityType, Long entityId, String action, Employee actor,
                       String description, String oldValue, String newValue) {
        record(projectId, entityType, entityId, action, actor, description, oldValue, newValue, null);
    }

    private void record(Long projectId, String entityType, Long entityId, String action, Employee actor,
                        String description, String oldValue, String newValue, String undoValue) {
        events.publishEvent(ProjectActivityEvent.forAuditOnly(
                projectId, entityType, entityId, action, actor.getEmpId(), description, oldValue, newValue, undoValue));
    }

    /** An action on a workspace, a department or a person, and not on a project. A workspace has no department id. */
    public void recordInDepartment(Integer workspaceId, String deptId, String entityType, Long entityId, String action, Employee actor,
                                   String description, String oldValue, String newValue) {
        events.publishEvent(ProjectActivityEvent.forOrganisation(
                workspaceId, deptId, entityType, entityId, action, actor.getEmpId(), actor.getEmpId() + " " + description, oldValue, newValue));
    }

    /** Records that an item was planned into another sprint. Null is the backlog. */
    public void recordSprintChange(Employee actor, WorkItem item, Long from, Long to) {
        record(item.getProject().getProjectId(), WORK_ITEM, item.getId(), "ITEM_SPRINT_CHANGED", actor,
                actor.getEmpId() + " moved " + item.getItemKey() + (to == null ? " to the backlog" : " to sprint " + to),
                from == null ? null : from.toString(), to == null ? null : to.toString());
    }

    /** Records an edit, unless nothing changed. */
    public void recordEdit(Long projectId, String entityType, Long entityId, String action, Employee actor,
                           String subject, Changes changes) {
        if (!changes.isEmpty()) {
            record(projectId, entityType, entityId, action, actor,
                    actor.getEmpId() + " changed " + changes.fields() + " of " + subject, changes.oldValues(), changes.newValues(), changes.undoValues());
        }
    }
}
