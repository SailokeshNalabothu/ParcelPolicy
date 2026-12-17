package com.parcelpolicy.config;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class EngineConfigTest {

    @Test
    void defaultsEnableStrictGuards() {
        EngineConfig config = EngineConfig.defaults();

        assertThat(config.resourceLimits()).isEqualTo(ResourceLimits.defaults());
        assertThat(config.rejectUnknownFields()).isTrue();
        assertThat(config.rejectLoneSurrogates()).isTrue();
        assertThat(config.allowNegativeZero()).isTrue();
        assertThat(config.rejectBlankLines()).isTrue();
    }

    @Test
    void rejectsNullResourceLimits() {
        assertThatThrownBy(() -> new EngineConfig(null, true, true, true, true))
                .isInstanceOf(NullPointerException.class)
                .hasMessageContaining("resourceLimits");
    }
}
