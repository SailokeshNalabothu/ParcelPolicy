package com.parcelpolicy.parser;

import com.parcelpolicy.config.EngineConfig;
import com.parcelpolicy.config.ResourceLimits;
import com.parcelpolicy.errors.ErrorCode;
import com.parcelpolicy.errors.JsonParseException;
import com.parcelpolicy.errors.ResourceLimitException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.stream.IntStream;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class StringEscapeAndControlCharTest {

    private final StrictJsonParser parser = new StrictJsonParser(EngineConfig.defaults());

    @ParameterizedTest
    @MethodSource("standardEscapes")
    void decodesAllStandardRfc8259EscapesInValuesAndKeys(String escapedSeq, char expectedChar) throws Exception {
        String json = "{\"k" + escapedSeq + "\":\"v" + escapedSeq + "\"}";
        ParsedJsonObject obj = parser.parseObject(1L, json);

        String expectedKey = "k" + expectedChar;
        String expectedVal = "v" + expectedChar;
        assertThat(obj.containsKey(expectedKey)).isTrue();
        assertThat(((ParsedValue.StringValue) obj.get(expectedKey).orElseThrow()).value()).isEqualTo(expectedVal);
    }

    private static Stream<Arguments> standardEscapes() {
        return Stream.of(
                Arguments.of("\\\"", '"'),
                Arguments.of("\\\\", '\\'),
                Arguments.of("\\/", '/'),
                Arguments.of("\\b", '\b'),
                Arguments.of("\\f", '\f'),
                Arguments.of("\\n", '\n'),
                Arguments.of("\\r", '\r'),
                Arguments.of("\\t", '\t')
        );
    }

    @ParameterizedTest
    @MethodSource("allAsciiControlCodePoints")
    void rejectsEveryUnescapedControlCharacterInValues(int codePoint) {
        String rawControl = String.valueOf((char) codePoint);
        String json = "{\"a\":\"x" + rawControl + "y\"}";

        assertThatThrownBy(() -> parser.parseObject(1L, json))
                .isInstanceOf(JsonParseException.class)
                .satisfies(ex -> {
                    JsonParseException parseEx = (JsonParseException) ex;
                    assertThat(parseEx.errorCode()).isEqualTo(ErrorCode.UNESCAPED_CONTROL_CHAR);
                    assertThat(parseEx.position().charOffset()).isEqualTo(7);
                });
    }

    @ParameterizedTest
    @MethodSource("allAsciiControlCodePoints")
    void rejectsEveryUnescapedControlCharacterInKeys(int codePoint) {
        String rawControl = String.valueOf((char) codePoint);
        String json = "{\"k" + rawControl + "\":1}";

        assertThatThrownBy(() -> parser.parseObject(1L, json))
                .isInstanceOf(JsonParseException.class)
                .satisfies(ex -> assertThat(((JsonParseException) ex).errorCode())
                        .isEqualTo(ErrorCode.UNESCAPED_CONTROL_CHAR));
    }

    @Test
    void allowsDel0x7FInsideJsonStringsPerRfc8259() throws Exception {
        ParsedJsonObject obj = parser.parseObject(1L, "{\"a\":\"\u007F\"}");

        assertThat(((ParsedValue.StringValue) obj.get("a").orElseThrow()).value()).isEqualTo("\u007F");
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{\"a\":\"\\a\"}",
            "{\"a\":\"\\'\"}",
            "{\"a\":\"\\x41\"}",
            "{\"a\":\"\\0\"}",
            "{\"a\":\"\\v\"}",
            "{\"a\":\"\\U0041\"}",
            "{\"a\":\"\\ \"}"
    })
    void rejectsUnsupportedEscapeSequences(String json) {
        assertThatThrownBy(() -> parser.parseObject(3L, json))
                .isInstanceOf(JsonParseException.class)
                .satisfies(ex -> {
                    JsonParseException parseEx = (JsonParseException) ex;
                    assertThat(parseEx.errorCode()).isEqualTo(ErrorCode.INVALID_ESCAPE_SEQUENCE);
                    assertThat(parseEx.position().line()).isEqualTo(3L);
                    assertThat(parseEx.position().charOffset()).isEqualTo(7);
                });
    }

    @Test
    void enforcesMaxStringLengthForLiteralsEscapesAndSurrogatePairs() throws Exception {
        ResourceLimits tight = new ResourceLimits(1024, 4096L, 10, 4, 16);
        StrictJsonParser bounded = new StrictJsonParser(new EngineConfig(tight, true, true, true, true));

        assertThat(((ParsedValue.StringValue) bounded.parseObject(1L, "{\"a\":\"1234\"}")
                .get("a").orElseThrow()).value()).isEqualTo("1234");
        assertThat(((ParsedValue.StringValue) bounded.parseObject(1L, "{\"a\":\"\\n\\t\\r\\\\\"}")
                .get("a").orElseThrow()).value()).isEqualTo("\n\t\r\\");

        assertThatThrownBy(() -> bounded.parseObject(1L, "{\"a\":\"12345\"}"))
                .isInstanceOf(ResourceLimitException.class)
                .satisfies(ex -> assertThat(((ResourceLimitException) ex).errorCode())
                        .isEqualTo(ErrorCode.MAX_STRING_LENGTH_EXCEEDED));

        assertThatThrownBy(() -> bounded.parseObject(1L, "{\"a\":\"123\\n5\"}"))
                .isInstanceOf(ResourceLimitException.class)
                .satisfies(ex -> assertThat(((ResourceLimitException) ex).errorCode())
                        .isEqualTo(ErrorCode.MAX_STRING_LENGTH_EXCEEDED));

        assertThatThrownBy(() -> bounded.parseObject(1L, "{\"a\":\"123\\uD83D\\uDE00\"}"))
                .isInstanceOf(ResourceLimitException.class)
                .satisfies(ex -> assertThat(((ResourceLimitException) ex).errorCode())
                        .isEqualTo(ErrorCode.MAX_STRING_LENGTH_EXCEEDED));
    }

    private static IntStream allAsciiControlCodePoints() {
        return IntStream.rangeClosed(0x00, 0x1F);
    }
}
