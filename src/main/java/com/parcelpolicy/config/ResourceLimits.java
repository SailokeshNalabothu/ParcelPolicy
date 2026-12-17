package com.parcelpolicy.config;

/**
 * Immutable resource and DoS-protection limits enforced across stream reading and JSON parsing.
 *
 * <p>Safe defaults bound line length, total stream size (unless explicitly set to
 * {@link #UNBOUNDED_INPUT_SIZE}), JSON field count, string length, and Unicode escape counts.
 * Pending final confirmation via {@code SPEC-14}.
 *
 * @param maxLineLengthBytes maximum permitted UTF-8 byte length of a single input line (must be {@code > 0})
 * @param maxInputSizeBytes  maximum permitted total input stream bytes, or {@link #UNBOUNDED_INPUT_SIZE}
 * @param maxFieldCount      maximum permitted key-value entries in one JSON object (must be {@code > 0})
 * @param maxStringLength    maximum permitted decoded length of any JSON string/key (must be {@code > 0})
 * @param maxUnicodeEscapes  maximum permitted Unicode escape sequences per line (must be {@code >= 0})
 */
public record ResourceLimits(
        int maxLineLengthBytes,
        long maxInputSizeBytes,
        int maxFieldCount,
        int maxStringLength,
        int maxUnicodeEscapes
) {

    /** Sentinel indicating no total byte limit on continuous streaming input. */
    public static final long UNBOUNDED_INPUT_SIZE = -1L;

    /** Default maximum UTF-8 bytes per line (64 KiB). */
    public static final int DEFAULT_MAX_LINE_LENGTH_BYTES = 65_536;

    /** Default maximum total stream bytes per invocation (100 MiB). */
    public static final long DEFAULT_MAX_INPUT_SIZE_BYTES = 104_857_600L;

    /** Default maximum JSON fields allowed per flat request object. */
    public static final int DEFAULT_MAX_FIELD_COUNT = 64;

    /** Default maximum decoded UTF-16 char length per JSON key or string value (16 Ki chars). */
    public static final int DEFAULT_MAX_STRING_LENGTH = 16_384;

    /** Default maximum Unicode escape sequences allowed per input line. */
    public static final int DEFAULT_MAX_UNICODE_ESCAPES = 4_096;

    public ResourceLimits {
        if (maxLineLengthBytes <= 0) {
            throw new IllegalArgumentException("maxLineLengthBytes must be > 0");
        }
        if (maxInputSizeBytes != UNBOUNDED_INPUT_SIZE && maxInputSizeBytes <= 0L) {
            throw new IllegalArgumentException(
                    "maxInputSizeBytes must be > 0 or UNBOUNDED_INPUT_SIZE (-1)");
        }
        if (maxFieldCount <= 0) {
            throw new IllegalArgumentException("maxFieldCount must be > 0");
        }
        if (maxStringLength <= 0) {
            throw new IllegalArgumentException("maxStringLength must be > 0");
        }
        if (maxUnicodeEscapes < 0) {
            throw new IllegalArgumentException("maxUnicodeEscapes must be >= 0");
        }
    }

    /**
     * Returns bounded production-safe default limits.
     */
    public static ResourceLimits defaults() {
        return new ResourceLimits(
                DEFAULT_MAX_LINE_LENGTH_BYTES,
                DEFAULT_MAX_INPUT_SIZE_BYTES,
                DEFAULT_MAX_FIELD_COUNT,
                DEFAULT_MAX_STRING_LENGTH,
                DEFAULT_MAX_UNICODE_ESCAPES
        );
    }

    /**
     * Returns safe per-line and per-token defaults with unbounded total stream size for daemon/pipe usage.
     */
    public static ResourceLimits unboundedStreamDefaults() {
        return new ResourceLimits(
                DEFAULT_MAX_LINE_LENGTH_BYTES,
                UNBOUNDED_INPUT_SIZE,
                DEFAULT_MAX_FIELD_COUNT,
                DEFAULT_MAX_STRING_LENGTH,
                DEFAULT_MAX_UNICODE_ESCAPES
        );
    }

    /**
     * Returns {@code true} if total input stream byte size is capped.
     */
    public boolean hasInputSizeLimit() {
        return maxInputSizeBytes != UNBOUNDED_INPUT_SIZE;
    }
}
