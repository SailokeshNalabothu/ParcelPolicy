package com.parcelpolicy.validation;

import com.parcelpolicy.parser.ParsedValue;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * Immutable container holding fields that have passed structural, presence, type, and domain validation.
 */
public final class ValidatedFields {

    private final Map<String, ParsedValue> fields;

    ValidatedFields(Map<String, ParsedValue> fields) {
        Objects.requireNonNull(fields, "fields must not be null");
        this.fields = Collections.unmodifiableMap(new LinkedHashMap<>(fields));
    }

    public boolean hasField(String fieldName) {
        return fields.containsKey(fieldName);
    }

    public boolean isNull(String fieldName) {
        return fields.get(fieldName) instanceof ParsedValue.NullValue;
    }

    public String requireString(String fieldName) {
        ParsedValue value = requireNonNullValue(fieldName);
        if (value instanceof ParsedValue.StringValue s) {
            return s.value();
        }
        throw new IllegalStateException("Field is not a string: " + fieldName);
    }

    public long requireInt64(String fieldName) {
        ParsedValue value = requireNonNullValue(fieldName);
        if (value instanceof ParsedValue.IntegerValue i) {
            return i.value();
        }
        throw new IllegalStateException("Field is not an int64: " + fieldName);
    }

    public boolean requireBoolean(String fieldName) {
        ParsedValue value = requireNonNullValue(fieldName);
        if (value instanceof ParsedValue.BooleanValue b) {
            return b.value();
        }
        throw new IllegalStateException("Field is not a boolean: " + fieldName);
    }

    private ParsedValue requireNonNullValue(String fieldName) {
        ParsedValue value = fields.get(fieldName);
        if (value == null || value instanceof ParsedValue.NullValue) {
            throw new IllegalStateException("Missing or null validated field: " + fieldName);
        }
        return value;
    }
}
