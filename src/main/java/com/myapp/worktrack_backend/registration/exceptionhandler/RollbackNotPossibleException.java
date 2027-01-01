package com.myapp.worktrack_backend.registration.exceptionhandler;

public class RollbackNotPossibleException extends RuntimeException {
    public RollbackNotPossibleException(String message) {
        super(message);
    }
}
