package com.myapp.worktrack_backend.registration.event;

/**
 * Domain Event capturing collaborative project actions.
 * Used for decoupled asynchronous audit logging and notification dispatching.
 */
public record ProjectActivityEvent(
        Long projectId,
        String entityType,
        Long entityId,
        String action,
        String actorEmpId,
        String description,
        String oldValue,
        String newValue,
        Long recipientEmployeeId,
        String notificationTitle,
        String notificationMessage,
        String notificationLink
) {
    public static ProjectActivityEvent forAuditOnly(
            Long projectId, String entityType, Long entityId,
            String action, String actorEmpId, String description,
            String oldValue, String newValue) {
        return new ProjectActivityEvent(
                projectId, entityType, entityId, action, actorEmpId, description,
                oldValue, newValue, null, null, null, null
        );
    }

    /** Without a project id, so nothing is added to the project history. */
    public static ProjectActivityEvent forNotificationOnly(
            String actorEmpId, Long recipientEmployeeId, String title, String message, String link) {
        return new ProjectActivityEvent(
                null, null, null, null, actorEmpId, null, null, null, recipientEmployeeId, title, message, link
        );
    }

    /** Shortens text to the length of its database column. */
    public static String shorten(String text, int maxLength) {
        return text == null || text.length() <= maxLength ? text : text.substring(0, maxLength - 3) + "...";
    }
}
