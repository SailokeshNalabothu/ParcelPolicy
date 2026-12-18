package com.parcelpolicy.app;

import com.parcelpolicy.domain.DecisionResult;
import com.parcelpolicy.errors.DiagnosticLogger;
import com.parcelpolicy.errors.ErrorCode;
import com.parcelpolicy.errors.ResourceLimitException;

import java.io.IOException;
import java.util.Objects;
import java.util.Optional;

/**
 * Streaming pipeline orchestrator reading lines sequentially from {@link BoundedLineReader},
 * executing {@link LineProcessor} in isolation, preserving input order, and emitting results via
 * {@link LineOutputWriter}.
 */
public final class ProcessingEngine {

    private final BoundedLineReader lineReader;
    private final LineProcessor lineProcessor;
    private final LineOutputWriter outputWriter;
    private final LineErrorMapper errorMapper;
    private final DiagnosticLogger diagnosticLogger;

    public ProcessingEngine(
            BoundedLineReader lineReader,
            LineProcessor lineProcessor,
            LineOutputWriter outputWriter,
            LineErrorMapper errorMapper,
            DiagnosticLogger diagnosticLogger
    ) {
        this.lineReader = Objects.requireNonNull(lineReader, "lineReader must not be null");
        this.lineProcessor = Objects.requireNonNull(lineProcessor, "lineProcessor must not be null");
        this.outputWriter = Objects.requireNonNull(outputWriter, "outputWriter must not be null");
        this.errorMapper = Objects.requireNonNull(errorMapper, "errorMapper must not be null");
        this.diagnosticLogger = Objects.requireNonNull(diagnosticLogger, "diagnosticLogger must not be null");
    }

    /**
     * Streams all input lines sequentially until EOF or {@code maxInputSizeBytes} limit breach.
     *
     * @return immutable summary of emitted outcomes
     * @throws IOException when stream read or output write fails fatally
     */
    public ProcessingSummary processStream() throws IOException {
        long linesRead = 0L;
        long emittedCount = 0L;
        long approvedCount = 0L;
        long rejectedCount = 0L;
        long errorCount = 0L;
        boolean streamLimitExceeded = false;

        while (true) {
            Optional<LineInput> next;
            try {
                next = lineReader.readNextLine();
            } catch (ResourceLimitException streamLimitEx) {
                linesRead++;
                long errorLine = linesRead;
                diagnosticLogger.errorFatal(streamLimitEx.errorCode(), streamLimitEx.getMessage());
                DecisionResult errorResult = Objects.requireNonNull(
                        errorMapper.mapError(errorLine, streamLimitEx),
                        "errorMapper must return non-null DecisionResult"
                );
                outputWriter.writeResult(errorResult);
                emittedCount++;
                errorCount++;
                streamLimitExceeded = true;
                break;
            } catch (IOException ioEx) {
                diagnosticLogger.errorFatal(ErrorCode.IO_FAILURE, "Fatal input stream read failure");
                throw ioEx;
            }

            if (next.isEmpty()) {
                break;
            }

            linesRead++;
            Optional<DecisionResult> maybeResult = lineProcessor.process(next.get());
            if (maybeResult.isEmpty()) {
                continue;
            }

            DecisionResult result = maybeResult.get();
            outputWriter.writeResult(result);
            emittedCount++;
            switch (result.outcomeCategory()) {
                case APPROVED -> approvedCount++;
                case REJECTED -> rejectedCount++;
                case ERROR -> errorCount++;
            }
        }

        return new ProcessingSummary(
                linesRead,
                emittedCount,
                approvedCount,
                rejectedCount,
                errorCount,
                streamLimitExceeded
        );
    }
}
