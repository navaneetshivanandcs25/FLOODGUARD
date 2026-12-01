package com.floodguard.exception;

/**
 * Base runtime exception for all FLOODGUARD domain, configuration, and persistence errors.
 */
public class FloodGuardException extends RuntimeException {

    public FloodGuardException(String message) {
        super(message);
    }

    public FloodGuardException(String message, Throwable cause) {
        super(message, cause);
    }
}
