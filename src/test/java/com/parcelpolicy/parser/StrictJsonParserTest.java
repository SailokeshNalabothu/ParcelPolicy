package com.parcelpolicy.parser;

import com.parcelpolicy.config.EngineConfig;
import com.parcelpolicy.config.ResourceLimits;
import com.parcelpolicy.errors.ErrorCategory;
import com.parcelpolicy.errors.ErrorCode;
import com.parcelpolicy.errors.JsonParseException;
import com.parcelpolicy.errors.ResourceLimitException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class StrictJsonParserTest {

    private final StrictJsonParser parser = new StrictJsonParser(EngineConfig.defaults());

    @Test
    void parsesEmptyFlatObject() throws Exception {
        ParsedJsonObject result = parser.parseObject(1L, " \t { \r\n } \t ");

        assertThat(result.isEmpty()).isTrue();
        assertThat(result.size()).isZero();
    }

    @Test
    void parsesFlatObjectWithAllPermittedScalarTypesAndPreservesOrder() throws Exception {
        String json = " { \"k1\" : \"hello\" , \"k2\" : 42 , \"k3\" : -7 , \"k4\" : true , \"k5\" : false , \"k6\" : null } ";

        ParsedJsonObject result = parser.parseObject(3L, json);

        assertThat(result.keys()).containsExactly("k1", "k2", "k3", "k4", "k5", "k6");
        assertThat(result.get("k1")).containsInstanceOf(ParsedValue.StringValue.class);
        assertThat(((ParsedValue.StringValue) result.get("k1").orElseThrow()).value()).isEqualTo("hello");
        assertThat(((ParsedValue.IntegerValue) result.get("k2").orElseThrow()).value()).isEqualTo(42L);
        assertThat(((ParsedValue.IntegerValue) result.get("k3").orElseThrow()).value()).isEqualTo(-7L);
        assertThat(((ParsedValue.BooleanValue) result.get("k4").orElseThrow()).value()).isTrue();
        assertThat(((ParsedValue.BooleanValue) result.get("k5").orElseThrow()).value()).isFalse();
        assertThat(result.get("k6")).containsInstanceOf(ParsedValue.NullValue.class);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "   ", "\t\r\n  "})
    void rejectsEmptyOrWhitespaceOnlyLines(String blankLine) {
        assertThatThrownBy(() -> parser.parseObject(1L, blankLine))
                .isInstanceOf(JsonParseException.class)
                .satisfies(ex -> assertThat(((JsonParseException) ex).errorCode())
                        .isEqualTo(ErrorCode.EMPTY_INPUT_LINE));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "[]",
            "[1, 2]",
            "{\"a\": {}}",
            "{\"a\": {\"nested\": 1}}",
            "{\"a\": []}",
            "{\"a\": [1, 2]}"
    })
    void rejectsUnsupportedNestedStructuresAndTopLevelArrays(String input) {
        assertThatThrownBy(() -> parser.parseObject(1L, input))
                .isInstanceOf(JsonParseException.class)
                .satisfies(ex -> {
                    JsonParseException parseEx = (JsonParseException) ex;
                    assertThat(parseEx.errorCode()).isEqualTo(ErrorCode.UNSUPPORTED_NESTED_STRUCTURE);
                    assertThat(parseEx.category()).isEqualTo(ErrorCategory.STRUCTURE);
                });
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "123",
            "\"string\"",
            "true",
            "null",
            "{a: 1}",
            "{'a': 1}",
            "{\"a\": 'x'}",
            "{\"a\" 1}",
            "{\"a\":: 1}",
            "{\"a\": 1 \"b\": 2}",
            "{\"a\": 1,}",
            "{,\"a\": 1}",
            "{\"a\": 1,, \"b\": 2}",
            "{\"a\": truX}",
            "{\"a\": falsX}",
            "{\"a\": nulX}",
            "{\"a\": undefined}",
            "\u00A0{\"a\": 1}",
            "{\u000B\"a\": 1}",
            "{\"a\":\u000C1}"
    })
    void rejectsMalformedJsonSyntaxAndNonRfcWhitespace(String invalidJson) {
        assertThatThrownBy(() -> parser.parseObject(2L, invalidJson))
                .isInstanceOf(JsonParseException.class)
                .satisfies(ex -> {
                    JsonParseException parseEx = (JsonParseException) ex;
                    assertThat(parseEx.errorCode()).isEqualTo(ErrorCode.INVALID_JSON_SYNTAX);
                    assertThat(parseEx.position().line()).isEqualTo(2L);
                });
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{",
            "{\"a\"",
            "{\"a\":",
            "{\"a\": \"unterminated",
            "{\"a\": \"abc\\",
            "{\"a\": \"\\u12",
            "{\"a\": 12",
            "{\"a\": -",
            "{\"a\": tru",
            "{\"a\": fals",
            "{\"a\": nul",
            "{\"a\": 1,",
            "{\"a\": 1, "
    })
    void rejectsIncompleteInputWithUnexpectedEof(String truncated) {
        assertThatThrownBy(() -> parser.parseObject(4L, truncated))
                .isInstanceOf(JsonParseException.class)
                .satisfies(ex -> {
                    JsonParseException parseEx = (JsonParseException) ex;
                    assertThat(parseEx.errorCode()).isEqualTo(ErrorCode.UNEXPECTED_EOF);
                    assertThat(parseEx.position().line()).isEqualTo(4L);
                });
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{} x",
            "{\"a\": 1} {}",
            "{\"a\": 1},",
            "{\"a\": 1} 123"
    })
    void rejectsTrailingGarbageAfterClosingBrace(String withTrailing) {
        assertThatThrownBy(() -> parser.parseObject(1L, withTrailing))
                .isInstanceOf(JsonParseException.class)
                .satisfies(ex -> assertThat(((JsonParseException) ex).errorCode())
                        .isEqualTo(ErrorCode.TRAILING_CONTENT));
    }

    @Test
    void reportsAccurateColumnAndOffsetOnSyntaxError() {
        String input = "{\"a\": 1 \"b\": 2}";

        assertThatThrownBy(() -> parser.parseObject(7L, input))
                .isInstanceOf(JsonParseException.class)
                .satisfies(ex -> {
                    JsonParseException parseEx = (JsonParseException) ex;
                    assertThat(parseEx.position().line()).isEqualTo(7L);
                    assertThat(parseEx.position().charOffset()).isEqualTo(8);
                    assertThat(parseEx.position().column()).isEqualTo(9);
                });
    }

    @Test
    void enforcesMaxFieldCountLimit() {
        ResourceLimits tightLimits = new ResourceLimits(1024, 4096L, 2, 256, 32);
        StrictJsonParser boundedParser = new StrictJsonParser(
                new EngineConfig(tightLimits, true, true, true, true));

        assertThatThrownBy(() -> boundedParser.parseObject(1L, "{\"a\":1,\"b\":2,\"c\":3}"))
                .isInstanceOf(ResourceLimitException.class)
                .satisfies(ex -> {
                    ResourceLimitException limitEx = (ResourceLimitException) ex;
                    assertThat(limitEx.errorCode()).isEqualTo(ErrorCode.MAX_FIELD_COUNT_EXCEEDED);
                    assertThat(limitEx.configuredLimit()).isEqualTo(2L);
                    assertThat(limitEx.observedValue()).isEqualTo(3L);
                });
    }
}
