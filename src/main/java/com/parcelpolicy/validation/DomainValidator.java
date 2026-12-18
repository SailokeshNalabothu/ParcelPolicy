package com.parcelpolicy.validation;

import com.parcelpolicy.errors.ErrorCode;
import com.parcelpolicy.errors.RequestValidationException;
import com.parcelpolicy.errors.ValidationStage;
import com.parcelpolicy.parser.ParsedJsonObject;
import com.parcelpolicy.parser.ParsedValue;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Domain validation layer evaluating single-field and cross-field semantic invariants after type checks.
 */
public final class DomainValidator {

    public ValidatedFields validate(ParsedJsonObject parsed, RequestSchema<?> schema)
            throws RequestValidationException {
        Objects.requireNonNull(parsed, "parsed must not be null");
        Objects.requireNonNull(schema, "schema must not be null");
        Map<String, ParsedValue> knownEntries = new LinkedHashMap<>();

        for (FieldDefinition field : schema.fields()) {
            Optional<ParsedValue> maybeValue = parsed.get(field.name());
            if (maybeValue.isEmpty()) {
                continue;
            }
            ParsedValue value = maybeValue.get();
            knownEntries.put(field.name(), value);

            if (value instanceof ParsedValue.NullValue) {
                continue;
            }
            for (FieldDomainRule rule : field.domainRules()) {
                Optional<String> failure = rule.validate(value);
                if (failure.isPresent()) {
                    throw new RequestValidationException(
                            ErrorCode.DOMAIN_VALIDATION_FAILED,
                            ValidationStage.DOMAIN,
                            field.name(),
                            failure.get()
                    );
                }
            }
        }

        ValidatedFields validatedFields = new ValidatedFields(knownEntries);
        for (CrossFieldDomainRule crossRule : schema.crossFieldRules()) {
            crossRule.validate(validatedFields);
        }
        return validatedFields;
    }
}
