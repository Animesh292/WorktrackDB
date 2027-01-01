package com.myapp.worktrack_backend.registration.service;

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

    private final ApplicationEventPublisher events;

    public ProjectActivity(ApplicationEventPublisher events) {
        this.events = events;
    }

    public void record(Long projectId, String entityType, Long entityId, String action, Employee actor,
                       String description, String oldValue, String newValue) {
        events.publishEvent(ProjectActivityEvent.forAuditOnly(
                projectId, entityType, entityId, action, actor.getEmpId(), description, oldValue, newValue));
    }

    /** Records an edit, unless nothing changed. */
    public void recordEdit(Long projectId, String entityType, Long entityId, String action, Employee actor,
                           String subject, Changes changes) {
        if (!changes.isEmpty()) {
            record(projectId, entityType, entityId, action, actor,
                    actor.getEmpId() + " changed " + changes.fields() + " of " + subject, changes.oldValues(), changes.newValues());
        }
    }
}
