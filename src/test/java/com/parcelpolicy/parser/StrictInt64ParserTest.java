package com.parcelpolicy.parser;

import com.parcelpolicy.config.EngineConfig;
import com.parcelpolicy.config.ResourceLimits;
import com.parcelpolicy.errors.ErrorCode;
import com.parcelpolicy.errors.JsonParseException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class StrictInt64ParserTest {

    private final StrictJsonParser parser = new StrictJsonParser(EngineConfig.defaults());

    @ParameterizedTest
    @CsvSource({
            "0, 0",
            "1, 1",
            "-1, -1",
            "9, 9",
            "-9, -9",
            "42, 42",
            "-42, -42",
            "9223372036854775806, 9223372036854775806",
            "9223372036854775807, 9223372036854775807",
            "-9223372036854775807, -9223372036854775807",
            "-9223372036854775808, -9223372036854775808"
    })
    void acceptsValidSigned64BitIntegersIncludingExactMinAndMax(String literal, long expected) throws Exception {
        ParsedJsonObject obj = parser.parseObject(1L, "{\"n\":" + literal + "}");

        ParsedValue.IntegerValue value = (ParsedValue.IntegerValue) obj.get("n").orElseThrow();
        assertThat(value.value()).isEqualTo(expected);
    }

    @Test
    void handlesNegativeZeroAccordingToEngineConfig() throws Exception {
        ParsedJsonObject accepted = parser.parseObject(1L, "{\"n\": -0}");
        assertThat(((ParsedValue.IntegerValue) accepted.get("n").orElseThrow()).value()).isZero();

        EngineConfig disallowNegZero = new EngineConfig(
                ResourceLimits.defaults(), true, true, false, true);
        StrictJsonParser strictParser = new StrictJsonParser(disallowNegZero);

        assertThatThrownBy(() -> strictParser.parseObject(2L, "{\"n\": -0}"))
                .isInstanceOf(JsonParseException.class)
                .satisfies(ex -> {
                    JsonParseException parseEx = (JsonParseException) ex;
                    assertThat(parseEx.errorCode()).isEqualTo(ErrorCode.INVALID_INT64_SYNTAX);
                    assertThat(parseEx.position().line()).isEqualTo(2L);
                    assertThat(parseEx.position().charOffset()).isEqualTo(6);
                });
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "9223372036854775808",
            "-9223372036854775809",
            "9223372036854775810",
            "-9223372036854775810",
            "92233720368547758070",
            "-92233720368547758080",
            "99999999999999999999",
            "-99999999999999999999",
            "18446744073709551615",
            "-18446744073709551616"
    })
    void rejectsOutOfRangeSigned64BitIntegersWithoutWraparound(String outOfRange) {
        assertThatThrownBy(() -> parser.parseObject(1L, "{\"n\": " + outOfRange + "}"))
                .isInstanceOf(JsonParseException.class)
                .satisfies(ex -> {
                    JsonParseException parseEx = (JsonParseException) ex;
                    assertThat(parseEx.errorCode()).isEqualTo(ErrorCode.INT64_OUT_OF_RANGE);
                    assertThat(parseEx.position().charOffset()).isEqualTo(6);
                });
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "00",
            "01",
            "007",
            "-00",
            "-01",
            "-0123",
            "--1",
            "-+1",
            "- 1",
            "0.0",
            "1.0",
            "1.",
            "-0.0",
            "-1.5",
            "0e0",
            "0E0",
            "1e5",
            "1E5",
            "1e+5",
            "1e-5",
            "-1e2",
            "9223372036854775808.0",
            "9223372036854775807e1"
    })
    void rejectsLeadingZerosMalformedSignsDecimalsAndExponents(String invalidNumeric) {
        assertThatThrownBy(() -> parser.parseObject(1L, "{\"n\": " + invalidNumeric + "}"))
                .isInstanceOf(JsonParseException.class)
                .satisfies(ex -> assertThat(((JsonParseException) ex).errorCode())
                        .isEqualTo(ErrorCode.INVALID_INT64_SYNTAX));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "+1",
            "+0",
            ".5",
            "-.5",
            "\uFF11",
            "\u0661",
            "123abc",
            "0_1",
            "1_000",
            "NaN",
            "Infinity"
    })
    void rejectsNonJsonNumericPrefixesAndTrailingTokenGarbage(String invalidToken) {
        assertThatThrownBy(() -> parser.parseObject(1L, "{\"n\": " + invalidToken + "}"))
                .isInstanceOf(JsonParseException.class)
                .satisfies(ex -> assertThat(((JsonParseException) ex).errorCode())
                        .isIn(ErrorCode.INVALID_JSON_SYNTAX, ErrorCode.INVALID_INT64_SYNTAX));
    }

    @Test
    void standaloneReadInt64RejectsMalformedSignAndEmptyInput() {
        ParserCursor plusCursor = new ParserCursor(1L, "+42");
        assertThatThrownBy(() -> StrictInt64Parser.readInt64(plusCursor, true))
                .isInstanceOf(JsonParseException.class)
                .satisfies(ex -> assertThat(((JsonParseException) ex).errorCode())
                        .isEqualTo(ErrorCode.INVALID_INT64_SYNTAX));

        ParserCursor dashEof = new ParserCursor(1L, "-");
        assertThatThrownBy(() -> StrictInt64Parser.readInt64(dashEof, true))
                .isInstanceOf(JsonParseException.class)
                .satisfies(ex -> assertThat(((JsonParseException) ex).errorCode())
                        .isEqualTo(ErrorCode.UNEXPECTED_EOF));

        ParserCursor empty = new ParserCursor(1L, "");
        assertThatThrownBy(() -> StrictInt64Parser.readInt64(empty, true))
                .isInstanceOf(JsonParseException.class)
                .satisfies(ex -> assertThat(((JsonParseException) ex).errorCode())
                        .isEqualTo(ErrorCode.UNEXPECTED_EOF));
    }
}
