package com.floodguard.exception;

/**
 * Thrown when JDBC connectivity, schema access, or SQL persistence operations fail.
 */
public class DatabaseException extends FloodGuardException {

    public DatabaseException(String message) {
        super(message);
    }

    public DatabaseException(String message, Throwable cause) {
        super(message, cause);
    }
}
