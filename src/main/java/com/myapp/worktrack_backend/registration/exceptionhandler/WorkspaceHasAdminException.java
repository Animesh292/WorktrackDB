package com.myapp.worktrack_backend.registration.exceptionhandler;

public class WorkspaceHasAdminException extends RuntimeException {
    public WorkspaceHasAdminException(String message) {
        super(message);
    }
}
