package com.parcelpolicy.validation;

import com.parcelpolicy.errors.ErrorCode;
import com.parcelpolicy.errors.RequestValidationException;
import com.parcelpolicy.errors.ValidationStage;
import com.parcelpolicy.parser.ParsedJsonObject;
import com.parcelpolicy.parser.ParsedValue;

import java.util.Objects;
import java.util.Optional;

/**
 * Type validation layer enforcing exact JSON scalar types and nullability constraints per field.
 */
public final class TypeValidator {

    public void validate(ParsedJsonObject parsed, RequestSchema<?> schema)
            throws RequestValidationException {
        Objects.requireNonNull(parsed, "parsed must not be null");
        Objects.requireNonNull(schema, "schema must not be null");
        for (FieldDefinition field : schema.fields()) {
            Optional<ParsedValue> maybeValue = parsed.get(field.name());
            if (maybeValue.isEmpty()) {
                continue;
            }
            ParsedValue value = maybeValue.get();
            if (value instanceof ParsedValue.NullValue) {
                if (!field.nullable()) {
                    throw new RequestValidationException(
                            ErrorCode.INVALID_FIELD_TYPE,
                            ValidationStage.TYPE,
                            field.name(),
                            "Field must not be null: " + field.name()
                    );
                }
                continue;
            }
            if (!matchesExpectedType(value, field.expectedType())) {
                throw new RequestValidationException(
                        ErrorCode.INVALID_FIELD_TYPE,
                        ValidationStage.TYPE,
                        field.name(),
                        "Invalid type for field '" + field.name() + "'; expected " + field.expectedType()
                );
            }
        }
    }

    private static boolean matchesExpectedType(ParsedValue value, FieldExpectedType expectedType) {
        return switch (expectedType) {
            case STRING -> value instanceof ParsedValue.StringValue;
            case INT64 -> value instanceof ParsedValue.IntegerValue;
            case BOOLEAN -> value instanceof ParsedValue.BooleanValue;
        };
    }
}
