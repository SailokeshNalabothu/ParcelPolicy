package com.parcelpolicy.domain;

/**
 * Distinct processing outcome categories required by Section 11.
 *
 * <p>External serialized labels remain governed by {@code SPEC-09} and {@code SPEC-10}.
 */
public enum DecisionOutcomeCategory {
    APPROVED,
    REJECTED,
    ERROR
}
