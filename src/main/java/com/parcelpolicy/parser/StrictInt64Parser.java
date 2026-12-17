package com.parcelpolicy.parser;

import com.parcelpolicy.errors.ErrorCode;
import com.parcelpolicy.errors.JsonParseException;
import com.parcelpolicy.errors.SourcePosition;

/**
 * Overflow-safe signed 64-bit integer parser accumulating in negative space toward
 * {@link Long#MIN_VALUE}.
 *
 * <p>Rejects leading zeros, malformed signs, decimal points, exponent notation, and values outside
 * [{@link Long#MIN_VALUE}, {@link Long#MAX_VALUE}] without intermediate overflow or truncation.
 */
final class StrictInt64Parser {

    private static final int DECIMAL_RADIX = 10;

    private StrictInt64Parser() {
    }

    static long readInt64(ParserCursor cursor, boolean allowNegativeZero) throws JsonParseException {
        SourcePosition startPos = cursor.position();
        boolean negative = false;

        if (cursor.hasRemaining() && cursor.peek() == '-') {
            negative = true;
            cursor.advance();
            if (!cursor.hasRemaining()) {
                throw new JsonParseException(
                        ErrorCode.UNEXPECTED_EOF,
                        "Incomplete integer after '-' sign",
                        cursor.position()
                );
            }
        }

        char first = cursor.peek();
        if (!isAsciiDigit(first)) {
            throw new JsonParseException(
                    ErrorCode.INVALID_INT64_SYNTAX,
                    "Expected ASCII digit in signed 64-bit integer",
                    cursor.position()
            );
        }

        if (first == '0') {
            cursor.advance();
            validateZeroFollowUp(cursor);
            if (negative && !allowNegativeZero) {
                throw new JsonParseException(
                        ErrorCode.INVALID_INT64_SYNTAX,
                        "Negative zero is not permitted by configuration",
                        startPos
                );
            }
            return 0L;
        }

        long limit = negative ? Long.MIN_VALUE : -Long.MAX_VALUE;
        long multMin = limit / DECIMAL_RADIX;
        long acc = -(cursor.advance() - '0');
        boolean overflowed = false;

        while (cursor.hasRemaining()) {
            char ch = cursor.peek();
            if (isAsciiDigit(ch)) {
                cursor.advance();
                int digit = ch - '0';
                if (!overflowed) {
                    if (acc < multMin) {
                        overflowed = true;
                    } else {
                        acc *= DECIMAL_RADIX;
                        if (acc < limit + digit) {
                            overflowed = true;
                        } else {
                            acc -= digit;
                        }
                    }
                }
            } else if (isUnsupportedNumericSuffix(ch)) {
                throw new JsonParseException(
                        ErrorCode.INVALID_INT64_SYNTAX,
                        "Decimal and exponent notation are not supported for signed 64-bit integers",
                        cursor.position()
                );
            } else {
                break;
            }
        }

        if (overflowed) {
            throw new JsonParseException(
                    ErrorCode.INT64_OUT_OF_RANGE,
                    "Integer literal exceeds signed 64-bit bounds",
                    startPos
            );
        }
        return negative ? acc : -acc;
    }

    private static void validateZeroFollowUp(ParserCursor cursor) throws JsonParseException {
        if (!cursor.hasRemaining()) {
            return;
        }
        char next = cursor.peek();
        if (isAsciiDigit(next)) {
            throw new JsonParseException(
                    ErrorCode.INVALID_INT64_SYNTAX,
                    "Leading zeros are not permitted in JSON integers",
                    cursor.position()
            );
        }
        if (isUnsupportedNumericSuffix(next)) {
            throw new JsonParseException(
                    ErrorCode.INVALID_INT64_SYNTAX,
                    "Decimal and exponent notation are not supported for signed 64-bit integers",
                    cursor.position()
            );
        }
    }

    private static boolean isAsciiDigit(char ch) {
        return ch >= '0' && ch <= '9';
    }

    private static boolean isUnsupportedNumericSuffix(char ch) {
        return ch == '.' || ch == 'e' || ch == 'E';
    }
}
