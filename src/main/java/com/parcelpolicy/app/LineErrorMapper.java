package com.parcelpolicy.app;

import com.parcelpolicy.domain.DecisionResult;
import com.parcelpolicy.errors.ParcelPolicyException;

/**
 * Converts a recoverable per-line {@link ParcelPolicyException} into a {@link DecisionResult}
 * error outcome matching {@code SPEC-10}.
 */
@FunctionalInterface
public interface LineErrorMapper {

    DecisionResult mapError(long lineNumber, ParcelPolicyException exception);
}
