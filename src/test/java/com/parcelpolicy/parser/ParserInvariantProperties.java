package com.parcelpolicy.parser;

import com.parcelpolicy.config.EngineConfig;
import com.parcelpolicy.errors.ErrorCode;
import com.parcelpolicy.errors.JsonParseException;
import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.Combinators;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;

import java.util.AbstractMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ParserInvariantProperties {

    private static final Object NULL_SENTINEL = new Object();

    private final StrictJsonParser parser = new StrictJsonParser(EngineConfig.defaults());

    @Property(tries = 250)
    void validFlatObjectsRoundTripThroughStrictJsonParser(
            @ForAll("flatEntries") Map<String, Object> expectedMap
    ) throws Exception {
        String json = serializeObject(expectedMap);

        ParsedJsonObject parsed = parser.parseObject(1L, json);

        assertThat(parsed.size()).isEqualTo(expectedMap.size());
        assertThat(parsed.keys()).containsExactlyElementsOf(expectedMap.keySet());
        for (Map.Entry<String, Object> entry : expectedMap.entrySet()) {
            ParsedValue actual = parsed.get(entry.getKey()).orElseThrow();
            Object expected = entry.getValue();
            if (expected instanceof String s) {
                assertThat(((ParsedValue.StringValue) actual).value()).isEqualTo(s);
            } else if (expected instanceof Long l) {
                assertThat(((ParsedValue.IntegerValue) actual).value()).isEqualTo(l);
            } else if (expected instanceof Boolean b) {
                assertThat(((ParsedValue.BooleanValue) actual).value()).isEqualTo(b);
            } else if (expected == NULL_SENTINEL) {
                assertThat(actual).isEqualTo(new ParsedValue.NullValue(actual.position()));
            } else {
                throw new AssertionError("Unexpected test value: " + expected);
            }
        }
    }

    @Property(tries = 250)
    void anyProperPrefixOfValidJsonObjectIsRejectedAsIncompleteOrBlank(
            @ForAll("flatEntries") Map<String, Object> entries
    ) {
        String json = serializeObject(entries);

        for (int prefixLen = 0; prefixLen < json.length(); prefixLen++) {
            String prefix = json.substring(0, prefixLen);
            assertThatThrownBy(() -> parser.parseObject(1L, prefix))
                    .isInstanceOf(JsonParseException.class)
                    .satisfies(ex -> assertThat(((JsonParseException) ex).errorCode())
                            .isIn(ErrorCode.EMPTY_INPUT_LINE, ErrorCode.UNEXPECTED_EOF));
        }
    }

    @Property(tries = 250)
    void parserProducesIdenticalResultsAcrossRepeatedInvocationsWithoutStateLeakage(
            @ForAll("flatEntries") Map<String, Object> entries
    ) throws Exception {
        String json = serializeObject(entries);

        assertThatThrownBy(() -> parser.parseObject(1L, "{\"bad\":"))
                .isInstanceOf(JsonParseException.class);

        ParsedJsonObject first = parser.parseObject(2L, json);
        ParsedJsonObject second = parser.parseObject(3L, json);

        assertThat(first.keys()).containsExactlyElementsOf(second.keys());
        for (String key : first.keys()) {
            assertThat(valueWithoutPosition(first.get(key).orElseThrow()))
                    .isEqualTo(valueWithoutPosition(second.get(key).orElseThrow()));
        }
    }

    private static Object valueWithoutPosition(ParsedValue value) {
        return switch (value) {
            case ParsedValue.StringValue s -> s.value();
            case ParsedValue.IntegerValue i -> i.value();
            case ParsedValue.BooleanValue b -> b.value();
            case ParsedValue.NullValue ignored -> "NULL_MARKER";
        };
    }

    @Provide
    Arbitrary<Map<String, Object>> flatEntries() {
        Arbitrary<String> keys = validJsonStrings(0, 12);
        Arbitrary<Object> values = Arbitraries.oneOf(
                validJsonStrings(0, 24).map(s -> (Object) s),
                Arbitraries.longs().map(l -> (Object) l),
                Arbitraries.of(Boolean.TRUE, Boolean.FALSE).map(b -> (Object) b),
                Arbitraries.just(NULL_SENTINEL)
        );
        Arbitrary<List<Map.Entry<String, Object>>> pairs = Combinators.combine(keys, values)
                .as((k, v) -> (Map.Entry<String, Object>) new AbstractMap.SimpleImmutableEntry<>(k, v))
                .list()
                .ofMinSize(0)
                .ofMaxSize(8);

        return pairs.map(list -> {
            Map<String, Object> map = new LinkedHashMap<>();
            for (Map.Entry<String, Object> e : list) {
                map.putIfAbsent(e.getKey(), e.getValue());
            }
            return map;
        });
    }

    private static Arbitrary<String> validJsonStrings(int minLen, int maxLen) {
        Arbitrary<Integer> codePoints = Arbitraries.oneOf(
                Arbitraries.integers().between(0x00, 0x1F),
                Arbitraries.integers().between(0x20, 0x7E),
                Arbitraries.integers().between(0x00A0, 0x024F),
                Arbitraries.integers().between(0x1F600, 0x1F64F)
        );
        return codePoints.list().ofMinSize(minLen).ofMaxSize(maxLen)
                .map(cps -> {
                    StringBuilder sb = new StringBuilder();
                    for (int cp : cps) {
                        sb.appendCodePoint(cp);
                    }
                    return sb.toString();
                });
    }

    private static String serializeObject(Map<String, Object> map) {
        StringBuilder sb = new StringBuilder();
        sb.append('{');
        boolean first = true;
        for (Map.Entry<String, Object> entry : map.entrySet()) {
            if (!first) {
                sb.append(',');
            }
            first = false;
            appendEscapedJsonString(sb, entry.getKey());
            sb.append(':');
            Object v = entry.getValue();
            if (v == NULL_SENTINEL) {
                sb.append("null");
            } else if (v instanceof String s) {
                appendEscapedJsonString(sb, s);
            } else {
                sb.append(v);
            }
        }
        sb.append('}');
        return sb.toString();
    }

    private static void appendEscapedJsonString(StringBuilder sb, String value) {
        sb.append('"');
        for (int i = 0; i < value.length(); i++) {
            char ch = value.charAt(i);
            switch (ch) {
                case '"' -> sb.append("\\\"");
                case '\\' -> sb.append("\\\\");
                case '\b' -> sb.append("\\b");
                case '\f' -> sb.append("\\f");
                case '\n' -> sb.append("\\n");
                case '\r' -> sb.append("\\r");
                case '\t' -> sb.append("\\t");
                default -> {
                    if (ch < 0x20) {
                        sb.append(String.format("\\u%04x", (int) ch));
                    } else if (Character.isSurrogate(ch)) {
                        sb.append(String.format("\\u%04x", (int) ch));
                    } else {
                        sb.append(ch);
                    }
                }
            }
        }
        sb.append('"');
    }
}
