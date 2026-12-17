package com.parcelpolicy.parser;

import com.parcelpolicy.config.EngineConfig;
import com.parcelpolicy.errors.ErrorCategory;
import com.parcelpolicy.errors.ErrorCode;
import com.parcelpolicy.errors.JsonParseException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DuplicateKeyTest {

    private final StrictJsonParser parser = new StrictJsonParser(EngineConfig.defaults());

    @ParameterizedTest
    @ValueSource(strings = {
            "{\"k\": 1, \"k\": 2}",
            "{\"a\": 1, \"b\": 2, \"a\": 3}",
            "{\"a\": \"x\", \"\\u0061\": \"y\"}",
            "{\"\\u0041\": 1, \"A\": 2}",
            "{\"\\n\": 1, \"\\u000a\": 2}",
            "{\"\\\"\": 1, \"\\u0022\": 2}",
            "{\"\": 1, \"\": 2}"
    })
    void rejectsDuplicateKeysIncludingEscapeCanonicalizedKeys(String input) {
        assertThatThrownBy(() -> parser.parseObject(1L, input))
                .isInstanceOf(JsonParseException.class)
                .satisfies(ex -> {
                    JsonParseException parseEx = (JsonParseException) ex;
                    assertThat(parseEx.errorCode()).isEqualTo(ErrorCode.DUPLICATE_KEY);
                    assertThat(parseEx.category()).isEqualTo(ErrorCategory.STRUCTURE);
                });
    }

    @Test
    void allowsCaseDistinctKeys() throws Exception {
        ParsedJsonObject result = parser.parseObject(1L, "{\"field\": 1, \"Field\": 2, \"FIELD\": 3}");

        assertThat(result.size()).isEqualTo(3);
        assertThat(result.keys()).containsExactly("field", "Field", "FIELD");
    }

    @Test
    void reportsExactStartPositionOfDuplicateKey() {
        String input = "{\"a\": 1, \"a\": 2}";

        assertThatThrownBy(() -> parser.parseObject(5L, input))
                .isInstanceOf(JsonParseException.class)
                .satisfies(ex -> {
                    JsonParseException parseEx = (JsonParseException) ex;
                    assertThat(parseEx.position().line()).isEqualTo(5L);
                    assertThat(parseEx.position().charOffset()).isEqualTo(9);
                    assertThat(parseEx.position().column()).isEqualTo(10);
                });
    }
}
