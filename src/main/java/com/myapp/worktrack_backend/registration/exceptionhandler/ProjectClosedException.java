package com.myapp.worktrack_backend.registration.exceptionhandler;

/** A COMPLETED or CANCELLED project is read-only. */
public class ProjectClosedException extends RuntimeException {
    public ProjectClosedException(String message) {
        super(message);
    }
}
