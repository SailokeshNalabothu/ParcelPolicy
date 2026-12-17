package com.parcelpolicy.errors;

import java.io.Serializable;

/**
 * Immutable input location associated with a parse or structural error.
 *
 * @param line       1-based input line number ({@code >= 1})
 * @param column     1-based UTF-16 character column within the line ({@code >= 1})
 * @param charOffset 0-based UTF-16 offset from the start of the line ({@code >= 0})
 */
public record SourcePosition(long line, int column, int charOffset) implements Serializable {

    private static final long serialVersionUID = 1L;

    public SourcePosition {
        if (line < 1L) {
            throw new IllegalArgumentException("line must be >= 1");
        }
        if (column < 1) {
            throw new IllegalArgumentException("column must be >= 1");
        }
        if (charOffset < 0) {
            throw new IllegalArgumentException("charOffset must be >= 0");
        }
    }

    public static SourcePosition of(long line, int column, int charOffset) {
        return new SourcePosition(line, column, charOffset);
    }

    public static SourcePosition lineStart(long line) {
        return new SourcePosition(line, 1, 0);
    }
}
