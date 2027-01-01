package com.myapp.worktrack_backend.registration.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * Append-only immutable audit log entity for all project activities (Section 16).
 * Captures actor, affected resource, action, structured change-sets, and timestamp.
 */
@Getter
@Setter
@Entity
@Table(
    name = "activity_logs",
    indexes = {
        @Index(name = "idx_activity_project", columnList = "project_id"),
        @Index(name = "idx_activity_entity", columnList = "entity_type, entity_id"),
        @Index(name = "idx_activity_timestamp", columnList = "timestamp")
    }
)
public class ActivityLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id")
    private Long id;

    @Column(name = "project_id", nullable = false)
    private Long projectId;

    @Column(name = "entity_type", nullable = false, length = 50)
    private String entityType;

    @Column(name = "entity_id", nullable = false)
    private Long entityId;

    @Column(name = "action", nullable = false, length = 50)
    private String action;

    @Column(name = "actor_emp_id", nullable = false, length = 50)
    private String actorEmpId;

    @Column(name = "description", nullable = false, length = 500)
    private String description;

    @Column(name = "old_value", columnDefinition = "TEXT")
    private String oldValue;

    @Column(name = "new_value", columnDefinition = "TEXT")
    private String newValue;

    /** Null for entries from before addresses were recorded. */
    @Column(name = "ip_address", length = 45)
    private String ipAddress;

    /** With deptId: the department of an entry that is not about a project. Its project id is 0. */
    @Column(name = "workspace_id")
    private Integer workspaceId;

    @Column(name = "dept_id", length = 5)
    private String deptId;

    /** The full previous values of an edit, if they were shortened in oldValue. */
    @Column(name = "undo_value", columnDefinition = "MEDIUMTEXT")
    private String undoValue;

    /** The entry whose action this one rolled back. */
    @Column(name = "rollback_of", unique = true)
    private Long rollbackOf;

    @Column(name = "timestamp", nullable = false, updatable = false)
    private LocalDateTime timestamp;

    @PrePersist
    public void prePersist() {
        if (this.timestamp == null) {
            this.timestamp = LocalDateTime.now();
        }
    }
}
