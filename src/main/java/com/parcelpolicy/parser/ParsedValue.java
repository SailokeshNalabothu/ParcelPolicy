package com.parcelpolicy.parser;

import com.parcelpolicy.errors.SourcePosition;

import java.util.Objects;

/**
 * Immutable scalar value parsed from a flat JSON object.
 *
 * <p>Nested JSON objects and arrays are intentionally excluded by the contract grammar.
 */
public sealed interface ParsedValue
        permits ParsedValue.StringValue,
                ParsedValue.IntegerValue,
                ParsedValue.BooleanValue,
                ParsedValue.NullValue {

    SourcePosition position();

    record StringValue(String value, SourcePosition position) implements ParsedValue {
        public StringValue {
            Objects.requireNonNull(value, "value must not be null");
            Objects.requireNonNull(position, "position must not be null");
        }
    }

    record IntegerValue(long value, SourcePosition position) implements ParsedValue {
        public IntegerValue {
            Objects.requireNonNull(position, "position must not be null");
        }
    }

    record BooleanValue(boolean value, SourcePosition position) implements ParsedValue {
        public BooleanValue {
            Objects.requireNonNull(position, "position must not be null");
        }
    }

    record NullValue(SourcePosition position) implements ParsedValue {
        public NullValue {
            Objects.requireNonNull(position, "position must not be null");
        }
    }
}
