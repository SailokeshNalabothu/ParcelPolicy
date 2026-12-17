package com.parcelpolicy.errors;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SourcePositionTest {

    @Test
    void createsValidPositionsAndLineStart() {
        SourcePosition start = SourcePosition.lineStart(3L);
        SourcePosition custom = SourcePosition.of(2L, 15, 14);

        assertThat(start.line()).isEqualTo(3L);
        assertThat(start.column()).isEqualTo(1);
        assertThat(start.charOffset()).isZero();

        assertThat(custom.line()).isEqualTo(2L);
        assertThat(custom.column()).isEqualTo(15);
        assertThat(custom.charOffset()).isEqualTo(14);
    }

    @Test
    void rejectsInvalidCoordinates() {
        assertThatThrownBy(() -> SourcePosition.of(0L, 1, 0))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> SourcePosition.of(1L, 0, 0))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> SourcePosition.of(1L, 1, -1))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
