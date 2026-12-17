package com.parcelpolicy.errors;

/**
 * Explicit separation of parsing and validation stages per Section 7.
 */
public enum ValidationStage {
    SYNTAX,
    STRUCTURAL,
    PRESENCE,
    TYPE,
    DOMAIN
}
