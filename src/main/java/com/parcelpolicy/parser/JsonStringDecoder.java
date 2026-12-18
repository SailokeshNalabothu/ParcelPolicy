package com.parcelpolicy.parser;

import com.parcelpolicy.config.EngineConfig;
import com.parcelpolicy.config.ResourceLimits;
import com.parcelpolicy.errors.ErrorCode;
import com.parcelpolicy.errors.JsonParseException;
import com.parcelpolicy.errors.ResourceLimitException;
import com.parcelpolicy.errors.SourcePosition;

/**
 * Strict RFC 8259 JSON string decoder enforcing escape validation, unescaped control-character
 * rejection, Unicode escape limits, and surrogate-pair policy.
 */
final class JsonStringDecoder {

    private static final int UNICODE_HEX_LENGTH = 4;

    private JsonStringDecoder() {
    }

    static String readString(ParserCursor cursor, EngineConfig config, int[] unicodeEscapeCount)
            throws JsonParseException, ResourceLimitException {
        ResourceLimits limits = config.resourceLimits();
        SourcePosition openQuotePos = cursor.position();

        char openQuote = cursor.advance();
        if (openQuote != '"') {
            throw new JsonParseException(
                    ErrorCode.INVALID_JSON_SYNTAX,
                    "Expected '\"' at start of JSON string",
                    openQuotePos
            );
        }

        StringBuilder decoded = new StringBuilder();
        while (cursor.hasRemaining()) {
            SourcePosition charPos = cursor.position();
            char ch = cursor.advance();

            if (ch == '"') {
                return decoded.toString();
            }
            if (ch < 0x20) {
                throw new JsonParseException(
                        ErrorCode.UNESCAPED_CONTROL_CHAR,
                        "Unescaped control character in JSON string",
                        charPos
                );
            }
            if (ch == '\\') {
                decodeEscape(cursor, config, unicodeEscapeCount, decoded, charPos);
            } else {
                appendLiteralChar(cursor, config, ch, charPos, decoded);
            }
        }

        throw new JsonParseException(
                ErrorCode.UNEXPECTED_EOF,
                "Unterminated JSON string literal",
                openQuotePos
        );
    }

    private static void decodeEscape(
            ParserCursor cursor,
            EngineConfig config,
            int[] unicodeEscapeCount,
            StringBuilder decoded,
            SourcePosition backslashPos
    ) throws JsonParseException, ResourceLimitException {
        if (!cursor.hasRemaining()) {
            throw new JsonParseException(
                    ErrorCode.UNEXPECTED_EOF,
                    "Incomplete escape sequence at end of input",
                    cursor.position()
            );
        }
        SourcePosition escPos = cursor.position();
        char esc = cursor.advance();
        ResourceLimits limits = config.resourceLimits();

        switch (esc) {
            case '"' -> appendBounded(decoded, '"', limits);
            case '\\' -> appendBounded(decoded, '\\', limits);
            case '/' -> appendBounded(decoded, '/', limits);
            case 'b' -> appendBounded(decoded, '\b', limits);
            case 'f' -> appendBounded(decoded, '\f', limits);
            case 'n' -> appendBounded(decoded, '\n', limits);
            case 'r' -> appendBounded(decoded, '\r', limits);
            case 't' -> appendBounded(decoded, '\t', limits);
            case 'u' -> decodeUnicodeEscape(cursor, config, unicodeEscapeCount, decoded, backslashPos);
            default -> throw new JsonParseException(
                    ErrorCode.INVALID_ESCAPE_SEQUENCE,
                    "Unsupported JSON escape sequence",
                    escPos
            );
        }
    }

    private static void decodeUnicodeEscape(
            ParserCursor cursor,
            EngineConfig config,
            int[] unicodeEscapeCount,
            StringBuilder decoded,
            SourcePosition escapeStartPos
    ) throws JsonParseException, ResourceLimitException {
        ResourceLimits limits = config.resourceLimits();
        char highUnit = readHexCodeUnit(cursor, limits, unicodeEscapeCount);

        if (config.rejectLoneSurrogates()) {
            if (Character.isHighSurrogate(highUnit)) {
                char lowUnit = readTrailingLowSurrogate(cursor, limits, unicodeEscapeCount, escapeStartPos);
                appendBoundedPair(decoded, highUnit, lowUnit, limits);
                return;
            }
            if (Character.isLowSurrogate(highUnit)) {
                throw new JsonParseException(
                        ErrorCode.INVALID_SURROGATE_PAIR,
                        "Unpaired low surrogate in Unicode escape",
                        escapeStartPos
                );
            }
        }
        appendBounded(decoded, highUnit, limits);
    }

    private static char readTrailingLowSurrogate(
            ParserCursor cursor,
            ResourceLimits limits,
            int[] unicodeEscapeCount,
            SourcePosition highSurrogatePos
    ) throws JsonParseException, ResourceLimitException {
        if (!cursor.hasRemaining()) {
            throw new JsonParseException(
                    ErrorCode.UNEXPECTED_EOF,
                    "Unexpected end of input after high surrogate escape",
                    cursor.position()
            );
        }
        if (cursor.peek() != '\\') {
            throw new JsonParseException(
                    ErrorCode.INVALID_SURROGATE_PAIR,
                    "High surrogate must be followed by a low surrogate escape",
                    highSurrogatePos
            );
        }
        cursor.advance(); // consume '\'
        if (!cursor.hasRemaining()) {
            throw new JsonParseException(
                    ErrorCode.UNEXPECTED_EOF,
                    "Incomplete escape sequence after high surrogate",
                    cursor.position()
            );
        }
        if (cursor.peek() != 'u') {
            throw new JsonParseException(
                    ErrorCode.INVALID_SURROGATE_PAIR,
                    "High surrogate must be followed by a Unicode low surrogate escape",
                    highSurrogatePos
            );
        }
        cursor.advance(); // consume 'u'
        char lowUnit = readHexCodeUnit(cursor, limits, unicodeEscapeCount);
        if (!Character.isLowSurrogate(lowUnit)) {
            throw new JsonParseException(
                    ErrorCode.INVALID_SURROGATE_PAIR,
                    "High surrogate followed by non-low-surrogate code unit",
                    highSurrogatePos
            );
        }
        return lowUnit;
    }

    private static char readHexCodeUnit(
            ParserCursor cursor,
            ResourceLimits limits,
            int[] unicodeEscapeCount
    ) throws JsonParseException, ResourceLimitException {
        unicodeEscapeCount[0]++;
        if (unicodeEscapeCount[0] > limits.maxUnicodeEscapes()) {
            throw new ResourceLimitException(
                    ErrorCode.MAX_UNICODE_ESCAPES_EXCEEDED,
                    "Unicode escape count exceeded configured limit",
                    "maxUnicodeEscapes",
                    limits.maxUnicodeEscapes(),
                    unicodeEscapeCount[0]
            );
        }

        int value = 0;
        for (int i = 0; i < UNICODE_HEX_LENGTH; i++) {
            if (!cursor.hasRemaining()) {
                throw new JsonParseException(
                        ErrorCode.UNEXPECTED_EOF,
                        "Truncated Unicode escape sequence",
                        cursor.position()
                );
            }
            SourcePosition digitPos = cursor.position();
            char hexChar = cursor.advance();
            int digit = asciiHexDigit(hexChar);
            if (digit < 0) {
                throw new JsonParseException(
                        ErrorCode.INVALID_UNICODE_ESCAPE,
                        "Invalid hexadecimal digit in Unicode escape",
                        digitPos
                );
            }
            value = (value << 4) | digit;
        }
        return (char) value;
    }

    private static int asciiHexDigit(char ch) {
        if (ch >= '0' && ch <= '9') {
            return ch - '0';
        }
        if (ch >= 'a' && ch <= 'f') {
            return 10 + (ch - 'a');
        }
        if (ch >= 'A' && ch <= 'F') {
            return 10 + (ch - 'A');
        }
        return -1;
    }

    private static void appendLiteralChar(
            ParserCursor cursor,
            EngineConfig config,
            char ch,
            SourcePosition charPos,
            StringBuilder decoded
    ) throws JsonParseException, ResourceLimitException {
        ResourceLimits limits = config.resourceLimits();
        if (config.rejectLoneSurrogates() && Character.isSurrogate(ch)) {
            if (Character.isLowSurrogate(ch)) {
                throw new JsonParseException(
                        ErrorCode.INVALID_SURROGATE_PAIR,
                        "Unpaired low surrogate character in JSON string",
                        charPos
                );
            }
            if (!cursor.hasRemaining()) {
                throw new JsonParseException(
                        ErrorCode.UNEXPECTED_EOF,
                        "Unexpected end of input after high surrogate character",
                        cursor.position()
                );
            }
            char next = cursor.peek();
            if (!Character.isLowSurrogate(next)) {
                throw new JsonParseException(
                        ErrorCode.INVALID_SURROGATE_PAIR,
                        "Unpaired high surrogate character in JSON string",
                        charPos
                );
            }
            cursor.advance();
            appendBoundedPair(decoded, ch, next, limits);
            return;
        }
        appendBounded(decoded, ch, limits);
    }

    private static void appendBounded(StringBuilder decoded, char ch, ResourceLimits limits)
            throws ResourceLimitException {
        int nextLength = decoded.length() + 1;
        if (nextLength > limits.maxStringLength()) {
            throw new ResourceLimitException(
                    ErrorCode.MAX_STRING_LENGTH_EXCEEDED,
                    "JSON string length exceeded configured limit",
                    "maxStringLength",
                    limits.maxStringLength(),
                    nextLength
            );
        }
        decoded.append(ch);
    }

    private static void appendBoundedPair(
            StringBuilder decoded,
            char high,
            char low,
            ResourceLimits limits
    ) throws ResourceLimitException {
        int nextLength = decoded.length() + 2;
        if (nextLength > limits.maxStringLength()) {
            throw new ResourceLimitException(
                    ErrorCode.MAX_STRING_LENGTH_EXCEEDED,
                    "JSON string length exceeded configured limit",
                    "maxStringLength",
                    limits.maxStringLength(),
                    nextLength
            );
        }
        decoded.append(high).append(low);
    }
}
