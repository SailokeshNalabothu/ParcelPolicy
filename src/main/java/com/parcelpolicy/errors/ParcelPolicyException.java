package com.parcelpolicy.errors;

import java.util.Objects;

/**
 * Base checked exception for recoverable request-level pipeline failures.
 *
 * <p>Checked semantics enforce explicit handling in {@code LineProcessor} so a malformed line
 * produces an isolated error result instead of terminating the stream.
 */
public abstract class ParcelPolicyException extends Exception {

    private static final long serialVersionUID = 1L;

    private final ErrorCode errorCode;

    protected ParcelPolicyException(ErrorCode errorCode, String message) {
        super(requireMessage(message));
        this.errorCode = Objects.requireNonNull(errorCode, "errorCode must not be null");
    }

    protected ParcelPolicyException(ErrorCode errorCode, String message, Throwable cause) {
        super(requireMessage(message), cause);
        this.errorCode = Objects.requireNonNull(errorCode, "errorCode must not be null");
    }

    private static String requireMessage(String message) {
        if (message == null || message.isBlank()) {
            throw new IllegalArgumentException("message must not be null or blank");
        }
        return message;
    }

    public ErrorCode errorCode() {
        return errorCode;
    }

    public ErrorCategory category() {
        return errorCode.category();
    }
}
