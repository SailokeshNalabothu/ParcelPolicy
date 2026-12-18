package com.parcelpolicy.app;

import com.parcelpolicy.config.EngineConfig;
import com.parcelpolicy.domain.DecisionResult;
import com.parcelpolicy.errors.DiagnosticLogger;
import com.parcelpolicy.errors.ParcelPolicyException;
import com.parcelpolicy.parser.ParsedJsonObject;
import com.parcelpolicy.parser.StrictJsonParser;

import java.util.Objects;
import java.util.Optional;

/**
 * Stateless per-line orchestrator establishing strict fault isolation across input records.
 *
 * <p>A parsing, validation, or resource-limit failure on one line produces an isolated error
 * {@link DecisionResult} and sanitized {@code stderr} diagnostic without leaking state or affecting
 * subsequent lines.
 */
public final class LineProcessor {

    private final EngineConfig config;
    private final StrictJsonParser parser;
    private final RequestEvaluator evaluator;
    private final LineErrorMapper errorMapper;
    private final DiagnosticLogger diagnosticLogger;

    public LineProcessor(
            EngineConfig config,
            StrictJsonParser parser,
            RequestEvaluator evaluator,
            LineErrorMapper errorMapper,
            DiagnosticLogger diagnosticLogger
    ) {
        this.config = Objects.requireNonNull(config, "config must not be null");
        this.parser = Objects.requireNonNull(parser, "parser must not be null");
        this.evaluator = Objects.requireNonNull(evaluator, "evaluator must not be null");
        this.errorMapper = Objects.requireNonNull(errorMapper, "errorMapper must not be null");
        this.diagnosticLogger = Objects.requireNonNull(diagnosticLogger, "diagnosticLogger must not be null");
    }

    /**
     * Processes one {@link LineInput} completely in isolation.
     *
     * @return decision result, or empty only when blank lines are configured to be ignored
     */
    public Optional<DecisionResult> process(LineInput input) {
        Objects.requireNonNull(input, "input must not be null");

        return switch (input) {
            case LineInput.LineFailure failure -> Optional.of(handleLineFailure(
                    failure.lineNumber(), failure.failure()));
            case LineInput.TextLine textLine -> processTextLine(textLine.lineNumber(), textLine.text());
        };
    }

    private Optional<DecisionResult> processTextLine(long lineNumber, String lineText) {
        if (!config.rejectBlankLines() && isJsonWhitespaceOnly(lineText)) {
            return Optional.empty();
        }
        try {
            ParsedJsonObject parsed = parser.parseObject(lineNumber, lineText);
            DecisionResult result = evaluator.evaluate(lineNumber, parsed);
            return Optional.of(Objects.requireNonNull(result, "evaluator must return non-null result"));
        } catch (ParcelPolicyException ex) {
            return Optional.of(handleLineFailure(lineNumber, ex));
        }
    }

    private DecisionResult handleLineFailure(long lineNumber, ParcelPolicyException ex) {
        diagnosticLogger.warnLineError(lineNumber, ex.errorCode(), ex.getMessage());
        return Objects.requireNonNull(
                errorMapper.mapError(lineNumber, ex),
                "errorMapper must return non-null DecisionResult"
        );
    }

    private static boolean isJsonWhitespaceOnly(String text) {
        for (int i = 0; i < text.length(); i++) {
            char ch = text.charAt(i);
            if (ch != ' ' && ch != '\t' && ch != '\n' && ch != '\r') {
                return false;
            }
        }
        return true;
    }
}
