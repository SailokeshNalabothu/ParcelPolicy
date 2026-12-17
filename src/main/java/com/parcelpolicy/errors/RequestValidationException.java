package com.parcelpolicy.errors;

import java.util.Objects;
import java.util.Optional;

/**
 * Exception raised during structural, field-presence, type, or domain validation.
 *
 * <p>Stores the validation stage and optional field key name only; raw field values are excluded
 * to prevent sensitive data leakage in error responses or logs.
 */
public final class RequestValidationException extends ParcelPolicyException {

    private static final long serialVersionUID = 1L;

    private final ValidationStage stage;
    private final String fieldName;

    public RequestValidationException(
            ErrorCode errorCode,
            ValidationStage stage,
            String fieldName,
            String message
    ) {
        super(errorCode, message);
        this.stage = Objects.requireNonNull(stage, "stage must not be null");
        this.fieldName = (fieldName == null || fieldName.isBlank()) ? null : fieldName;
    }

    public RequestValidationException(ErrorCode errorCode, ValidationStage stage, String message) {
        this(errorCode, stage, null, message);
    }

    public ValidationStage stage() {
        return stage;
    }

    public Optional<String> fieldName() {
        return Optional.ofNullable(fieldName);
    }
}
