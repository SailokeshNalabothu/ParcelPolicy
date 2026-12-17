package com.parcelpolicy.domain;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marks a contract placeholder awaiting authoritative requirements in {@code SPECIFICATION_PLACEHOLDER.md}.
 */
@Documented
@Retention(RetentionPolicy.SOURCE)
@Target({ElementType.TYPE, ElementType.METHOD})
public @interface PendingSpecification {

    /**
     * Identifiers of unresolved specification placeholders (e.g. {@code SPEC-01}).
     */
    String[] specIds();

    /**
     * Summary of the missing contract information blocking concrete implementation.
     */
    String reason();
}
