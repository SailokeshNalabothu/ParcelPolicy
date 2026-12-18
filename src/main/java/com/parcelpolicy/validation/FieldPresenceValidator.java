package com.parcelpolicy.validation;

import com.parcelpolicy.errors.ErrorCode;
import com.parcelpolicy.errors.RequestValidationException;
import com.parcelpolicy.errors.ValidationStage;
import com.parcelpolicy.parser.ParsedJsonObject;

import java.util.Objects;

/**
 * Field-presence validation layer verifying that all mandatory fields exist in the parsed object.
 */
public final class FieldPresenceValidator {

    public void validate(ParsedJsonObject parsed, RequestSchema<?> schema)
            throws RequestValidationException {
        Objects.requireNonNull(parsed, "parsed must not be null");
        Objects.requireNonNull(schema, "schema must not be null");
        for (FieldDefinition requiredField : schema.requiredFields()) {
            if (!parsed.containsKey(requiredField.name())) {
                throw new RequestValidationException(
                        ErrorCode.MISSING_REQUIRED_FIELD,
                        ValidationStage.PRESENCE,
                        requiredField.name(),
                        "Mandatory field is missing: " + requiredField.name()
                );
            }
        }
    }
}
