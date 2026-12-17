package com.parcelpolicy.config;

import java.util.Objects;

/**
 * Immutable engine configuration bundling resource limits and strict parsing/validation policies.
 *
 * <p>Policy flags whose contract behavior awaits confirmation ({@code SPEC-03}, {@code SPEC-11},
 * {@code SPEC-12}, {@code SPEC-13}) are surfaced explicitly rather than silently hardcoded.
 *
 * @param resourceLimits       non-null resource bounds
 * @param rejectUnknownFields  whether unknown JSON keys fail validation ({@code SPEC-03})
 * @param rejectLoneSurrogates whether unpaired UTF-16 surrogates in Unicode escapes fail parsing ({@code SPEC-12})
 * @param allowNegativeZero    whether {@code -0} is accepted as {@code 0L} by the int64 parser ({@code SPEC-11})
 * @param rejectBlankLines     whether empty or whitespace-only input lines produce an error ({@code SPEC-13})
 */
public record EngineConfig(
        ResourceLimits resourceLimits,
        boolean rejectUnknownFields,
        boolean rejectLoneSurrogates,
        boolean allowNegativeZero,
        boolean rejectBlankLines
) {

    public EngineConfig {
        Objects.requireNonNull(resourceLimits, "resourceLimits must not be null");
    }

    /**
     * Returns the strict baseline configuration with production resource bounds.
     */
    public static EngineConfig defaults() {
        return new EngineConfig(
                ResourceLimits.defaults(),
                true,
                true,
                true,
                true
        );
    }
}
