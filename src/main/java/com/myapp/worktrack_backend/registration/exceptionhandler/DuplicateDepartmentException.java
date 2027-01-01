package com.myapp.worktrack_backend.registration.exceptionhandler;

public class DuplicateDepartmentException extends RuntimeException {
    public DuplicateDepartmentException(String message) {
        super(message);
    }
}
