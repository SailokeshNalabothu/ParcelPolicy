package com.parcelpolicy.validation;

import com.parcelpolicy.domain.ReturnRequest;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class RequestSchemaTest {

    private record SyntheticRequest(
            String f1,
            long f2,
            boolean f3,
            String f4,
            long f5,
            String f6
    ) implements ReturnRequest {
    }

    @Test
    void buildsSchemaWhenExactlySixMandatoryFieldsAreDefined() {
        RequestSchema<SyntheticRequest> schema = RequestSchema.forSixMandatoryFields(
                List.of(
                        FieldDefinition.mandatory("f1", FieldExpectedType.STRING),
                        FieldDefinition.mandatory("f2", FieldExpectedType.INT64),
                        FieldDefinition.mandatory("f3", FieldExpectedType.BOOLEAN),
                        FieldDefinition.mandatory("f4", FieldExpectedType.STRING),
                        FieldDefinition.mandatory("f5", FieldExpectedType.INT64),
                        FieldDefinition.mandatory("f6", FieldExpectedType.STRING),
                        FieldDefinition.optional("opt", FieldExpectedType.STRING, true)
                ),
                List.of(),
                vf -> new SyntheticRequest(
                        vf.requireString("f1"),
                        vf.requireInt64("f2"),
                        vf.requireBoolean("f3"),
                        vf.requireString("f4"),
                        vf.requireInt64("f5"),
                        vf.requireString("f6")
                )
        );

        assertThat(schema.requiredFields()).hasSize(6);
        assertThat(schema.fields()).hasSize(7);
        assertThat(schema.containsField("opt")).isTrue();
    }

    @Test
    void rejectsSchemasWithoutExactlySixMandatoryFields() {
        List<FieldDefinition> fiveMandatory = List.of(
                FieldDefinition.mandatory("f1", FieldExpectedType.STRING),
                FieldDefinition.mandatory("f2", FieldExpectedType.INT64),
                FieldDefinition.mandatory("f3", FieldExpectedType.BOOLEAN),
                FieldDefinition.mandatory("f4", FieldExpectedType.STRING),
                FieldDefinition.mandatory("f5", FieldExpectedType.INT64),
                FieldDefinition.optional("opt", FieldExpectedType.STRING, true)
        );

        assertThatThrownBy(() -> RequestSchema.forSixMandatoryFields(
                fiveMandatory, List.of(), vf -> new SyntheticRequest("", 0L, false, "", 0L, "")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("exactly 6 mandatory fields");
    }

    @Test
    void rejectsDuplicateFieldDefinitionsInSchema() {
        List<FieldDefinition> duplicates = List.of(
                FieldDefinition.mandatory("f1", FieldExpectedType.STRING),
                FieldDefinition.mandatory("f1", FieldExpectedType.STRING),
                FieldDefinition.mandatory("f3", FieldExpectedType.STRING),
                FieldDefinition.mandatory("f4", FieldExpectedType.STRING),
                FieldDefinition.mandatory("f5", FieldExpectedType.STRING),
                FieldDefinition.mandatory("f6", FieldExpectedType.STRING)
        );

        assertThatThrownBy(() -> RequestSchema.forSixMandatoryFields(
                duplicates, List.of(), vf -> new SyntheticRequest("", 0L, false, "", 0L, "")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Duplicate field definition");
    }

    @Test
    void authoritativeContractPlaceholderRefusesExecutionUntilSpecProvided() {
        assertThatThrownBy(AuthoritativeContractPlaceholder::unimplementedSchema)
                .isInstanceOf(UnsupportedOperationException.class)
                .hasMessageContaining("SPEC-01");
    }
}
