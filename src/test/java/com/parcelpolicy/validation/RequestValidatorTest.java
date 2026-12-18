package com.parcelpolicy.validation;

import com.parcelpolicy.config.EngineConfig;
import com.parcelpolicy.config.ResourceLimits;
import com.parcelpolicy.domain.ReturnRequest;
import com.parcelpolicy.errors.ErrorCategory;
import com.parcelpolicy.errors.ErrorCode;
import com.parcelpolicy.errors.RequestValidationException;
import com.parcelpolicy.errors.ValidationStage;
import com.parcelpolicy.parser.ParsedJsonObject;
import com.parcelpolicy.parser.ParsedValue;
import com.parcelpolicy.parser.StrictJsonParser;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class RequestValidatorTest {

    private record SyntheticRequest(
            String f1,
            long f2,
            boolean f3,
            String f4,
            long f5,
            String f6,
            String optionalNote
    ) implements ReturnRequest {
    }

    private static final FieldDomainRule NON_BLANK_STRING = value -> {
        String s = ((ParsedValue.StringValue) value).value();
        return s.isBlank() ? Optional.of("String field must not be blank") : Optional.empty();
    };

    private static final FieldDomainRule NON_NEGATIVE_INT = value -> {
        long n = ((ParsedValue.IntegerValue) value).value();
        return n < 0L ? Optional.of("Integer field must be >= 0") : Optional.empty();
    };

    private static final RequestSchema<SyntheticRequest> SYNTHETIC_SCHEMA = RequestSchema.forSixMandatoryFields(
            List.of(
                    FieldDefinition.mandatory("f1", FieldExpectedType.STRING, NON_BLANK_STRING),
                    FieldDefinition.mandatory("f2", FieldExpectedType.INT64, NON_NEGATIVE_INT),
                    FieldDefinition.mandatory("f3", FieldExpectedType.BOOLEAN),
                    FieldDefinition.mandatory("f4", FieldExpectedType.STRING, NON_BLANK_STRING),
                    FieldDefinition.mandatory("f5", FieldExpectedType.INT64, NON_NEGATIVE_INT),
                    FieldDefinition.mandatory("f6", FieldExpectedType.STRING, NON_BLANK_STRING),
                    FieldDefinition.optional("opt", FieldExpectedType.STRING, true, NON_BLANK_STRING)
            ),
            List.of(fields -> {
                if (fields.requireInt64("f5") < fields.requireInt64("f2")) {
                    throw new RequestValidationException(
                            ErrorCode.DOMAIN_VALIDATION_FAILED,
                            ValidationStage.DOMAIN,
                            "f5",
                            "f5 must be >= f2"
                    );
                }
            }),
            vf -> new SyntheticRequest(
                    vf.requireString("f1"),
                    vf.requireInt64("f2"),
                    vf.requireBoolean("f3"),
                    vf.requireString("f4"),
                    vf.requireInt64("f5"),
                    vf.requireString("f6"),
                    (vf.hasField("opt") && !vf.isNull("opt")) ? vf.requireString("opt") : null
            )
    );

    private final StrictJsonParser parser = new StrictJsonParser(EngineConfig.defaults());
    private final RequestValidator strictValidator = new RequestValidator(EngineConfig.defaults());

    @Test
    void validatesAndBindsImmutableRequestWhenAllSixMandatoryFieldsPass() throws Exception {
        String json = "{\"f1\":\"alpha\",\"f2\":10,\"f3\":true,\"f4\":\"beta\",\"f5\":20,\"f6\":\"gamma\"}";
        ParsedJsonObject parsed = parser.parseObject(1L, json);

        SyntheticRequest model = strictValidator.validate(parsed, SYNTHETIC_SCHEMA);

        assertThat(model.f1()).isEqualTo("alpha");
        assertThat(model.f2()).isEqualTo(10L);
        assertThat(model.f3()).isTrue();
        assertThat(model.f4()).isEqualTo("beta");
        assertThat(model.f5()).isEqualTo(20L);
        assertThat(model.f6()).isEqualTo("gamma");
        assertThat(model.optionalNote()).isNull();
    }

    @Test
    void acceptsNullableOptionalFieldWhenNullOrValidString() throws Exception {
        String withNull = "{\"f1\":\"a\",\"f2\":1,\"f3\":false,\"f4\":\"b\",\"f5\":2,\"f6\":\"c\",\"opt\":null}";
        SyntheticRequest nullOpt = strictValidator.validate(parser.parseObject(1L, withNull), SYNTHETIC_SCHEMA);
        assertThat(nullOpt.optionalNote()).isNull();

        String withVal = "{\"f1\":\"a\",\"f2\":1,\"f3\":false,\"f4\":\"b\",\"f5\":2,\"f6\":\"c\",\"opt\":\"note\"}";
        SyntheticRequest valOpt = strictValidator.validate(parser.parseObject(2L, withVal), SYNTHETIC_SCHEMA);
        assertThat(valOpt.optionalNote()).isEqualTo("note");
    }

    @Test
    void rejectsUnknownFieldsUnderStrictPolicyWithoutLeakingKeyPayload() throws Exception {
        String secretUnknownKey = "SENSITIVE_UNKNOWN_KEY_VALUE";
        String json = "{\"f1\":\"a\",\"f2\":1,\"f3\":true,\"f4\":\"b\",\"f5\":2,\"f6\":\"c\",\""
                + secretUnknownKey + "\":1}";
        ParsedJsonObject parsed = parser.parseObject(1L, json);

        assertThatThrownBy(() -> strictValidator.validate(parsed, SYNTHETIC_SCHEMA))
                .isInstanceOf(RequestValidationException.class)
                .satisfies(ex -> {
                    RequestValidationException valEx = (RequestValidationException) ex;
                    assertThat(valEx.errorCode()).isEqualTo(ErrorCode.UNKNOWN_FIELD);
                    assertThat(valEx.category()).isEqualTo(ErrorCategory.STRUCTURE);
                    assertThat(valEx.stage()).isEqualTo(ValidationStage.STRUCTURAL);
                    assertThat(valEx.fieldName()).isEmpty();
                    assertThat(valEx.getMessage()).doesNotContain(secretUnknownKey);
                });
    }

    @Test
    void ignoresUnknownFieldsWhenPolicyPermitsWithoutCopyingIntoModel() throws Exception {
        EngineConfig permissiveUnknowns = new EngineConfig(
                ResourceLimits.defaults(), false, true, true, true);
        RequestValidator permissiveValidator = new RequestValidator(permissiveUnknowns);

        String json = "{\"f1\":\"a\",\"f2\":1,\"f3\":true,\"f4\":\"b\",\"f5\":2,\"f6\":\"c\",\"extra\":999}";
        SyntheticRequest model = permissiveValidator.validate(parser.parseObject(1L, json), SYNTHETIC_SCHEMA);

        assertThat(model.f1()).isEqualTo("a");
        assertThat(model.f2()).isEqualTo(1L);
    }

    @ParameterizedTest
    @ValueSource(strings = {"f1", "f2", "f3", "f4", "f5", "f6"})
    void rejectsMissingMandatoryFieldsAtPresenceStage(String missingField) throws Exception {
        String json = switch (missingField) {
            case "f1" -> "{\"f2\":1,\"f3\":true,\"f4\":\"b\",\"f5\":2,\"f6\":\"c\"}";
            case "f2" -> "{\"f1\":\"a\",\"f3\":true,\"f4\":\"b\",\"f5\":2,\"f6\":\"c\"}";
            case "f3" -> "{\"f1\":\"a\",\"f2\":1,\"f4\":\"b\",\"f5\":2,\"f6\":\"c\"}";
            case "f4" -> "{\"f1\":\"a\",\"f2\":1,\"f3\":true,\"f5\":2,\"f6\":\"c\"}";
            case "f5" -> "{\"f1\":\"a\",\"f2\":1,\"f3\":true,\"f4\":\"b\",\"f6\":\"c\"}";
            case "f6" -> "{\"f1\":\"a\",\"f2\":1,\"f3\":true,\"f4\":\"b\",\"f5\":2}";
            default -> throw new IllegalArgumentException("Unexpected field: " + missingField);
        };

        ParsedJsonObject parsed = parser.parseObject(1L, json);

        assertThatThrownBy(() -> strictValidator.validate(parsed, SYNTHETIC_SCHEMA))
                .isInstanceOf(RequestValidationException.class)
                .satisfies(ex -> {
                    RequestValidationException valEx = (RequestValidationException) ex;
                    assertThat(valEx.errorCode()).isEqualTo(ErrorCode.MISSING_REQUIRED_FIELD);
                    assertThat(valEx.category()).isEqualTo(ErrorCategory.VALIDATION);
                    assertThat(valEx.stage()).isEqualTo(ValidationStage.PRESENCE);
                    assertThat(valEx.fieldName()).contains(missingField);
                });
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{\"f1\":123,\"f2\":1,\"f3\":true,\"f4\":\"b\",\"f5\":2,\"f6\":\"c\"}",
            "{\"f1\":null,\"f2\":1,\"f3\":true,\"f4\":\"b\",\"f5\":2,\"f6\":\"c\"}",
            "{\"f1\":\"a\",\"f2\":\"1\",\"f3\":true,\"f4\":\"b\",\"f5\":2,\"f6\":\"c\"}",
            "{\"f1\":\"a\",\"f2\":null,\"f3\":true,\"f4\":\"b\",\"f5\":2,\"f6\":\"c\"}",
            "{\"f1\":\"a\",\"f2\":1,\"f3\":\"true\",\"f4\":\"b\",\"f5\":2,\"f6\":\"c\"}",
            "{\"f1\":\"a\",\"f2\":1,\"f3\":null,\"f4\":\"b\",\"f5\":2,\"f6\":\"c\"}",
            "{\"f1\":\"a\",\"f2\":1,\"f3\":true,\"f4\":\"b\",\"f5\":2,\"f6\":\"c\",\"opt\":42}"
    })
    void rejectsTypeMismatchesAndDisallowedNullsAtTypeStageWithoutLeakingValues(String json) throws Exception {
        ParsedJsonObject parsed = parser.parseObject(1L, json);

        assertThatThrownBy(() -> strictValidator.validate(parsed, SYNTHETIC_SCHEMA))
                .isInstanceOf(RequestValidationException.class)
                .satisfies(ex -> {
                    RequestValidationException valEx = (RequestValidationException) ex;
                    assertThat(valEx.errorCode()).isEqualTo(ErrorCode.INVALID_FIELD_TYPE);
                    assertThat(valEx.stage()).isEqualTo(ValidationStage.TYPE);
                    assertThat(valEx.fieldName()).isPresent();
                });
    }

    @Test
    void rejectsSingleFieldAndCrossFieldDomainViolationsAtDomainStageWithoutValueLeakage() throws Exception {
        String blankStringJson = "{\"f1\":\"   \",\"f2\":1,\"f3\":true,\"f4\":\"b\",\"f5\":2,\"f6\":\"c\"}";
        assertThatThrownBy(() -> strictValidator.validate(parser.parseObject(1L, blankStringJson), SYNTHETIC_SCHEMA))
                .isInstanceOf(RequestValidationException.class)
                .satisfies(ex -> {
                    RequestValidationException valEx = (RequestValidationException) ex;
                    assertThat(valEx.errorCode()).isEqualTo(ErrorCode.DOMAIN_VALIDATION_FAILED);
                    assertThat(valEx.stage()).isEqualTo(ValidationStage.DOMAIN);
                    assertThat(valEx.fieldName()).contains("f1");
                });

        String negativeIntJson = "{\"f1\":\"a\",\"f2\":-99999,\"f3\":true,\"f4\":\"b\",\"f5\":2,\"f6\":\"c\"}";
        assertThatThrownBy(() -> strictValidator.validate(parser.parseObject(2L, negativeIntJson), SYNTHETIC_SCHEMA))
                .isInstanceOf(RequestValidationException.class)
                .satisfies(ex -> {
                    RequestValidationException valEx = (RequestValidationException) ex;
                    assertThat(valEx.errorCode()).isEqualTo(ErrorCode.DOMAIN_VALIDATION_FAILED);
                    assertThat(valEx.stage()).isEqualTo(ValidationStage.DOMAIN);
                    assertThat(valEx.fieldName()).contains("f2");
                    assertThat(valEx.getMessage()).doesNotContain("-99999");
                });

        String crossFieldJson = "{\"f1\":\"a\",\"f2\":50,\"f3\":true,\"f4\":\"b\",\"f5\":10,\"f6\":\"c\"}";
        assertThatThrownBy(() -> strictValidator.validate(parser.parseObject(3L, crossFieldJson), SYNTHETIC_SCHEMA))
                .isInstanceOf(RequestValidationException.class)
                .satisfies(ex -> {
                    RequestValidationException valEx = (RequestValidationException) ex;
                    assertThat(valEx.errorCode()).isEqualTo(ErrorCode.DOMAIN_VALIDATION_FAILED);
                    assertThat(valEx.stage()).isEqualTo(ValidationStage.DOMAIN);
                    assertThat(valEx.fieldName()).contains("f5");
                });
    }

    @Test
    void enforcesStrictValidationStageOrderStructuralThenPresenceThenTypeThenDomain() throws Exception {
        // Simultaneously: unknown field + missing f6 + wrong type on f1 + domain failure on f2 -> STRUCTURAL wins
        ParsedJsonObject allBroken = parser.parseObject(1L, "{\"f1\":99,\"f2\":-1,\"f3\":true,\"f4\":\"b\",\"f5\":2,\"extra\":1}");
        assertThatThrownBy(() -> strictValidator.validate(allBroken, SYNTHETIC_SCHEMA))
                .isInstanceOf(RequestValidationException.class)
                .satisfies(ex -> assertThat(((RequestValidationException) ex).stage())
                        .isEqualTo(ValidationStage.STRUCTURAL));

        // Missing f6 + wrong type on f1 + domain failure on f2 -> PRESENCE wins
        ParsedJsonObject missingPlusType = parser.parseObject(2L, "{\"f1\":99,\"f2\":-1,\"f3\":true,\"f4\":\"b\",\"f5\":2}");
        assertThatThrownBy(() -> strictValidator.validate(missingPlusType, SYNTHETIC_SCHEMA))
                .isInstanceOf(RequestValidationException.class)
                .satisfies(ex -> assertThat(((RequestValidationException) ex).stage())
                        .isEqualTo(ValidationStage.PRESENCE));

        // All 6 present, wrong type on f1 + domain failure on f2 -> TYPE wins
        ParsedJsonObject typePlusDomain = parser.parseObject(3L, "{\"f1\":99,\"f2\":-1,\"f3\":true,\"f4\":\"b\",\"f5\":2,\"f6\":\"c\"}");
        assertThatThrownBy(() -> strictValidator.validate(typePlusDomain, SYNTHETIC_SCHEMA))
                .isInstanceOf(RequestValidationException.class)
                .satisfies(ex -> assertThat(((RequestValidationException) ex).stage())
                        .isEqualTo(ValidationStage.TYPE));
    }
}
