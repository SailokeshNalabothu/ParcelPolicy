package com.parcelpolicy.validation;

import com.parcelpolicy.errors.RequestValidationException;

/**
 * Cross-field domain invariant evaluated after all single-field domain checks succeed.
 */
@FunctionalInterface
public interface CrossFieldDomainRule {

    /**
     * Validates invariants spanning multiple validated fields.
     *
     * @param fields validated field map
     * @throws RequestValidationException when a cross-field domain invariant fails
     */
    void validate(ValidatedFields fields) throws RequestValidationException;
}
