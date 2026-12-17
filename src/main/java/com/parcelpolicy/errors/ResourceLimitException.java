package com.parcelpolicy.errors;

/**
 * Exception raised when an untrusted request or stream exceeds configured resource bounds.
 */
public final class ResourceLimitException extends ParcelPolicyException {

    private static final long serialVersionUID = 1L;

    private final String limitName;
    private final long configuredLimit;
    private final long observedValue;

    public ResourceLimitException(
            ErrorCode errorCode,
            String message,
            String limitName,
            long configuredLimit,
            long observedValue
    ) {
        super(errorCode, message);
        if (limitName == null || limitName.isBlank()) {
            throw new IllegalArgumentException("limitName must not be null or blank");
        }
        if (observedValue < 0L) {
            throw new IllegalArgumentException("observedValue must be >= 0");
        }
        this.limitName = limitName;
        this.configuredLimit = configuredLimit;
        this.observedValue = observedValue;
    }

    public String limitName() {
        return limitName;
    }

    public long configuredLimit() {
        return configuredLimit;
    }

    public long observedValue() {
        return observedValue;
    }
}
