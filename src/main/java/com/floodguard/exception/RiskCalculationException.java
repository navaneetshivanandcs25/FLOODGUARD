package com.floodguard.exception;

/**
 * Thrown when risk scoring configuration, weights, thresholds, or evaluation inputs are invalid.
 */
public class RiskCalculationException extends FloodGuardException {

    public RiskCalculationException(String message) {
        super(message);
    }

    public RiskCalculationException(String message, Throwable cause) {
        super(message, cause);
    }
}
