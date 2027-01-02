package com.myapp.worktrack_backend.registration.exceptionhandler;

import org.hibernate.query.sqm.UnknownPathException;
import org.springframework.dao.InvalidDataAccessApiUsageException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.ConcurrencyFailureException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.core.PropertyReferenceException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.ErrorResponse;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.security.access.AccessDeniedException;
import jakarta.servlet.http.HttpServletRequest;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ApiError> handleAccessDenied(AccessDeniedException e, HttpServletRequest request) {
        return error(HttpStatus.FORBIDDEN, "ACCESS_DENIED", e.getMessage(), request, Map.of());
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiError> handleValidation(MethodArgumentNotValidException e, HttpServletRequest request) {
        Map<String, String> fields = new LinkedHashMap<>();
        e.getBindingResult().getFieldErrors().forEach(error -> fields.put(error.getField(), error.getDefaultMessage()));
        return error(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "Request validation failed", request, fields);
    }

    private ResponseEntity<ApiError> error(HttpStatus status, String code, String message, HttpServletRequest request, Map<String, String> fields) {
        return ResponseEntity.status(status).body(new ApiError(Instant.now(), status.value(), code, message, request.getRequestURI(), fields));
    }

    @ExceptionHandler(DuplicateRegistrationException.class)
    public ResponseEntity<ApiError> handleDuplicateEmailException(DuplicateRegistrationException e, HttpServletRequest request) {
        return error(HttpStatus.CONFLICT, "DUPLICATE_REGISTRATION", e.getMessage(), request, Map.of());
    }

    @ExceptionHandler(RegistrationNumberNotFoundException.class)
    public ResponseEntity<ApiError> handleRegistrationNotFoundException(RegistrationNumberNotFoundException e, HttpServletRequest request) {
        return error(HttpStatus.NOT_FOUND, "REGISTRATION_NUMBER_NOT_FOUND", e.getMessage(), request, Map.of());
    }

    @ExceptionHandler(InvalidRegistrationStateException.class)
    public ResponseEntity<ApiError> handleInvalidRegistrationStateException(InvalidRegistrationStateException e, HttpServletRequest request) {
        return error(HttpStatus.CONFLICT, "INVALID_REGISTRATION_STATE", e.getMessage(), request, Map.of());
    }

    @ExceptionHandler(InvalidRoleException.class)
    public ResponseEntity<ApiError> handleInvalidRoleException(InvalidRoleException e, HttpServletRequest request) {
        return error(HttpStatus.BAD_REQUEST, "INVALID_ROLE", e.getMessage(), request, Map.of());
    }

    @ExceptionHandler(LoginNotFound.class)
    public ResponseEntity<ApiError> handleLoginNotFoundException(LoginNotFound e, HttpServletRequest request) {
        return error(HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS", e.getMessage(), request, Map.of());
    }
    @ExceptionHandler(IncorrectPassword.class)
    public ResponseEntity<ApiError> handleIncorrectPassword(IncorrectPassword e, HttpServletRequest request) {
        return error(HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS", e.getMessage(), request, Map.of());
    }

    @ExceptionHandler(TooManyLoginAttemptsException.class)
    public ResponseEntity<ApiError> handleTooManyLoginAttempts(TooManyLoginAttemptsException e, HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                .header(HttpHeaders.RETRY_AFTER, String.valueOf(e.getRetryAfterSeconds()))
                .body(error(HttpStatus.TOO_MANY_REQUESTS, "TOO_MANY_LOGIN_ATTEMPTS", e.getMessage(), request, Map.of()).getBody());
    }

    @ExceptionHandler(AccountDeactivated.class)
    public ResponseEntity<ApiError> handleAccountDeactivated(AccountDeactivated e, HttpServletRequest request) {
        return error(HttpStatus.FORBIDDEN, "ACCOUNT_DEACTIVATED", e.getMessage(), request, Map.of());
    }

    @ExceptionHandler(EmployeeNotFoundException.class)
    public ResponseEntity<ApiError> handleEmployeeNotFound(EmployeeNotFoundException e, HttpServletRequest request) {
        return error(HttpStatus.NOT_FOUND, "EMPLOYEE_NOT_FOUND", e.getMessage(), request, Map.of());
    }

    @ExceptionHandler(EmployeeExpiredException.class)
    public ResponseEntity<ApiError> handleEmployeeExpired(EmployeeExpiredException e, HttpServletRequest request) {
        return error(HttpStatus.FORBIDDEN, "ACCOUNT_INACTIVE", e.getMessage(), request, Map.of());
    }

    @ExceptionHandler(WorkspaceNotFound.class)
    public ResponseEntity<ApiError> handleWorkspaceNotFound(WorkspaceNotFound e, HttpServletRequest request) {
        return error(HttpStatus.NOT_FOUND, "WORKSPACE_NOT_FOUND", e.getMessage(), request, Map.of());
    }

    @ExceptionHandler(WorkspaceIsInactiveException.class)
    public ResponseEntity<ApiError> handleInactiveWorkspace(WorkspaceIsInactiveException e, HttpServletRequest request) {
        return error(HttpStatus.CONFLICT, "WORKSPACE_IS_INACTIVE", e.getMessage(), request, Map.of());
    }

    @ExceptionHandler(DepartmentIsInactiveException.class)
    public ResponseEntity<ApiError> handleDepartmentIsInActive(DepartmentIsInactiveException e, HttpServletRequest request) {
        return error(HttpStatus.CONFLICT, "DEPARTMENT_IS_INACTIVE", e.getMessage(), request, Map.of());
    }

    @ExceptionHandler(DuplicateWorkspaceException.class)
    public ResponseEntity<ApiError> handleDuplicateWorkspace(DuplicateWorkspaceException e, HttpServletRequest request) {
        return error(HttpStatus.CONFLICT, "DUPLICATE_WORKSPACE", e.getMessage(), request, Map.of());
    }

    @ExceptionHandler(WorkspaceHasAdminException.class)
    public ResponseEntity<ApiError> handleWorkspaceHasAdmin(WorkspaceHasAdminException e, HttpServletRequest request) {
        return error(HttpStatus.CONFLICT, "WORKSPACE_HAS_ADMIN", e.getMessage(), request, Map.of());
    }

    @ExceptionHandler(DuplicateDepartmentException.class)
    public ResponseEntity<ApiError> handleDuplicateDepartment(DuplicateDepartmentException e, HttpServletRequest request) {
        return error(HttpStatus.CONFLICT, "DUPLICATE_DEPARTMENT", e.getMessage(), request, Map.of());
    }

    @ExceptionHandler(RollbackNotPossibleException.class)
    public ResponseEntity<ApiError> handleRollbackNotPossible(RollbackNotPossibleException e, HttpServletRequest request) {
        return error(HttpStatus.CONFLICT, "ROLLBACK_NOT_POSSIBLE", e.getMessage(), request, Map.of());
    }

    @ExceptionHandler(AuditEntryNotFoundException.class)
    public ResponseEntity<ApiError> handleAuditEntryNotFound(AuditEntryNotFoundException e, HttpServletRequest request) {
        return error(HttpStatus.NOT_FOUND, "AUDIT_ENTRY_NOT_FOUND", e.getMessage(), request, Map.of());
    }

    @ExceptionHandler(DepartmentNotFoundException.class)
    public ResponseEntity<ApiError> handleDepartmentNotFound(DepartmentNotFoundException e, HttpServletRequest request) {
        return error(HttpStatus.NOT_FOUND, "DEPARTMENT_NOT_FOUND", e.getMessage(), request, Map.of());
    }

    @ExceptionHandler(DepartmentCapacityExceeded.class)
    public ResponseEntity<ApiError> handleDepartmentCapacityExceeded(DepartmentCapacityExceeded e, HttpServletRequest request) {
        return error(HttpStatus.CONFLICT, "DEPARTMENT_CAPACITY_EXCEEDED", e.getMessage(), request, Map.of());
    }

    @ExceptionHandler(DepartmentHeadNotDefined.class)
    public ResponseEntity<ApiError> handleDepartmentHeadNotDefined(DepartmentHeadNotDefined e, HttpServletRequest request) {
        return error(HttpStatus.CONFLICT, "DEPARTMENT_HEAD_NOT_DEFINED", e.getMessage(), request, Map.of());
    }
    @ExceptionHandler(DepartmentHeadInEligible.class)
    public ResponseEntity<ApiError> handleDepartmentHeadInEligible(DepartmentHeadInEligible e, HttpServletRequest request) {
        return error(HttpStatus.CONFLICT, "DEPARTMENT_HEAD_INELIGIBLE", e.getMessage(), request, Map.of());
    }

    // ── Project exceptions ────────────────────────────────────────────────────

    @ExceptionHandler(ProjectNotFoundException.class)
    public ResponseEntity<ApiError> handleProjectNotFound(ProjectNotFoundException e, HttpServletRequest request) {
        return error(HttpStatus.NOT_FOUND, "PROJECT_NOT_FOUND", e.getMessage(), request, Map.of());
    }

    @ExceptionHandler(DuplicateProjectKeyException.class)
    public ResponseEntity<ApiError> handleDuplicateProjectKey(DuplicateProjectKeyException e, HttpServletRequest request) {
        return error(HttpStatus.CONFLICT, "DUPLICATE_PROJECT_KEY", e.getMessage(), request, Map.of());
    }

    @ExceptionHandler(InvalidProjectStatusTransitionException.class)
    public ResponseEntity<ApiError> handleInvalidProjectStatusTransition(InvalidProjectStatusTransitionException e, HttpServletRequest request) {
        return error(HttpStatus.UNPROCESSABLE_ENTITY, "INVALID_PROJECT_STATUS_TRANSITION", e.getMessage(), request, Map.of());
    }

    @ExceptionHandler(ProjectClosedException.class)
    public ResponseEntity<ApiError> handleProjectClosed(ProjectClosedException e, HttpServletRequest request) {
        return error(HttpStatus.CONFLICT, "PROJECT_CLOSED", e.getMessage(), request, Map.of());
    }

    @ExceptionHandler(LastOwnerException.class)
    public ResponseEntity<ApiError> handleLastOwner(LastOwnerException e, HttpServletRequest request) {
        return error(HttpStatus.CONFLICT, "LAST_PROJECT_OWNER", e.getMessage(), request, Map.of());
    }

    @ExceptionHandler(ActiveSprintBlocksClosingException.class)
    public ResponseEntity<ApiError> handleActiveSprintBlocksClosing(ActiveSprintBlocksClosingException e, HttpServletRequest request) {
        return error(HttpStatus.CONFLICT, "PROJECT_HAS_ACTIVE_SPRINT", e.getMessage(), request, Map.of());
    }

    @ExceptionHandler(DuplicateMembershipException.class)
    public ResponseEntity<ApiError> handleDuplicateMembership(DuplicateMembershipException e, HttpServletRequest request) {
        return error(HttpStatus.CONFLICT, "DUPLICATE_MEMBERSHIP", e.getMessage(), request, Map.of());
    }

    @ExceptionHandler(ProjectMemberNotFoundException.class)
    public ResponseEntity<ApiError> handleProjectMemberNotFound(ProjectMemberNotFoundException e, HttpServletRequest request) {
        return error(HttpStatus.NOT_FOUND, "PROJECT_MEMBER_NOT_FOUND", e.getMessage(), request, Map.of());
    }

    @ExceptionHandler(WorkItemNotFoundException.class)
    public ResponseEntity<ApiError> handleWorkItemNotFound(WorkItemNotFoundException e, HttpServletRequest request) {
        return error(HttpStatus.NOT_FOUND, "WORK_ITEM_NOT_FOUND", e.getMessage(), request, Map.of());
    }

    @ExceptionHandler(InvalidHierarchyException.class)
    public ResponseEntity<ApiError> handleInvalidHierarchy(InvalidHierarchyException e, HttpServletRequest request) {
        return error(HttpStatus.UNPROCESSABLE_ENTITY, "INVALID_HIERARCHY", e.getMessage(), request, Map.of());
    }

    @ExceptionHandler(InvalidWorkItemStatusTransitionException.class)
    public ResponseEntity<ApiError> handleInvalidWorkItemStatusTransition(InvalidWorkItemStatusTransitionException e, HttpServletRequest request) {
        return error(HttpStatus.UNPROCESSABLE_ENTITY, "INVALID_WORK_ITEM_STATUS_TRANSITION", e.getMessage(), request, Map.of());
    }

    @ExceptionHandler(SprintNotFoundException.class)
    public ResponseEntity<ApiError> handleSprintNotFound(SprintNotFoundException e, HttpServletRequest request) {
        return error(HttpStatus.NOT_FOUND, "SPRINT_NOT_FOUND", e.getMessage(), request, Map.of());
    }

    @ExceptionHandler(ActiveSprintExistsException.class)
    public ResponseEntity<ApiError> handleActiveSprintExists(ActiveSprintExistsException e, HttpServletRequest request) {
        return error(HttpStatus.CONFLICT, "ACTIVE_SPRINT_EXISTS", e.getMessage(), request, Map.of());
    }

    @ExceptionHandler(InvalidSprintStateTransitionException.class)
    public ResponseEntity<ApiError> handleInvalidSprintStateTransition(InvalidSprintStateTransitionException e, HttpServletRequest request) {
        return error(HttpStatus.UNPROCESSABLE_ENTITY, "INVALID_SPRINT_STATE_TRANSITION", e.getMessage(), request, Map.of());
    }

    @ExceptionHandler(CommentNotFoundException.class)
    public ResponseEntity<ApiError> handleCommentNotFound(CommentNotFoundException e, HttpServletRequest request) {
        return error(HttpStatus.NOT_FOUND, "COMMENT_NOT_FOUND", e.getMessage(), request, Map.of());
    }

    @ExceptionHandler(NotificationNotFoundException.class)
    public ResponseEntity<ApiError> handleNotificationNotFound(NotificationNotFoundException e, HttpServletRequest request) {
        return error(HttpStatus.NOT_FOUND, "NOTIFICATION_NOT_FOUND", e.getMessage(), request, Map.of());
    }

    // ── Framework and infrastructure exceptions ───────────────────────────────

    @ExceptionHandler(AuthenticationException.class)
    public ResponseEntity<ApiError> handleUnauthenticated(AuthenticationException e, HttpServletRequest request) {
        return error(HttpStatus.UNAUTHORIZED, "UNAUTHENTICATED", "Authentication is required", request, Map.of());
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ApiError> handleUnreadableBody(HttpMessageNotReadableException e, HttpServletRequest request) {
        return error(HttpStatus.BAD_REQUEST, "MALFORMED_REQUEST", "Request body is missing or malformed", request, Map.of());
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ApiError> handleTypeMismatch(MethodArgumentTypeMismatchException e, HttpServletRequest request) {
        return error(HttpStatus.BAD_REQUEST, "INVALID_PARAMETER", "Invalid value for '" + e.getName() + "'", request, Map.of());
    }

    @ExceptionHandler(PropertyReferenceException.class)
    public ResponseEntity<ApiError> handleUnknownSortField(PropertyReferenceException e, HttpServletRequest request) {
        return error(HttpStatus.BAD_REQUEST, "INVALID_PARAMETER", "Unknown sort field '" + e.getPropertyName() + "'", request, Map.of());
    }

    /** The same mistake on a written-out query is found by Hibernate instead of Spring Data. */
    @ExceptionHandler(InvalidDataAccessApiUsageException.class)
    public ResponseEntity<ApiError> handleInvalidQuery(InvalidDataAccessApiUsageException e, HttpServletRequest request) {
        if (e.contains(UnknownPathException.class) && request.getParameter("sort") != null) {
            return error(HttpStatus.BAD_REQUEST, "INVALID_PARAMETER", "Unknown sort field", request, Map.of());
        }
        return handleUnexpected(e, request);
    }

    /** Services use IllegalArgumentException for invalid input. Enum lookups would expose Java class names. */
    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<ApiError> handleIllegalArgument(IllegalArgumentException e, HttpServletRequest request) {
        String message = e.getMessage();
        if (message == null) {
            message = "Invalid request";
        } else if (message.startsWith("No enum constant ")) {
            message = "Invalid value '" + message.substring(message.lastIndexOf('.') + 1) + "'";
        }
        return error(HttpStatus.BAD_REQUEST, "INVALID_REQUEST", message, request, Map.of());
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<ApiError> handleDataIntegrity(DataIntegrityViolationException e, HttpServletRequest request) {
        log.warn("Data integrity violation on {} {}", request.getMethod(), request.getRequestURI(), e);
        return error(HttpStatus.CONFLICT, "DATA_CONFLICT", "The request conflicts with existing data", request, Map.of());
    }

    @ExceptionHandler(ConcurrencyFailureException.class)
    public ResponseEntity<ApiError> handleConcurrencyFailure(ConcurrencyFailureException e, HttpServletRequest request) {
        log.warn("Concurrent update on {} {}", request.getMethod(), request.getRequestURI(), e);
        return error(HttpStatus.CONFLICT, "CONCURRENT_UPDATE", "The resource was changed by another request. Please retry", request, Map.of());
    }

    /** Spring MVC errors such as 404, 405 and 415 carry their own status; anything else is a server fault. */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiError> handleUnexpected(Exception e, HttpServletRequest request) {
        if (e instanceof ErrorResponse response) {
            HttpStatus status = HttpStatus.resolve(response.getStatusCode().value());
            if (status != null && status.is4xxClientError()) {
                ResponseEntity<ApiError> body = error(status, status.name(), status.getReasonPhrase(), request, Map.of());
                return ResponseEntity.status(status).headers(response.getHeaders()).body(body.getBody());
            }
        }
        log.error("Unhandled error on {} {}", request.getMethod(), request.getRequestURI(), e);
        return error(HttpStatus.INTERNAL_SERVER_ERROR, "INTERNAL_ERROR", "An unexpected error occurred", request, Map.of());
    }
}
