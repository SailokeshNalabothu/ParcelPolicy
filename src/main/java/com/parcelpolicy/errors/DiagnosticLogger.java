package com.parcelpolicy.errors;

import java.io.PrintStream;
import java.util.Objects;

/**
 * Sanitized diagnostic logger writing operational telemetry exclusively to {@code stderr} (or an
 * injected diagnostic stream).
 *
 * <p>Strips control characters to prevent log injection and never emits raw request values or
 * stack traces during normal request error handling.
 */
public final class DiagnosticLogger {

    private final PrintStream errStream;

    public DiagnosticLogger(PrintStream errStream) {
        this.errStream = Objects.requireNonNull(errStream, "errStream must not be null");
    }

    /**
     * Logs a sanitized recoverable line-processing diagnostic without raw request payload values.
     */
    public void warnLineError(long lineNumber, ErrorCode code, String sanitizedDetail) {
        String safeCode = code.code();
        String safeDetail = sanitize(sanitizedDetail);
        errStream.println("[WARN] line=" + lineNumber + " code=" + safeCode + " detail=" + safeDetail);
    }

    /**
     * Logs a fatal engine/IO diagnostic without stack trace emission to stdout.
     */
    public void errorFatal(ErrorCode code, String sanitizedDetail) {
        String safeCode = code.code();
        String safeDetail = sanitize(sanitizedDetail);
        errStream.println("[ERROR] code=" + safeCode + " detail=" + safeDetail);
    }

    static String sanitize(String input) {
        if (input == null || input.isEmpty()) {
            return "";
        }
        StringBuilder sb = new StringBuilder(input.length());
        for (int i = 0; i < input.length(); i++) {
            char ch = input.charAt(i);
            if (ch < 0x20 || ch == 0x7F) {
                sb.append(' ');
            } else {
                sb.append(ch);
            }
        }
        return sb.toString();
    }
}
