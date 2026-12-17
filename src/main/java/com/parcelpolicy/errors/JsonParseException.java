package com.parcelpolicy.errors;

import java.util.Objects;

/**
 * Exception raised by the custom JSON parser or strict UTF-8 line decoder with location metadata.
 */
public final class JsonParseException extends ParcelPolicyException {

    private static final long serialVersionUID = 1L;

    private final SourcePosition position;

    public JsonParseException(ErrorCode errorCode, String message, SourcePosition position) {
        super(errorCode, message);
        this.position = Objects.requireNonNull(position, "position must not be null");
    }

    public SourcePosition position() {
        return position;
    }
}
