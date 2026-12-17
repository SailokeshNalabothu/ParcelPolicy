package com.parcelpolicy.domain;

import java.util.Objects;

/**
 * Sealed representation of per-line processing outcomes.
 *
 * <p>
 * Concrete {@code Approved}, {@code Rejected}, and {@code Error} record
 * variants will replace
 * {@link PendingSpecOutcome} once {@code SPEC-09} and {@code SPEC-10} define
 * the exact output and
 * error schemas.
 */
@PendingSpecification(specIds = { "SPEC-09",
        "SPEC-10" }, reason = "Awaiting exact output schema and error response schema.")
public sealed interface DecisionResult permits DecisionResult.PendingSpecOutcome {

    /**
     * 1-based input line number corresponding to this result.
     */
    long lineNumber();

    /**
     * Distinct outcome category (approval, rejection, or error).
     */
    DecisionOutcomeCategory outcomeCategory();

    /**
     * Placeholder outcome variant used solely to keep module structure acyclic
     * before {@code SPEC-09}/{@code SPEC-10}.
     */
    @PendingSpecification(specIds = { "SPEC-09",
            "SPEC-10" }, reason = "Replace with concrete Approved/Rejected/Error records matching contract schema.")
    record PendingSpecOutcome(long lineNumber, DecisionOutcomeCategory outcomeCategory)
            implements DecisionResult {

        public PendingSpecOutcome {
            if (lineNumber < 1L) {
                throw new IllegalArgumentException("lineNumber must be >= 1");
            }
            Objects.requireNonNull(outcomeCategory, "outcomeCategory must not be null");
        }
    }
}
