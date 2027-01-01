package com.myapp.worktrack_backend.registration.exceptionhandler;

public class NotificationNotFoundException extends RuntimeException {
    public NotificationNotFoundException(String message) {
        super(message);
    }
}
