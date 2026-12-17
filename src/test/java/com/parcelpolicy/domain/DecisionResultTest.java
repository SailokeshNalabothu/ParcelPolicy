package com.parcelpolicy.domain;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DecisionResultTest {

    @Test
    void placeholderOutcomeEnforcesPositiveLineNumberAndNonNullCategory() {
        DecisionResult result = new DecisionResult.PendingSpecOutcome(1L, DecisionOutcomeCategory.ERROR);

        assertThat(result.lineNumber()).isEqualTo(1L);
        assertThat(result.outcomeCategory()).isEqualTo(DecisionOutcomeCategory.ERROR);

        assertThatThrownBy(() -> new DecisionResult.PendingSpecOutcome(0L, DecisionOutcomeCategory.APPROVED))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new DecisionResult.PendingSpecOutcome(1L, null))
                .isInstanceOf(NullPointerException.class);
    }
}
