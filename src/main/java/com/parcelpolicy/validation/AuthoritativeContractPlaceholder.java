package com.parcelpolicy.validation;

import com.parcelpolicy.domain.PendingSpecification;
import com.parcelpolicy.domain.ReturnRequest;

/**
 * Guarded placeholder for the authoritative ParcelPolicy six-field {@link RequestSchema}.
 *
 * <p>Intentionally throws {@link UnsupportedOperationException} rather than inventing field names,
 * types, optional fields, or domain constraints before {@code SPEC-01}, {@code SPEC-02}, and
 * {@code SPEC-03} are supplied from the original assignment specification.
 */
@PendingSpecification(
        specIds = {"SPEC-01", "SPEC-02", "SPEC-03"},
        reason = "Awaiting authoritative field names, types, domain rules, and optional/unknown field rules."
)
public final class AuthoritativeContractPlaceholder {

    private AuthoritativeContractPlaceholder() {
    }

    public static RequestSchema<ReturnRequest> unimplementedSchema() {
        throw new UnsupportedOperationException(
                "Authoritative ReturnRequest schema is blocked on SPEC-01, SPEC-02, and SPEC-03 "
                        + "in SPECIFICATION_PLACEHOLDER.md"
        );
    }
}
