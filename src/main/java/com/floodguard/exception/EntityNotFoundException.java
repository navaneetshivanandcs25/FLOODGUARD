package com.floodguard.exception;

/**
 * Thrown when a requested domain entity or database record cannot be found.
 */
public class EntityNotFoundException extends FloodGuardException {

    public EntityNotFoundException(String message) {
        super(message);
    }
}
