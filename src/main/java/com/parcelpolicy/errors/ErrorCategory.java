package com.parcelpolicy.errors;

/**
 * High-level error classification separating syntax, structure, validation, resource bounds, and I/O.
 */
public enum ErrorCategory {
    SYNTAX,
    STRUCTURE,
    VALIDATION,
    RESOURCE_LIMIT,
    INTERNAL_IO
}
