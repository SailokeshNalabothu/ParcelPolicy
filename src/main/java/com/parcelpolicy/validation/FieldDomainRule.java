package com.parcelpolicy.validation;

import com.parcelpolicy.parser.ParsedValue;

import java.util.Optional;

/**
 * Single-field domain invariant predicate evaluated after syntax, structural, presence, and type checks pass.
 *
 * <p>Implementations must return a sanitized error description that excludes raw untrusted field values.
 */
@FunctionalInterface
public interface FieldDomainRule {

    /**
     * Validates a non-null field value already verified to match its expected type.
     *
     * @param value typed parsed value
     * @return empty if valid, or a sanitized domain error description
     */
    Optional<String> validate(ParsedValue value);
}
