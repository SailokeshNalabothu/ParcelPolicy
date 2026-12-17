package com.parcelpolicy.parser;

import com.parcelpolicy.errors.ErrorCode;
import com.parcelpolicy.errors.JsonParseException;
import com.parcelpolicy.errors.SourcePosition;

import java.util.Objects;

/**
 * Stateful per-line character cursor tracking 1-based line, 1-based column, and 0-based index.
 *
 * <p>Strictly enforces RFC 8259 whitespace ({@code 0x20}, {@code 0x09}, {@code 0x0A}, {@code 0x0D})
 * rather than {@link Character#isWhitespace(char)}.
 */
final class ParserCursor {

    private final long lineNumber;
    private final String input;
    private final int length;
    private int index;

    ParserCursor(long lineNumber, String input) {
        if (lineNumber < 1L) {
            throw new IllegalArgumentException("lineNumber must be >= 1");
        }
        this.lineNumber = lineNumber;
        this.input = Objects.requireNonNull(input, "input must not be null");
        this.length = input.length();
        this.index = 0;
    }

    boolean hasRemaining() {
        return index < length;
    }

    char peek() throws JsonParseException {
        if (index >= length) {
            throw new JsonParseException(
                    ErrorCode.UNEXPECTED_EOF,
                    "Unexpected end of input",
                    position()
            );
        }
        return input.charAt(index);
    }

    char advance() throws JsonParseException {
        char ch = peek();
        index++;
        return ch;
    }

    void skipJsonWhitespace() {
        while (index < length && isJsonWhitespace(input.charAt(index))) {
            index++;
        }
    }

    SourcePosition position() {
        return SourcePosition.of(lineNumber, index + 1, index);
    }

    static boolean isJsonWhitespace(char ch) {
        return ch == ' ' || ch == '\t' || ch == '\n' || ch == '\r';
    }
}
