package com.parcelpolicy.parser;

import com.parcelpolicy.config.EngineConfig;
import com.parcelpolicy.config.ResourceLimits;
import com.parcelpolicy.errors.ErrorCode;
import com.parcelpolicy.errors.JsonParseException;
import com.parcelpolicy.errors.ResourceLimitException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class UnicodeAndSurrogateTest {

    private final StrictJsonParser strictParser = new StrictJsonParser(EngineConfig.defaults());

    @Test
    void decodesBmpAndSupplementarySurrogatePairsCorrectly() throws Exception {
        String json = "{\"bmp\":\"\\u0041\\u00e9\\u4E2D\",\"emoji\":\"\\uD83D\\uDE00\",\"range\":\"\\uD800\\uDC00\\uDBFF\\uDFFF\",\"ctrl\":\"\\u0000\\u001f\"}";

        ParsedJsonObject obj = strictParser.parseObject(1L, json);

        assertThat(((ParsedValue.StringValue) obj.get("bmp").orElseThrow()).value()).isEqualTo("A\u00e9\u4E2D");
        assertThat(((ParsedValue.StringValue) obj.get("emoji").orElseThrow()).value()).isEqualTo("\uD83D\uDE00");
        assertThat(((ParsedValue.StringValue) obj.get("range").orElseThrow()).value())
                .isEqualTo("\uD800\uDC00\uDBFF\uDFFF");
        assertThat(((ParsedValue.StringValue) obj.get("ctrl").orElseThrow()).value()).isEqualTo("\u0000\u001F");
    }

    @Test
    void decodesLiteralSupplementaryCharactersWhenPaired() throws Exception {
        String json = "{\"msg\":\"Hello \uD83D\uDE80\"}";

        ParsedJsonObject obj = strictParser.parseObject(1L, json);

        assertThat(((ParsedValue.StringValue) obj.get("msg").orElseThrow()).value()).isEqualTo("Hello \uD83D\uDE80");
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{\"a\":\"\\u\"}",
            "{\"a\":\"\\u1\"}",
            "{\"a\":\"\\u12\"}",
            "{\"a\":\"\\u123\"}",
            "{\"a\":\"\\u12G4\"}",
            "{\"a\":\"\\u12g4\"}",
            "{\"a\":\"\\u-001\"}",
            "{\"a\":\"\\u\uFF10\uFF10\uFF14\uFF11\"}",
            "{\"a\":\"\\u\u0660\u0660\u0664\u0661\"}",
            "{\"a\":\"\\u\uFF21\uFF21\uFF21\uFF21\"}"
    })
    void rejectsMalformedOrNonAsciiHexUnicodeEscapes(String json) {
        assertThatThrownBy(() -> strictParser.parseObject(1L, json))
                .isInstanceOf(JsonParseException.class)
                .satisfies(ex -> assertThat(((JsonParseException) ex).errorCode())
                        .isEqualTo(ErrorCode.INVALID_UNICODE_ESCAPE));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{\"a\":\"\\uD83D\"}",
            "{\"a\":\"\\uD83Dx\"}",
            "{\"a\":\"\\uD83D\\n\"}",
            "{\"a\":\"\\uD83D\\u0041\"}",
            "{\"a\":\"\\uD83D\\uD83D\"}",
            "{\"a\":\"\\uDC00\"}",
            "{\"a\":\"\\uDC00\\uD83D\"}",
            "{\"a\":\"\\uD800\"}",
            "{\"a\":\"\\uDBFF\"}",
            "{\"a\":\"\\uDFFF\"}"
    })
    void rejectsLoneOrMismatchedSurrogatesUnderStrictPolicy(String json) {
        assertThatThrownBy(() -> strictParser.parseObject(1L, json))
                .isInstanceOf(JsonParseException.class)
                .satisfies(ex -> assertThat(((JsonParseException) ex).errorCode())
                        .isEqualTo(ErrorCode.INVALID_SURROGATE_PAIR));
    }

    @Test
    void rejectsLiteralUnpairedSurrogatesUnderStrictPolicy() {
        String loneHigh = "{\"a\":\"" + (char) 0xD83D + "\"}";
        String highBeforeNonLow = "{\"a\":\"" + (char) 0xD83D + "x\"}";
        String loneLow = "{\"a\":\"" + (char) 0xDC00 + "\"}";

        for (String bad : new String[]{loneHigh, highBeforeNonLow, loneLow}) {
            assertThatThrownBy(() -> strictParser.parseObject(1L, bad))
                    .isInstanceOf(JsonParseException.class)
                    .satisfies(ex -> assertThat(((JsonParseException) ex).errorCode())
                            .isEqualTo(ErrorCode.INVALID_SURROGATE_PAIR));
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{\"a\":\"\\uD83D",
            "{\"a\":\"\\uD83D\\",
            "{\"a\":\"\\uD83D\\u",
            "{\"a\":\"\\uD83D\\uDE0",
            "{\"a\":\"\uD83D"
    })
    void truncatedSurrogateSequencesReportUnexpectedEof(String truncated) {
        assertThatThrownBy(() -> strictParser.parseObject(1L, truncated))
                .isInstanceOf(JsonParseException.class)
                .satisfies(ex -> assertThat(((JsonParseException) ex).errorCode())
                        .isEqualTo(ErrorCode.UNEXPECTED_EOF));
    }

    @Test
    void allowsLoneSurrogatesOnlyWhenConfiguredPermissive() throws Exception {
        EngineConfig permissive = new EngineConfig(
                ResourceLimits.defaults(), true, false, true, true);
        StrictJsonParser permissiveParser = new StrictJsonParser(permissive);

        ParsedJsonObject obj = permissiveParser.parseObject(1L, "{\"a\":\"\\uD83D\"}");
        assertThat(((ParsedValue.StringValue) obj.get("a").orElseThrow()).value())
                .isEqualTo(String.valueOf((char) 0xD83D));
    }

    @Test
    void enforcesMaxUnicodeEscapesAcrossWholeLineIncludingSurrogatePairs() throws Exception {
        ResourceLimits twoEscapesMax = new ResourceLimits(1024, 4096L, 10, 256, 2);
        StrictJsonParser bounded = new StrictJsonParser(
                new EngineConfig(twoEscapesMax, true, true, true, true));

        assertThat(bounded.parseObject(1L, "{\"a\":\"\\uD83D\\uDE00\"}").size()).isEqualTo(1);

        assertThatThrownBy(() -> bounded.parseObject(1L, "{\"a\":\"\\u0041\",\"b\":\"\\uD83D\\uDE00\"}"))
                .isInstanceOf(ResourceLimitException.class)
                .satisfies(ex -> {
                    ResourceLimitException limitEx = (ResourceLimitException) ex;
                    assertThat(limitEx.errorCode()).isEqualTo(ErrorCode.MAX_UNICODE_ESCAPES_EXCEEDED);
                    assertThat(limitEx.configuredLimit()).isEqualTo(2L);
                    assertThat(limitEx.observedValue()).isEqualTo(3L);
                });

        ResourceLimits zeroEscapes = new ResourceLimits(1024, 4096L, 10, 256, 0);
        StrictJsonParser noUnicodeEscapes = new StrictJsonParser(
                new EngineConfig(zeroEscapes, true, true, true, true));

        assertThatThrownBy(() -> noUnicodeEscapes.parseObject(1L, "{\"a\":\"\\u0041\"}"))
                .isInstanceOf(ResourceLimitException.class)
                .satisfies(ex -> assertThat(((ResourceLimitException) ex).errorCode())
                        .isEqualTo(ErrorCode.MAX_UNICODE_ESCAPES_EXCEEDED));
    }
}
