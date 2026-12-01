package com.floodguard.exception;

/**
 * Thrown when an operation violates a domain or workflow state-transition invariant.
 */
public class BusinessRuleException extends FloodGuardException {

    public BusinessRuleException(String message) {
        super(message);
    }
}
