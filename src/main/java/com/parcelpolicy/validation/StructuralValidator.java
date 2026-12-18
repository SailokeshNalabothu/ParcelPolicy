package com.parcelpolicy.validation;

import com.parcelpolicy.config.EngineConfig;
import com.parcelpolicy.errors.ErrorCode;
import com.parcelpolicy.errors.RequestValidationException;
import com.parcelpolicy.errors.ValidationStage;
import com.parcelpolicy.parser.ParsedJsonObject;

import java.util.Objects;

/**
 * Structural validation layer executed after JSON syntax parsing.
 *
 * <p>Enforces the configured unknown-field policy ({@code SPEC-03}) without echoing untrusted key
 * payloads into validation exceptions.
 */
public final class StructuralValidator {

    public void validate(
            ParsedJsonObject parsed,
            RequestSchema<?> schema,
            EngineConfig config
    ) throws RequestValidationException {
        Objects.requireNonNull(parsed, "parsed must not be null");
        Objects.requireNonNull(schema, "schema must not be null");
        Objects.requireNonNull(config, "config must not be null");
        if (!config.rejectUnknownFields()) {
            return;
        }
        for (String key : parsed.keys()) {
            if (!schema.containsField(key)) {
                throw new RequestValidationException(
                        ErrorCode.UNKNOWN_FIELD,
                        ValidationStage.STRUCTURAL,
                        "Unknown JSON field is not permitted by contract schema"
                );
            }
        }
    }
}
