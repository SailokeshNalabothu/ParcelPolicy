package com.parcelpolicy.app;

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
import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.Combinators;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class StreamIsolationProperties {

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

    private sealed interface GeneratedLine permits GeneratedLine.ValidLine, GeneratedLine.BadLine {
        byte[] rawBytes();

        record ValidLine(boolean approve, byte[] rawBytes) implements GeneratedLine {
        }

        record BadLine(byte[] rawBytes) implements GeneratedLine {
        }
    }

    @Property(tries = 150)
    void arbitraryCorruptLinesNeverAffectSurroundingValidLinesOrOrdering(
            @ForAll("mixedStreamLines") List<GeneratedLine> lines
    ) throws Exception {
        ResourceLimits limits = new ResourceLimits(128, 1_000_000L, 16, 128, 32);
        EngineConfig config = new EngineConfig(limits, true, true, true, true);
        RequestValidator validator = new RequestValidator(config);
        DiagnosticLogger logger = new DiagnosticLogger(new PrintStream(new ByteArrayOutputStream()));

        ByteArrayOutputStream streamBytes = new ByteArrayOutputStream();
        for (GeneratedLine line : lines) {
            streamBytes.write(line.rawBytes());
            streamBytes.write('\n');
        }

        List<DecisionResult> results = new ArrayList<>();
        ProcessingEngine engine = new ProcessingEngine(
                new BoundedLineReader(new ByteArrayInputStream(streamBytes.toByteArray()), limits),
                new LineProcessor(
                        config,
                        new StrictJsonParser(config),
                        (lineNum, parsed) -> {
                            SyntheticRequest req = validator.validate(parsed, SCHEMA);
                            return new DecisionResult.PendingSpecOutcome(
                                    lineNum,
                                    req.f3() ? DecisionOutcomeCategory.APPROVED : DecisionOutcomeCategory.REJECTED
                            );
                        },
                        (lineNum, ex) -> new DecisionResult.PendingSpecOutcome(lineNum, DecisionOutcomeCategory.ERROR),
                        logger
                ),
                results::add,
                (lineNum, ex) -> new DecisionResult.PendingSpecOutcome(lineNum, DecisionOutcomeCategory.ERROR),
                logger
        );

        ProcessingSummary summary = engine.processStream();

        assertThat(summary.linesRead()).isEqualTo(lines.size());
        assertThat(summary.emittedCount()).isEqualTo(lines.size());
        assertThat(results).hasSize(lines.size());

        for (int i = 0; i < lines.size(); i++) {
            DecisionResult actual = results.get(i);
            assertThat(actual.lineNumber()).isEqualTo(i + 1L);
            switch (lines.get(i)) {
                case GeneratedLine.ValidLine v -> assertThat(actual.outcomeCategory())
                        .isEqualTo(v.approve() ? DecisionOutcomeCategory.APPROVED : DecisionOutcomeCategory.REJECTED);
                case GeneratedLine.BadLine ignored -> assertThat(actual.outcomeCategory())
                        .isEqualTo(DecisionOutcomeCategory.ERROR);
            }
        }
    }

    @Provide
    Arbitrary<List<GeneratedLine>> mixedStreamLines() {
        Arbitrary<GeneratedLine> valid = Combinators.combine(
                Arbitraries.of(true, false),
                Arbitraries.longs().between(-10_000L, 10_000L)
        ).as((approve, num) -> new GeneratedLine.ValidLine(
                approve,
                ("{\"f1\":\"ok\",\"f2\":" + num + ",\"f3\":" + approve
                        + ",\"f4\":\"z\",\"f5\":1,\"f6\":\"end\"}").getBytes(StandardCharsets.UTF_8)
        ));

        Arbitrary<GeneratedLine> bad = Arbitraries.oneOf(
                Arbitraries.of(
                        "{",
                        "{\"f1\":123}",
                        "{\"f1\":\"a\",\"f1\":\"b\"}",
                        "[]",
                        "",
                        "{\"f1\":\"" + "X".repeat(200) + "\"}"
                ).map(s -> (GeneratedLine) new GeneratedLine.BadLine(s.getBytes(StandardCharsets.UTF_8))),
                Arbitraries.just((GeneratedLine) new GeneratedLine.BadLine(
                        new byte[]{'{', '"', 'a', '"', ':', (byte) 0xFF, '}'}))
        );

        return Arbitraries.frequencyOf(
                net.jqwik.api.Tuple.of(2, valid),
                net.jqwik.api.Tuple.of(2, bad)
        ).list().ofMinSize(0).ofMaxSize(30);
    }
}
