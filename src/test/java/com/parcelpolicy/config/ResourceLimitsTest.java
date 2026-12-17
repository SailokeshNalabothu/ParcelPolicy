package com.parcelpolicy.config;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ResourceLimitsTest {

    @Test
    void defaultsProvidePositiveSafeBounds() {
        ResourceLimits limits = ResourceLimits.defaults();

        assertThat(limits.maxLineLengthBytes()).isEqualTo(ResourceLimits.DEFAULT_MAX_LINE_LENGTH_BYTES);
        assertThat(limits.maxInputSizeBytes()).isEqualTo(ResourceLimits.DEFAULT_MAX_INPUT_SIZE_BYTES);
        assertThat(limits.maxFieldCount()).isEqualTo(ResourceLimits.DEFAULT_MAX_FIELD_COUNT);
        assertThat(limits.maxStringLength()).isEqualTo(ResourceLimits.DEFAULT_MAX_STRING_LENGTH);
        assertThat(limits.maxUnicodeEscapes()).isEqualTo(ResourceLimits.DEFAULT_MAX_UNICODE_ESCAPES);
        assertThat(limits.hasInputSizeLimit()).isTrue();
    }

    @Test
    void unboundedStreamDefaultsDisableTotalInputLimitOnly() {
        ResourceLimits limits = ResourceLimits.unboundedStreamDefaults();

        assertThat(limits.maxInputSizeBytes()).isEqualTo(ResourceLimits.UNBOUNDED_INPUT_SIZE);
        assertThat(limits.hasInputSizeLimit()).isFalse();
        assertThat(limits.maxLineLengthBytes()).isPositive();
        assertThat(limits.maxFieldCount()).isPositive();
        assertThat(limits.maxStringLength()).isPositive();
    }

    @ParameterizedTest
    @ValueSource(ints = {0, -1, -100})
    void rejectsNonPositiveMaxLineLengthBytes(int invalidLineLength) {
        assertThatThrownBy(() -> new ResourceLimits(invalidLineLength, 1024L, 10, 256, 16))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("maxLineLengthBytes");
    }

    @ParameterizedTest
    @ValueSource(longs = {0L, -2L, -100L})
    void rejectsInvalidMaxInputSizeBytes(long invalidInputSize) {
        assertThatThrownBy(() -> new ResourceLimits(1024, invalidInputSize, 10, 256, 16))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("maxInputSizeBytes");
    }

    @ParameterizedTest
    @ValueSource(ints = {0, -1})
    void rejectsNonPositiveMaxFieldCount(int invalidFieldCount) {
        assertThatThrownBy(() -> new ResourceLimits(1024, 1024L, invalidFieldCount, 256, 16))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("maxFieldCount");
    }

    @ParameterizedTest
    @ValueSource(ints = {0, -1})
    void rejectsNonPositiveMaxStringLength(int invalidStringLength) {
        assertThatThrownBy(() -> new ResourceLimits(1024, 1024L, 10, invalidStringLength, 16))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("maxStringLength");
    }

    @Test
    void rejectsNegativeMaxUnicodeEscapesWhileAllowingZero() {
        ResourceLimits zeroUnicode = new ResourceLimits(1024, 1024L, 10, 256, 0);
        assertThat(zeroUnicode.maxUnicodeEscapes()).isZero();

        assertThatThrownBy(() -> new ResourceLimits(1024, 1024L, 10, 256, -1))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("maxUnicodeEscapes");
    }
}
