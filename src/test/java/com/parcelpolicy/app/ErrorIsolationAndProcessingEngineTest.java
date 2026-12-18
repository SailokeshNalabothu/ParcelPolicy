package com.parcelpolicy.app;

import com.parcelpolicy.config.EngineConfig;
import com.parcelpolicy.config.ResourceLimits;
import com.parcelpolicy.domain.DecisionOutcomeCategory;
import com.parcelpolicy.domain.DecisionResult;
import com.parcelpolicy.domain.ReturnRequest;
import com.parcelpolicy.errors.DiagnosticLogger;
import com.parcelpolicy.errors.ErrorCode;
import com.parcelpolicy.errors.ParcelPolicyException;
import com.parcelpolicy.parser.StrictJsonParser;
import com.parcelpolicy.validation.FieldDefinition;
import com.parcelpolicy.validation.FieldExpectedType;
import com.parcelpolicy.validation.RequestSchema;
import com.parcelpolicy.validation.RequestValidator;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ErrorIsolationAndProcessingEngineTest {

    private record SyntheticRequest(
            String f1, long f2, boolean f3, String f4, long f5, String f6
    ) implements ReturnRequest {
    }

    private static final RequestSchema<SyntheticRequest> SCHEMA = RequestSchema.forSixMandatoryFields(
            List.of(
                    FieldDefinition.mandatory("f1", FieldExpectedType.STRING),
                    FieldDefinition.mandatory("f2", FieldExpectedType.INT64),
                    FieldDefinition.mandatory("f3", FieldExpectedType.BOOLEAN),
                    FieldDefinition.mandatory("f4", FieldExpectedType.STRING),
                    FieldDefinition.mandatory("f5", FieldExpectedType.INT64),
                    FieldDefinition.mandatory("f6", FieldExpectedType.STRING)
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

    private record RecordedLineError(long lineNumber, ErrorCode code, DecisionOutcomeCategory category) {
    }

    @Test
    void isolatesErrorsAcrossMixedStreamAndPreservesLineOrderingWithoutStateLeak() throws Exception {
        ResourceLimits limits = new ResourceLimits(120, 10_000L, 16, 128, 32);
        EngineConfig config = new EngineConfig(limits, true, true, true, true);

        String valid1 = "{\"f1\":\"SECRET_USER_1\",\"f2\":10,\"f3\":true,\"f4\":\"ok\",\"f5\":1,\"f6\":\"x\"}";
        String badJson = "{\"f1\":\"SECRET_BAD_JSON\",";
        String oversized = "{\"f1\":\"" + "A".repeat(200) + "\"}";
        String missingField = "{\"f1\":\"SECRET_MISSING\",\"f2\":10,\"f3\":true,\"f4\":\"ok\",\"f5\":1}";
        String duplicateKey = "{\"f1\":\"a\",\"f1\":\"b\",\"f2\":10,\"f3\":true,\"f4\":\"ok\",\"f5\":1,\"f6\":\"x\"}";
        String valid2 = "{\"f1\":\"SECRET_USER_2\",\"f2\":-5,\"f3\":false,\"f4\":\"ok2\",\"f5\":2,\"f6\":\"y\"}";

        byte[] invalidUtf8Line = new byte[]{'{', '"', 'f', '1', '"', ':', '"', (byte) 0xFF, '"', '}'};

        byte[] stream = concat(
                (valid1 + "\n").getBytes(StandardCharsets.UTF_8),
                (badJson + "\n").getBytes(StandardCharsets.UTF_8),
                (oversized + "\n").getBytes(StandardCharsets.UTF_8),
                invalidUtf8Line, "\n".getBytes(StandardCharsets.UTF_8),
                (missingField + "\n").getBytes(StandardCharsets.UTF_8),
                (duplicateKey + "\n").getBytes(StandardCharsets.UTF_8),
                (valid2 + "\n").getBytes(StandardCharsets.UTF_8)
        );

        ByteArrayOutputStream errBuffer = new ByteArrayOutputStream();
        DiagnosticLogger logger = new DiagnosticLogger(new PrintStream(errBuffer, true, StandardCharsets.UTF_8));
        RequestValidator validator = new RequestValidator(config);

        List<DecisionResult> emitted = new ArrayList<>();
        List<RecordedLineError> recordedErrors = new ArrayList<>();

        RequestEvaluator evaluator = (lineNumber, parsed) -> {
            SyntheticRequest req = validator.validate(parsed, SCHEMA);
            DecisionOutcomeCategory outcome = req.f3()
                    ? DecisionOutcomeCategory.APPROVED
                    : DecisionOutcomeCategory.REJECTED;
            return new DecisionResult.PendingSpecOutcome(lineNumber, outcome);
        };
        LineErrorMapper errorMapper = (lineNumber, ex) -> {
            recordedErrors.add(new RecordedLineError(lineNumber, ex.errorCode(), DecisionOutcomeCategory.ERROR));
            return new DecisionResult.PendingSpecOutcome(lineNumber, DecisionOutcomeCategory.ERROR);
        };

        ProcessingEngine engine = new ProcessingEngine(
                new BoundedLineReader(new ByteArrayInputStream(stream), limits),
                new LineProcessor(config, new StrictJsonParser(config), evaluator, errorMapper, logger),
                emitted::add,
                errorMapper,
                logger
        );

        ProcessingSummary summary = engine.processStream();

        assertThat(summary.linesRead()).isEqualTo(7L);
        assertThat(summary.emittedCount()).isEqualTo(7L);
        assertThat(summary.approvedCount()).isEqualTo(1L);
        assertThat(summary.rejectedCount()).isEqualTo(1L);
        assertThat(summary.errorCount()).isEqualTo(5L);
        assertThat(summary.streamLimitExceeded()).isFalse();

        assertThat(emitted).containsExactly(
                new DecisionResult.PendingSpecOutcome(1L, DecisionOutcomeCategory.APPROVED),
                new DecisionResult.PendingSpecOutcome(2L, DecisionOutcomeCategory.ERROR),
                new DecisionResult.PendingSpecOutcome(3L, DecisionOutcomeCategory.ERROR),
                new DecisionResult.PendingSpecOutcome(4L, DecisionOutcomeCategory.ERROR),
                new DecisionResult.PendingSpecOutcome(5L, DecisionOutcomeCategory.ERROR),
                new DecisionResult.PendingSpecOutcome(6L, DecisionOutcomeCategory.ERROR),
                new DecisionResult.PendingSpecOutcome(7L, DecisionOutcomeCategory.REJECTED)
        );

        assertThat(recordedErrors).extracting(RecordedLineError::lineNumber)
                .containsExactly(2L, 3L, 4L, 5L, 6L);
        assertThat(recordedErrors).extracting(RecordedLineError::code)
                .containsExactly(
                        ErrorCode.UNEXPECTED_EOF,
                        ErrorCode.MAX_LINE_LENGTH_EXCEEDED,
                        ErrorCode.INVALID_UTF8,
                        ErrorCode.MISSING_REQUIRED_FIELD,
                        ErrorCode.DUPLICATE_KEY
                );

        String errLog = errBuffer.toString(StandardCharsets.UTF_8);
        assertThat(errLog).doesNotContain("SECRET_BAD_JSON", "SECRET_MISSING", "SECRET_USER_1", "SECRET_USER_2");
        assertThat(errLog).doesNotContain("Exception", "\tat ");
    }

    @Test
    void skipsBlankLinesOnlyWhenConfiguredToIgnoreThem() throws Exception {
        String valid = "{\"f1\":\"a\",\"f2\":1,\"f3\":true,\"f4\":\"b\",\"f5\":2,\"f6\":\"c\"}";
        byte[] bytes = ("\n  \t \r\n" + valid + "\n\n").getBytes(StandardCharsets.UTF_8);

        EngineConfig ignoreBlank = new EngineConfig(ResourceLimits.defaults(), true, true, true, false);
        RequestValidator validator = new RequestValidator(ignoreBlank);
        DiagnosticLogger logger = new DiagnosticLogger(new PrintStream(new ByteArrayOutputStream()));

        List<DecisionResult> emitted = new ArrayList<>();
        ProcessingEngine engine = new ProcessingEngine(
                new BoundedLineReader(new ByteArrayInputStream(bytes), ignoreBlank.resourceLimits()),
                new LineProcessor(
                        ignoreBlank,
                        new StrictJsonParser(ignoreBlank),
                        (line, parsed) -> {
                            validator.validate(parsed, SCHEMA);
                            return new DecisionResult.PendingSpecOutcome(line, DecisionOutcomeCategory.APPROVED);
                        },
                        (line, ex) -> new DecisionResult.PendingSpecOutcome(line, DecisionOutcomeCategory.ERROR),
                        logger
                ),
                emitted::add,
                (line, ex) -> new DecisionResult.PendingSpecOutcome(line, DecisionOutcomeCategory.ERROR),
                logger
        );

        ProcessingSummary summary = engine.processStream();
        assertThat(summary.linesRead()).isEqualTo(4L);
        assertThat(summary.emittedCount()).isEqualTo(1L);
        assertThat(summary.approvedCount()).isEqualTo(1L);
        assertThat(emitted).containsExactly(new DecisionResult.PendingSpecOutcome(3L, DecisionOutcomeCategory.APPROVED));
    }

    @Test
    void haltsCleanlyWithErrorRecordWhenMaxInputSizeBytesExceeded() throws Exception {
        String valid = "{\"f1\":\"a\",\"f2\":1,\"f3\":true,\"f4\":\"b\",\"f5\":2,\"f6\":\"c\"}";
        byte[] twoLines = (valid + "\n" + valid + "\n").getBytes(StandardCharsets.UTF_8);

        ResourceLimits tightStream = new ResourceLimits(256, valid.length() + 5L, 16, 128, 32);
        EngineConfig config = new EngineConfig(tightStream, true, true, true, true);
        RequestValidator validator = new RequestValidator(config);
        ByteArrayOutputStream errBuf = new ByteArrayOutputStream();
        DiagnosticLogger logger = new DiagnosticLogger(new PrintStream(errBuf, true, StandardCharsets.UTF_8));

        List<DecisionResult> emitted = new ArrayList<>();
        List<ParcelPolicyException> errors = new ArrayList<>();

        ProcessingEngine engine = new ProcessingEngine(
                new BoundedLineReader(new ByteArrayInputStream(twoLines), tightStream),
                new LineProcessor(
                        config,
                        new StrictJsonParser(config),
                        (line, parsed) -> {
                            validator.validate(parsed, SCHEMA);
                            return new DecisionResult.PendingSpecOutcome(line, DecisionOutcomeCategory.APPROVED);
                        },
                        (line, ex) -> {
                            errors.add(ex);
                            return new DecisionResult.PendingSpecOutcome(line, DecisionOutcomeCategory.ERROR);
                        },
                        logger
                ),
                emitted::add,
                (line, ex) -> {
                    errors.add(ex);
                    return new DecisionResult.PendingSpecOutcome(line, DecisionOutcomeCategory.ERROR);
                },
                logger
        );

        ProcessingSummary summary = engine.processStream();
        assertThat(summary.linesRead()).isEqualTo(2L);
        assertThat(summary.emittedCount()).isEqualTo(2L);
        assertThat(summary.approvedCount()).isEqualTo(1L);
        assertThat(summary.errorCount()).isEqualTo(1L);
        assertThat(summary.streamLimitExceeded()).isTrue();
        assertThat(errors).hasSize(1);
        assertThat(errors.getFirst().errorCode()).isEqualTo(ErrorCode.MAX_INPUT_SIZE_EXCEEDED);
    }

    @Test
    void authoritativePlaceholdersAndApplicationCheckConfigBehaveSafely() {
        assertThatThrownBy(AuthoritativePipelinePlaceholder::unimplementedEvaluator)
                .isInstanceOf(UnsupportedOperationException.class);
        assertThatThrownBy(AuthoritativePipelinePlaceholder::unimplementedErrorMapper)
                .isInstanceOf(UnsupportedOperationException.class);
        assertThatThrownBy(AuthoritativePipelinePlaceholder::unimplementedOutputWriter)
                .isInstanceOf(UnsupportedOperationException.class);

        ByteArrayOutputStream errBuf = new ByteArrayOutputStream();
        DiagnosticLogger logger = new DiagnosticLogger(new PrintStream(errBuf, true, StandardCharsets.UTF_8));

        assertThat(ParcelPolicyApplication.run(new String[]{"--check-config"}, logger)).isZero();
        assertThat(ParcelPolicyApplication.run(new String[]{}, logger)).isEqualTo(1);
        assertThat(errBuf.toString(StandardCharsets.UTF_8)).contains("SPEC-01..SPEC-10");
    }

    private static byte[] concat(byte[]... parts) {
        int total = 0;
        for (byte[] p : parts) {
            total += p.length;
        }
        byte[] result = new byte[total];
        int offset = 0;
        for (byte[] p : parts) {
            System.arraycopy(p, 0, result, offset, p.length);
            offset += p.length;
        }
        return result;
    }
}
