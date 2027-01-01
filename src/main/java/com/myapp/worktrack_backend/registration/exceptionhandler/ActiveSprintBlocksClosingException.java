package com.myapp.worktrack_backend.registration.exceptionhandler;

public class ActiveSprintBlocksClosingException extends RuntimeException {
    public ActiveSprintBlocksClosingException(String message) {
        super(message);
    }
}
