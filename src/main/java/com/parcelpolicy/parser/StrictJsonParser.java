package com.parcelpolicy.parser;

import com.parcelpolicy.config.EngineConfig;
import com.parcelpolicy.config.ResourceLimits;
import com.parcelpolicy.errors.ErrorCode;
import com.parcelpolicy.errors.JsonParseException;
import com.parcelpolicy.errors.ResourceLimitException;
import com.parcelpolicy.errors.SourcePosition;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * Stateless, cursor-based custom JSON parser for the permitted flat JSON object subset.
 *
 * <p>Validates object delimiters, colons, commas, double-quoted strings, RFC 8259 whitespace,
 * duplicate keys (post-escape canonicalization), nesting rejection, trailing garbage, incomplete
 * input, and resource limits without using any external JSON library.
 */
public final class StrictJsonParser {

    private final EngineConfig config;

    public StrictJsonParser(EngineConfig config) {
        this.config = Objects.requireNonNull(config, "config must not be null");
    }

    /**
     * Parses a single input line into an immutable {@link ParsedJsonObject}.
     *
     * @param lineNumber 1-based line number used for error reporting
     * @param line       decoded UTF-8 line content without trailing line terminator
     * @return immutable flat JSON object
     * @throws JsonParseException     on syntax, nesting, duplicate-key, or int64 errors
     * @throws ResourceLimitException on field-count, string-length, or Unicode-escape limits
     */
    public ParsedJsonObject parseObject(long lineNumber, String line)
            throws JsonParseException, ResourceLimitException {
        if (lineNumber < 1L) {
            throw new IllegalArgumentException("lineNumber must be >= 1");
        }
        Objects.requireNonNull(line, "line must not be null");

        ParserCursor cursor = new ParserCursor(lineNumber, line);
        cursor.skipJsonWhitespace();
        if (!cursor.hasRemaining()) {
            throw new JsonParseException(
                    ErrorCode.EMPTY_INPUT_LINE,
                    "Input line contains no JSON object",
                    cursor.position()
            );
        }

        SourcePosition openBracePos = cursor.position();
        char first = cursor.peek();
        if (first == '[') {
            throw new JsonParseException(
                    ErrorCode.UNSUPPORTED_NESTED_STRUCTURE,
                    "Top-level JSON arrays are not supported; expected flat JSON object",
                    openBracePos
            );
        }
        if (first != '{') {
            throw new JsonParseException(
                    ErrorCode.INVALID_JSON_SYNTAX,
                    "Expected '{' at start of JSON object",
                    openBracePos
            );
        }
        cursor.advance();
        cursor.skipJsonWhitespace();

        if (!cursor.hasRemaining()) {
            throw new JsonParseException(
                    ErrorCode.UNEXPECTED_EOF,
                    "Unexpected end of input after '{'",
                    cursor.position()
            );
        }
        if (cursor.peek() == '}') {
            cursor.advance();
            ensureNoTrailingContent(cursor);
            return ParsedJsonObject.empty();
        }

        Map<String, ParsedValue> entries = parseMemberLoop(cursor);
        ensureNoTrailingContent(cursor);
        return new ParsedJsonObject(entries);
    }

    private Map<String, ParsedValue> parseMemberLoop(ParserCursor cursor)
            throws JsonParseException, ResourceLimitException {
        ResourceLimits limits = config.resourceLimits();
        Map<String, ParsedValue> entries = new LinkedHashMap<>();
        int[] unicodeEscapeCount = new int[]{0};

        while (true) {
            cursor.skipJsonWhitespace();
            if (!cursor.hasRemaining()) {
                throw new JsonParseException(
                        ErrorCode.UNEXPECTED_EOF,
                        "Unexpected end of input while expecting object field key",
                        cursor.position()
                );
            }

            SourcePosition keyPos = cursor.position();
            char keyStart = cursor.peek();
            if (keyStart == '}') {
                throw new JsonParseException(
                        ErrorCode.INVALID_JSON_SYNTAX,
                        "Trailing comma before '}' is not permitted",
                        keyPos
                );
            }
            if (keyStart != '"') {
                throw new JsonParseException(
                        ErrorCode.INVALID_JSON_SYNTAX,
                        "Expected double-quoted JSON field key",
                        keyPos
                );
            }

            int nextFieldCount = entries.size() + 1;
            if (nextFieldCount > limits.maxFieldCount()) {
                throw new ResourceLimitException(
                        ErrorCode.MAX_FIELD_COUNT_EXCEEDED,
                        "JSON field count exceeded configured limit",
                        "maxFieldCount",
                        limits.maxFieldCount(),
                        nextFieldCount
                );
            }

            String key = JsonStringDecoder.readString(cursor, config, unicodeEscapeCount);
            if (entries.containsKey(key)) {
                throw new JsonParseException(
                        ErrorCode.DUPLICATE_KEY,
                        "Duplicate JSON key detected",
                        keyPos
                );
            }

            cursor.skipJsonWhitespace();
            if (!cursor.hasRemaining()) {
                throw new JsonParseException(
                        ErrorCode.UNEXPECTED_EOF,
                        "Unexpected end of input while expecting ':' after field key",
                        cursor.position()
                );
            }
            if (cursor.peek() != ':') {
                throw new JsonParseException(
                        ErrorCode.INVALID_JSON_SYNTAX,
                        "Expected ':' key-value separator",
                        cursor.position()
                );
            }
            cursor.advance();

            cursor.skipJsonWhitespace();
            if (!cursor.hasRemaining()) {
                throw new JsonParseException(
                        ErrorCode.UNEXPECTED_EOF,
                        "Unexpected end of input while expecting field value",
                        cursor.position()
                );
            }

            ParsedValue value = parseScalarValue(cursor, unicodeEscapeCount);
            entries.put(key, value);

            cursor.skipJsonWhitespace();
            if (!cursor.hasRemaining()) {
                throw new JsonParseException(
                        ErrorCode.UNEXPECTED_EOF,
                        "Unexpected end of input while expecting ',' or '}'",
                        cursor.position()
                );
            }
            char delimiter = cursor.peek();
            if (delimiter == ',') {
                cursor.advance();
                continue;
            }
            if (delimiter == '}') {
                cursor.advance();
                break;
            }
            throw new JsonParseException(
                    ErrorCode.INVALID_JSON_SYNTAX,
                    "Expected ',' or '}' after JSON field value",
                    cursor.position()
            );
        }
        return entries;
    }

    private ParsedValue parseScalarValue(ParserCursor cursor, int[] unicodeEscapeCount)
            throws JsonParseException, ResourceLimitException {
        SourcePosition valuePos = cursor.position();
        char ch = cursor.peek();

        if (ch == '{' || ch == '[') {
            throw new JsonParseException(
                    ErrorCode.UNSUPPORTED_NESTED_STRUCTURE,
                    "Nested JSON objects and arrays are not supported",
                    valuePos
            );
        }
        if (ch == '"') {
            String str = JsonStringDecoder.readString(cursor, config, unicodeEscapeCount);
            return new ParsedValue.StringValue(str, valuePos);
        }
        if (ch == '-' || (ch >= '0' && ch <= '9')) {
            long number = StrictInt64Parser.readInt64(cursor, config.allowNegativeZero());
            return new ParsedValue.IntegerValue(number, valuePos);
        }
        if (ch == 't') {
            expectKeyword(cursor, "true");
            return new ParsedValue.BooleanValue(true, valuePos);
        }
        if (ch == 'f') {
            expectKeyword(cursor, "false");
            return new ParsedValue.BooleanValue(false, valuePos);
        }
        if (ch == 'n') {
            expectKeyword(cursor, "null");
            return new ParsedValue.NullValue(valuePos);
        }

        throw new JsonParseException(
                ErrorCode.INVALID_JSON_SYNTAX,
                "Unexpected character at start of JSON field value",
                valuePos
        );
    }

    private static void expectKeyword(ParserCursor cursor, String keyword) throws JsonParseException {
        for (int i = 0; i < keyword.length(); i++) {
            if (!cursor.hasRemaining()) {
                throw new JsonParseException(
                        ErrorCode.UNEXPECTED_EOF,
                        "Incomplete JSON literal",
                        cursor.position()
                );
            }
            SourcePosition pos = cursor.position();
            char ch = cursor.advance();
            if (ch != keyword.charAt(i)) {
                throw new JsonParseException(
                        ErrorCode.INVALID_JSON_SYNTAX,
                        "Invalid JSON literal token",
                        pos
                );
            }
        }
    }

    private static void ensureNoTrailingContent(ParserCursor cursor) throws JsonParseException {
        cursor.skipJsonWhitespace();
        if (cursor.hasRemaining()) {
            throw new JsonParseException(
                    ErrorCode.TRAILING_CONTENT,
                    "Unexpected trailing characters after closing '}'",
                    cursor.position()
            );
        }
    }
}
