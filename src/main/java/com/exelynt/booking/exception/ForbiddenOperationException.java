package com.exelynt.booking.exception;

/** Thrown when an authenticated user attempts an operation outside their permitted scope (e.g. USER accessing another user's reservation). */
public class ForbiddenOperationException extends RuntimeException {
    public ForbiddenOperationException(String message) {
        super(message);
    }
}
