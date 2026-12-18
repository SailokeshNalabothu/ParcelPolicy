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

import java.math.BigInteger;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class StrictInt64Properties {

    private static final Pattern STRICT_JSON_INT_PATTERN = Pattern.compile("^-?(?:0|[1-9][0-9]*)$");
    private static final BigInteger MIN_LONG = BigInteger.valueOf(Long.MIN_VALUE);
    private static final BigInteger MAX_LONG = BigInteger.valueOf(Long.MAX_VALUE);

    private final StrictJsonParser parser = new StrictJsonParser(EngineConfig.defaults());

    @Property(tries = 500)
    void validInt64ValuesRoundTripExactlyThroughParser(@ForAll long expected) throws Exception {
        ParsedJsonObject obj = parser.parseObject(1L, "{\"v\":" + expected + "}");

        long actual = ((ParsedValue.IntegerValue) obj.get("v").orElseThrow()).value();
        assertThat(actual).isEqualTo(expected);
    }

    @Property(tries = 500)
    void extremeBoundaryNeighborhoodMatchesBigIntegerOracle(
            @ForAll("boundaryNeighborhood") BigInteger candidate
    ) {
        String json = "{\"v\":" + candidate + "}";
        boolean inRange = candidate.compareTo(MIN_LONG) >= 0 && candidate.compareTo(MAX_LONG) <= 0;

        if (inRange) {
            try {
                ParsedJsonObject obj = parser.parseObject(1L, json);
                long parsed = ((ParsedValue.IntegerValue) obj.get("v").orElseThrow()).value();
                assertThat(parsed).isEqualTo(candidate.longValueExact());
            } catch (Exception ex) {
                throw new AssertionError("Expected in-range integer to parse: " + candidate, ex);
            }
        } else {
            assertThatThrownBy(() -> parser.parseObject(1L, json))
                    .isInstanceOf(JsonParseException.class)
                    .satisfies(ex -> assertThat(((JsonParseException) ex).errorCode())
                            .isEqualTo(ErrorCode.INT64_OUT_OF_RANGE));
        }
    }

    @Property(tries = 500)
    void arbitraryNumericTokensMatchStrictInt64Oracle(@ForAll("candidateNumericTokens") String token) {
        ParserCursor cursor = new ParserCursor(1L, token);

        if (STRICT_JSON_INT_PATTERN.matcher(token).matches()) {
            BigInteger value = new BigInteger(token);
            if (value.compareTo(MIN_LONG) >= 0 && value.compareTo(MAX_LONG) <= 0) {
                try {
                    long parsed = StrictInt64Parser.readInt64(cursor, true);
                    assertThat(parsed).isEqualTo(value.longValueExact());
                    assertThat(cursor.hasRemaining()).isFalse();
                } catch (Exception ex) {
                    throw new AssertionError("Expected valid token to parse: " + token, ex);
                }
            } else {
                assertThatThrownBy(() -> StrictInt64Parser.readInt64(cursor, true))
                        .isInstanceOf(JsonParseException.class)
                        .satisfies(ex -> assertThat(((JsonParseException) ex).errorCode())
                                .isEqualTo(ErrorCode.INT64_OUT_OF_RANGE));
            }
        } else {
            assertThatThrownBy(() -> StrictInt64Parser.readInt64(cursor, true))
                    .isInstanceOf(JsonParseException.class)
                    .satisfies(ex -> assertThat(((JsonParseException) ex).errorCode())
                            .isIn(ErrorCode.INVALID_INT64_SYNTAX, ErrorCode.UNEXPECTED_EOF));
        }
    }

    @Provide
    Arbitrary<BigInteger> boundaryNeighborhood() {
        Arbitrary<BigInteger> minRegion = Arbitraries.integers().between(-50, 50)
                .map(offset -> MIN_LONG.add(BigInteger.valueOf(offset)));
        Arbitrary<BigInteger> maxRegion = Arbitraries.integers().between(-50, 50)
                .map(offset -> MAX_LONG.add(BigInteger.valueOf(offset)));
        Arbitrary<BigInteger> zeroRegion = Arbitraries.integers().between(-50, 50)
                .map(BigInteger::valueOf);
        return Arbitraries.oneOf(minRegion, maxRegion, zeroRegion);
    }

    @Provide
    Arbitrary<String> candidateNumericTokens() {
        Arbitrary<String> signs = Arbitraries.of("", "-", "+", "--");
        Arbitrary<String> leading = Arbitraries.of("", "0", "00", "01", "9", "922337203685477580");
        Arbitrary<String> digits = Arbitraries.strings().numeric().ofMinLength(0).ofMaxLength(22);
        Arbitrary<String> suffixes = Arbitraries.of("", ".0", ".5", "e2", "E-1");
        return Combinators.combine(signs, leading, digits, suffixes)
                .as((s, l, d, suf) -> s + l + d + suf)
                .filter(str -> !str.isEmpty());
    }
}
