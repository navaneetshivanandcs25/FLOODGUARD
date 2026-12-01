package com.floodguard.exception;

/**
 * Thrown when parsing, reading, or staging external KML/CSV datasets fails.
 */
public class DataImportException extends FloodGuardException {

    public DataImportException(String message) {
        super(message);
    }

    public DataImportException(String message, Throwable cause) {
        super(message, cause);
    }
}
