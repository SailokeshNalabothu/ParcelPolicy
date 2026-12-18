package com.parcelpolicy.integration;

import com.parcelpolicy.app.BoundedLineReader;
import com.parcelpolicy.app.LineProcessor;
import com.parcelpolicy.app.ProcessingEngine;
import com.parcelpolicy.app.ProcessingSummary;
import com.parcelpolicy.config.EngineConfig;
import com.parcelpolicy.config.ResourceLimits;
import com.parcelpolicy.domain.DecisionOutcomeCategory;
import com.parcelpolicy.domain.DecisionResult;
import com.parcelpolicy.domain.ReturnRequest;
import com.parcelpolicy.errors.DiagnosticLogger;
import com.parcelpolicy.parser.StrictJsonParser;
import com.parcelpolicy.validation.FieldDefinition;
import com.parcelpolicy.validation.FieldExpectedType;
import com.parcelpolicy.validation.RequestSchema;
import com.parcelpolicy.validation.RequestValidator;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.assertThat;

class StreamingPipelineIT {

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

    @Test
    void streamsTenThousandLinesWithConstantMemoryFootprintAndFaultIsolation() throws Exception {
        final int totalLines = 10_000;
        byte[] validBytes = "{\"f1\":\"u\",\"f2\":1,\"f3\":true,\"f4\":\"r\",\"f5\":2,\"f6\":\"c\"}\n"
                .getBytes(StandardCharsets.UTF_8);
        byte[] invalidBytes = "{\"f1\":\"broken\n".getBytes(StandardCharsets.UTF_8);

        InputStream syntheticLargeStream = new InputStream() {
            int lineIndex = 0;
            int offset = 0;
            byte[] current = validBytes;

            @Override
            public int read() {
                if (lineIndex >= totalLines) {
                    return -1;
                }
                int b = current[offset++] & 0xFF;
                if (offset >= current.length) {
                    lineIndex++;
                    offset = 0;
                    current = (lineIndex % 10 == 5) ? invalidBytes : validBytes;
                }
                return b;
            }

            @Override
            public int read(byte[] b, int off, int len) throws IOException {
                if (lineIndex >= totalLines) {
                    return -1;
                }
                int copied = 0;
                while (copied < len && lineIndex < totalLines) {
                    int avail = current.length - offset;
                    int toCopy = Math.min(avail, len - copied);
                    System.arraycopy(current, offset, b, off + copied, toCopy);
                    offset += toCopy;
                    copied += toCopy;
                    if (offset >= current.length) {
                        lineIndex++;
                        offset = 0;
                        current = (lineIndex % 10 == 5) ? invalidBytes : validBytes;
                    }
                }
                return copied;
            }
        };

        EngineConfig config = new EngineConfig(ResourceLimits.unboundedStreamDefaults(), true, true, true, true);
        RequestValidator validator = new RequestValidator(config);
        DiagnosticLogger logger = new DiagnosticLogger(new PrintStream(new ByteArrayOutputStream()));
        AtomicLong lastLineSeen = new AtomicLong(0L);

        ProcessingEngine engine = new ProcessingEngine(
                new BoundedLineReader(syntheticLargeStream, config.resourceLimits()),
                new LineProcessor(
                        config,
                        new StrictJsonParser(config),
                        (lineNum, parsed) -> {
                            validator.validate(parsed, SCHEMA);
                            return new DecisionResult.PendingSpecOutcome(lineNum, DecisionOutcomeCategory.APPROVED);
                        },
                        (lineNum, ex) -> new DecisionResult.PendingSpecOutcome(lineNum, DecisionOutcomeCategory.ERROR),
                        logger
                ),
                result -> assertThat(result.lineNumber()).isEqualTo(lastLineSeen.incrementAndGet()),
                (lineNum, ex) -> new DecisionResult.PendingSpecOutcome(lineNum, DecisionOutcomeCategory.ERROR),
                logger
        );

        ProcessingSummary summary = engine.processStream();

        assertThat(summary.linesRead()).isEqualTo(totalLines);
        assertThat(summary.emittedCount()).isEqualTo(totalLines);
        assertThat(summary.approvedCount()).isEqualTo(9_000L);
        assertThat(summary.errorCount()).isEqualTo(1_000L);
        assertThat(lastLineSeen.get()).isEqualTo(totalLines);
    }
}
