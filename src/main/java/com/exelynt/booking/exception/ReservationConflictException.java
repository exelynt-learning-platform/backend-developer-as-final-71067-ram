package com.exelynt.booking.exception;

/** Thrown when a new/updated reservation overlaps an existing active reservation on the same resource. */
public class ReservationConflictException extends RuntimeException {
    public ReservationConflictException(String message) {
        super(message);
    }
}
