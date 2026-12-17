package com.parcelpolicy.errors;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ParcelPolicyExceptionTest {

    @Test
    void jsonParseExceptionCarriesPositionAndCategory() {
        SourcePosition pos = SourcePosition.of(5L, 12, 11);
        JsonParseException ex = new JsonParseException(
                ErrorCode.INVALID_ESCAPE_SEQUENCE,
                "Unsupported escape sequence",
                pos
        );

        assertThat(ex.errorCode()).isEqualTo(ErrorCode.INVALID_ESCAPE_SEQUENCE);
        assertThat(ex.category()).isEqualTo(ErrorCategory.SYNTAX);
        assertThat(ex.position()).isEqualTo(pos);
        assertThat(ex.getMessage()).isEqualTo("Unsupported escape sequence");
    }

    @Test
    void resourceLimitExceptionCarriesNumericBoundsWithoutPayload() {
        ResourceLimitException ex = new ResourceLimitException(
                ErrorCode.MAX_LINE_LENGTH_EXCEEDED,
                "Input line exceeded configured maximum byte limit",
                "maxLineLengthBytes",
                65_536L,
                65_537L
        );

        assertThat(ex.category()).isEqualTo(ErrorCategory.RESOURCE_LIMIT);
        assertThat(ex.limitName()).isEqualTo("maxLineLengthBytes");
        assertThat(ex.configuredLimit()).isEqualTo(65_536L);
        assertThat(ex.observedValue()).isEqualTo(65_537L);
    }

    @Test
    void requestValidationExceptionSeparatesStageAndOptionalFieldName() {
        RequestValidationException withField = new RequestValidationException(
                ErrorCode.MISSING_REQUIRED_FIELD,
                ValidationStage.PRESENCE,
                "placeholder_field",
                "Required field is missing"
        );
        RequestValidationException objectLevel = new RequestValidationException(
                ErrorCode.UNKNOWN_FIELD,
                ValidationStage.STRUCTURAL,
                "Unexpected field count"
        );

        assertThat(withField.stage()).isEqualTo(ValidationStage.PRESENCE);
        assertThat(withField.fieldName()).contains("placeholder_field");
        assertThat(objectLevel.stage()).isEqualTo(ValidationStage.STRUCTURAL);
        assertThat(objectLevel.fieldName()).isEmpty();
    }

    @Test
    void rejectsNullOrBlankExceptionArguments() {
        SourcePosition pos = SourcePosition.lineStart(1L);

        assertThatThrownBy(() -> new JsonParseException(null, "msg", pos))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new JsonParseException(ErrorCode.INVALID_JSON_SYNTAX, "  ", pos))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new JsonParseException(ErrorCode.INVALID_JSON_SYNTAX, "msg", null))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new ResourceLimitException(
                ErrorCode.MAX_FIELD_COUNT_EXCEEDED, "msg", "maxFieldCount", 64L, -1L))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
