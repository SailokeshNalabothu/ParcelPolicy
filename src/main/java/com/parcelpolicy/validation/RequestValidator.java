package com.parcelpolicy.validation;

import com.parcelpolicy.config.EngineConfig;
import com.parcelpolicy.domain.ReturnRequest;
import com.parcelpolicy.errors.RequestValidationException;
import com.parcelpolicy.parser.ParsedJsonObject;

import java.util.Objects;

/**
 * Composite request validator orchestrating strictly separated validation stages:
 * {@code STRUCTURAL -> PRESENCE -> TYPE -> DOMAIN}, producing an immutable {@link ReturnRequest}
 * only after every layer succeeds.
 */
public final class RequestValidator {

    private final EngineConfig config;
    private final StructuralValidator structuralValidator;
    private final FieldPresenceValidator fieldPresenceValidator;
    private final TypeValidator typeValidator;
    private final DomainValidator domainValidator;

    public RequestValidator(EngineConfig config) {
        this(
                config,
                new StructuralValidator(),
                new FieldPresenceValidator(),
                new TypeValidator(),
                new DomainValidator()
        );
    }

    RequestValidator(
            EngineConfig config,
            StructuralValidator structuralValidator,
            FieldPresenceValidator fieldPresenceValidator,
            TypeValidator typeValidator,
            DomainValidator domainValidator
    ) {
        this.config = Objects.requireNonNull(config, "config must not be null");
        this.structuralValidator = Objects.requireNonNull(structuralValidator, "structuralValidator must not be null");
        this.fieldPresenceValidator = Objects.requireNonNull(fieldPresenceValidator, "fieldPresenceValidator must not be null");
        this.typeValidator = Objects.requireNonNull(typeValidator, "typeValidator must not be null");
        this.domainValidator = Objects.requireNonNull(domainValidator, "domainValidator must not be null");
    }

    /**
     * Validates a parsed flat JSON object against the supplied contract schema and binds an immutable model.
     */
    public <T extends ReturnRequest> T validate(
            ParsedJsonObject parsed,
            RequestSchema<T> schema
    ) throws RequestValidationException {
        Objects.requireNonNull(parsed, "parsed must not be null");
        Objects.requireNonNull(schema, "schema must not be null");

        structuralValidator.validate(parsed, schema, config);
        fieldPresenceValidator.validate(parsed, schema);
        typeValidator.validate(parsed, schema);
        ValidatedFields validatedFields = domainValidator.validate(parsed, schema);

        return schema.bind(validatedFields);
    }
}
