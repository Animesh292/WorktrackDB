package com.myapp.worktrack_backend.registration.exceptionhandler;

public class AuditEntryNotFoundException extends RuntimeException {
    public AuditEntryNotFoundException(String message) {
        super(message);
    }
}
