package com.parcelpolicy.app;

import com.parcelpolicy.errors.ParcelPolicyException;

import java.util.Objects;

/**
 * Result of reading one physical line from {@link BoundedLineReader}.
 */
public sealed interface LineInput permits LineInput.TextLine, LineInput.LineFailure {

    long lineNumber();

    record TextLine(long lineNumber, String text) implements LineInput {
        public TextLine {
            if (lineNumber < 1L) {
                throw new IllegalArgumentException("lineNumber must be >= 1");
            }
            Objects.requireNonNull(text, "text must not be null");
        }
    }

    record LineFailure(long lineNumber, ParcelPolicyException failure) implements LineInput {
        public LineFailure {
            if (lineNumber < 1L) {
                throw new IllegalArgumentException("lineNumber must be >= 1");
            }
            Objects.requireNonNull(failure, "failure must not be null");
        }
    }
}
