package com.myapp.worktrack_backend.registration.exceptionhandler;

public class LastOwnerException extends RuntimeException {
    public LastOwnerException(String message) {
        super(message);
    }
}
