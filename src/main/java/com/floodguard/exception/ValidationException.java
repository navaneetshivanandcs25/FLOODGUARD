package com.floodguard.exception;

/**
 * Thrown when domain or imported records violate validation constraints.
 */
public class ValidationException extends FloodGuardException {

    public ValidationException(String message) {
        super(message);
    }

    public ValidationException(String message, Throwable cause) {
        super(message, cause);
    }
}
