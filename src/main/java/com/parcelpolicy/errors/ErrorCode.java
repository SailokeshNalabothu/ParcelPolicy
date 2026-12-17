package com.parcelpolicy.errors;

import java.util.Objects;

/**
 * Stable machine-readable error codes produced by ParcelPolicy pipeline stages.
 *
 * <p>External serialized error mappings remain governed by {@code SPEC-10}.
 */
public enum ErrorCode {

    // Syntax errors
    INVALID_UTF8(ErrorCategory.SYNTAX, "ERR_INVALID_UTF8"),
    EMPTY_INPUT_LINE(ErrorCategory.SYNTAX, "ERR_EMPTY_INPUT_LINE"),
    INVALID_JSON_SYNTAX(ErrorCategory.SYNTAX, "ERR_INVALID_JSON_SYNTAX"),
    UNEXPECTED_EOF(ErrorCategory.SYNTAX, "ERR_UNEXPECTED_EOF"),
    TRAILING_CONTENT(ErrorCategory.SYNTAX, "ERR_TRAILING_CONTENT"),
    INVALID_ESCAPE_SEQUENCE(ErrorCategory.SYNTAX, "ERR_INVALID_ESCAPE_SEQUENCE"),
    UNESCAPED_CONTROL_CHAR(ErrorCategory.SYNTAX, "ERR_UNESCAPED_CONTROL_CHAR"),
    INVALID_UNICODE_ESCAPE(ErrorCategory.SYNTAX, "ERR_INVALID_UNICODE_ESCAPE"),
    INVALID_SURROGATE_PAIR(ErrorCategory.SYNTAX, "ERR_INVALID_SURROGATE_PAIR"),
    INVALID_INT64_SYNTAX(ErrorCategory.SYNTAX, "ERR_INVALID_INT64_SYNTAX"),
    INT64_OUT_OF_RANGE(ErrorCategory.SYNTAX, "ERR_INT64_OUT_OF_RANGE"),

    // Structural errors
    UNSUPPORTED_NESTED_STRUCTURE(ErrorCategory.STRUCTURE, "ERR_UNSUPPORTED_NESTED_STRUCTURE"),
    DUPLICATE_KEY(ErrorCategory.STRUCTURE, "ERR_DUPLICATE_KEY"),
    UNKNOWN_FIELD(ErrorCategory.STRUCTURE, "ERR_UNKNOWN_FIELD"),

    // Validation errors
    MISSING_REQUIRED_FIELD(ErrorCategory.VALIDATION, "ERR_MISSING_REQUIRED_FIELD"),
    INVALID_FIELD_TYPE(ErrorCategory.VALIDATION, "ERR_INVALID_FIELD_TYPE"),
    DOMAIN_VALIDATION_FAILED(ErrorCategory.VALIDATION, "ERR_DOMAIN_VALIDATION_FAILED"),

    // Resource protection errors
    MAX_LINE_LENGTH_EXCEEDED(ErrorCategory.RESOURCE_LIMIT, "ERR_MAX_LINE_LENGTH_EXCEEDED"),
    MAX_INPUT_SIZE_EXCEEDED(ErrorCategory.RESOURCE_LIMIT, "ERR_MAX_INPUT_SIZE_EXCEEDED"),
    MAX_FIELD_COUNT_EXCEEDED(ErrorCategory.RESOURCE_LIMIT, "ERR_MAX_FIELD_COUNT_EXCEEDED"),
    MAX_STRING_LENGTH_EXCEEDED(ErrorCategory.RESOURCE_LIMIT, "ERR_MAX_STRING_LENGTH_EXCEEDED"),
    MAX_UNICODE_ESCAPES_EXCEEDED(ErrorCategory.RESOURCE_LIMIT, "ERR_MAX_UNICODE_ESCAPES_EXCEEDED"),

    // Fatal stream / configuration errors
    IO_FAILURE(ErrorCategory.INTERNAL_IO, "ERR_IO_FAILURE");

    private final ErrorCategory category;
    private final String code;

    ErrorCode(ErrorCategory category, String code) {
        this.category = Objects.requireNonNull(category, "category must not be null");
        this.code = Objects.requireNonNull(code, "code must not be null");
    }

    public ErrorCategory category() {
        return category;
    }

    public String code() {
        return code;
    }
}
