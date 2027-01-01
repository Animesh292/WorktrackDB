package com.myapp.worktrack_backend.registration.dto;

import java.time.LocalDateTime;

/**
 * Whether an action can be rolled back. POSSIBLE until the given time, LOCKED after it, DONE with who did it and when,
 * NOT_SUPPORTED for actions that cannot be undone safely, NOT_ALLOWED if the caller may only read the entry.
 */
public record RollbackDTO(
        String state,
        LocalDateTime until,
        String doneByEmpId,
        LocalDateTime doneAt
) {}
