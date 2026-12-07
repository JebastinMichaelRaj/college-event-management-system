package com.college.events.exception;

/** Thrown when a request is valid but conflicts with the current state (full event, duplicate, wrong status...). */
public class ConflictException extends RuntimeException {
    public ConflictException(String message) {
        super(message);
    }
}
