package com.exelynt.booking.exception;

/** Thrown for invalid time windows, invalid status transitions, etc. */
public class InvalidReservationException extends RuntimeException {
    public InvalidReservationException(String message) {
        super(message);
    }
}
