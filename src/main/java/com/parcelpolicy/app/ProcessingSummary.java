package com.parcelpolicy.app;

/**
 * Immutable summary metrics collected for one stream processing invocation.
 *
 * @param linesRead           total physical lines read from input (including skipped blank lines, if configured)
 * @param emittedCount        total output records emitted
 * @param approvedCount       count of approved decisions
 * @param rejectedCount       count of rejected decisions
 * @param errorCount          count of recoverable per-line or stream-limit errors
 * @param streamLimitExceeded whether processing halted early due to {@code maxInputSizeBytes}
 */
public record ProcessingSummary(
        long linesRead,
        long emittedCount,
        long approvedCount,
        long rejectedCount,
        long errorCount,
        boolean streamLimitExceeded
) {
}
