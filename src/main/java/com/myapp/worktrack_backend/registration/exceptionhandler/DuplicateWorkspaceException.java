package com.myapp.worktrack_backend.registration.exceptionhandler;

public class DuplicateWorkspaceException extends RuntimeException {
    public DuplicateWorkspaceException(String message) {
        super(message);
    }
}
