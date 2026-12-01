package com.floodguard.model.contracts;

import com.floodguard.exception.ValidationException;

/**
 * Contract for domain entities capable of enforcing structural and business validation rules.
 */
public interface Validatable {

    /**
     * Validates entity invariants.
     *
     * @throws ValidationException if any required field or constraint is violated
     */
    void validate();
}
