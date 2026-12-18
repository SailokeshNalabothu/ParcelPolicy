package com.parcelpolicy.app;

import com.parcelpolicy.domain.PendingSpecification;

/**
 * Guarded placeholder blocking live CLI execution until the authoritative risk formula, rejection
 * rules, output schema, and error schema ({@code SPEC-01}–{@code SPEC-10}) are provided.
 */
@PendingSpecification(
        specIds = {"SPEC-01", "SPEC-02", "SPEC-03", "SPEC-04", "SPEC-05",
                "SPEC-06", "SPEC-07", "SPEC-08", "SPEC-09", "SPEC-10"},
        reason = "Awaiting authoritative contract specification before wiring production business rules and output serialization."
)
public final class AuthoritativePipelinePlaceholder {

    private AuthoritativePipelinePlaceholder() {
    }

    public static RequestEvaluator unimplementedEvaluator() {
        throw new UnsupportedOperationException(
                "Production business pipeline is blocked on SPEC-01..SPEC-10 in SPECIFICATION_PLACEHOLDER.md"
        );
    }

    public static LineErrorMapper unimplementedErrorMapper() {
        throw new UnsupportedOperationException(
                "Error response schema is blocked on SPEC-10 in SPECIFICATION_PLACEHOLDER.md"
        );
    }

    public static LineOutputWriter unimplementedOutputWriter() {
        throw new UnsupportedOperationException(
                "Output serialization schema is blocked on SPEC-09 in SPECIFICATION_PLACEHOLDER.md"
        );
    }
}
