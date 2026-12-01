package com.floodguard.util;

import com.floodguard.exception.ValidationException;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Static validation helpers shared across domain entities and services.
 */
public final class ValidationUtils {

    private ValidationUtils() {
    }

    public static void requireNonBlank(String value, String fieldName) {
        if (value == null || value.isBlank()) {
            throw new ValidationException(fieldName + " must not be blank.");
        }
    }

    public static void requirePositive(long value, String fieldName) {
        if (value <= 0) {
            throw new ValidationException(fieldName + " must be positive (got " + value + ").");
        }
    }

    public static void requireNonNegative(double value, String fieldName) {
        if (!Double.isFinite(value) || value < 0.0) {
            throw new ValidationException(fieldName + " must be a finite non-negative number.");
        }
    }

    public static void requireNonNegative(BigDecimal value, String fieldName) {
        if (value != null && value.compareTo(BigDecimal.ZERO) < 0) {
            throw new ValidationException(fieldName + " must not be negative.");
        }
    }

    public static void requireValidBengaluruCoords(double lat, double lon) {
        if (!GeoUtils.isValidWgs84(lat, lon)) {
            throw new ValidationException("Invalid WGS84 coordinates: (" + lat + ", " + lon + ").");
        }
        if (!GeoUtils.isWithinBengaluruBounds(lat, lon)) {
            throw new ValidationException(
                "Coordinates (" + lat + ", " + lon + ") lie outside supported Bengaluru bounds.");
        }
    }

    public static void requireNotFutureDate(LocalDate date, String fieldName) {
        if (date != null && date.isAfter(LocalDate.now())) {
            throw new ValidationException(fieldName + " cannot be in the future (" + date + ").");
        }
    }
}
