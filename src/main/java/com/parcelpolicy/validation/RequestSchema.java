package com.parcelpolicy.validation;

import com.parcelpolicy.domain.ReturnRequest;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;

/**
 * Immutable contract schema binding validated fields into an immutable {@link ReturnRequest}.
 *
 * <p>Enforces the authoritative six-mandatory-field structural constraint when constructed via
 * {@link #forSixMandatoryFields(List, List, Function)}.
 *
 * @param <T> concrete immutable {@link ReturnRequest} model type
 */
public final class RequestSchema<T extends ReturnRequest> {

    /** Authoritative mandatory field count required by Sections 3 and 7. */
    public static final int REQUIRED_MANDATORY_FIELD_COUNT = 6;

    private final List<FieldDefinition> fields;
    private final Map<String, FieldDefinition> fieldsByName;
    private final List<FieldDefinition> requiredFields;
    private final List<CrossFieldDomainRule> crossFieldRules;
    private final Function<ValidatedFields, T> binder;

    private RequestSchema(
            List<FieldDefinition> fields,
            List<CrossFieldDomainRule> crossFieldRules,
            Function<ValidatedFields, T> binder
    ) {
        Objects.requireNonNull(fields, "fields must not be null");
        Objects.requireNonNull(crossFieldRules, "crossFieldRules must not be null");
        Objects.requireNonNull(binder, "binder must not be null");

        Map<String, FieldDefinition> indexed = new LinkedHashMap<>();
        for (FieldDefinition def : fields) {
            if (indexed.putIfAbsent(def.name(), def) != null) {
                throw new IllegalArgumentException("Duplicate field definition in schema: " + def.name());
            }
        }

        this.fields = List.copyOf(fields);
        this.fieldsByName = Collections.unmodifiableMap(indexed);
        this.requiredFields = fields.stream().filter(FieldDefinition::required).toList();
        this.crossFieldRules = List.copyOf(crossFieldRules);
        this.binder = binder;
    }

    /**
     * Builds a strict contract schema requiring exactly {@value #REQUIRED_MANDATORY_FIELD_COUNT} mandatory fields.
     */
    public static <T extends ReturnRequest> RequestSchema<T> forSixMandatoryFields(
            List<FieldDefinition> fields,
            List<CrossFieldDomainRule> crossFieldRules,
            Function<ValidatedFields, T> binder
    ) {
        RequestSchema<T> schema = new RequestSchema<>(fields, crossFieldRules, binder);
        if (schema.requiredFields.size() != REQUIRED_MANDATORY_FIELD_COUNT) {
            throw new IllegalArgumentException(
                    "Contract schema must define exactly "
                            + REQUIRED_MANDATORY_FIELD_COUNT
                            + " mandatory fields, found "
                            + schema.requiredFields.size()
            );
        }
        return schema;
    }

    public List<FieldDefinition> fields() {
        return fields;
    }

    public List<FieldDefinition> requiredFields() {
        return requiredFields;
    }

    public List<CrossFieldDomainRule> crossFieldRules() {
        return crossFieldRules;
    }

    public boolean containsField(String fieldName) {
        return fieldsByName.containsKey(fieldName);
    }

    T bind(ValidatedFields validatedFields) {
        T model = binder.apply(validatedFields);
        return Objects.requireNonNull(model, "Schema binder must return a non-null ReturnRequest");
    }
}
