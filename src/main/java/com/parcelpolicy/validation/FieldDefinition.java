package com.parcelpolicy.validation;

import java.util.List;
import java.util.Objects;

/**
 * Immutable definition of a single contract field's presence, type, nullability, and domain rules.
 *
 * @param name         exact JSON property name
 * @param required     whether the field is mandatory
 * @param expectedType expected scalar JSON type
 * @param nullable     whether JSON {@code null} is permitted when the field is present
 * @param domainRules  ordered single-field domain predicates
 */
public record FieldDefinition(
        String name,
        boolean required,
        FieldExpectedType expectedType,
        boolean nullable,
        List<FieldDomainRule> domainRules
) {

    public FieldDefinition {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("field name must not be null or blank");
        }
        Objects.requireNonNull(expectedType, "expectedType must not be null");
        domainRules = (domainRules == null) ? List.of() : List.copyOf(domainRules);
    }

    public static FieldDefinition mandatory(
            String name,
            FieldExpectedType expectedType,
            FieldDomainRule... domainRules
    ) {
        return new FieldDefinition(name, true, expectedType, false, List.of(domainRules));
    }

    public static FieldDefinition optional(
            String name,
            FieldExpectedType expectedType,
            boolean nullable,
            FieldDomainRule... domainRules
    ) {
        return new FieldDefinition(name, false, expectedType, nullable, List.of(domainRules));
    }
}
