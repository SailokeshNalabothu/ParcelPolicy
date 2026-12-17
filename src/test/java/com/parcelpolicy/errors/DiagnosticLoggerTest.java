package com.parcelpolicy.errors;

import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;

class DiagnosticLoggerTest {

    @Test
    void stripsControlCharactersToPreventLogInjection() {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        DiagnosticLogger logger = new DiagnosticLogger(new PrintStream(buffer, true, StandardCharsets.UTF_8));

        logger.warnLineError(42L, ErrorCode.INVALID_JSON_SYNTAX, "bad\r\n[FAKE] line\tentry\u0000");

        String output = buffer.toString(StandardCharsets.UTF_8);
        assertThat(output)
                .isEqualTo("[WARN] line=42 code=ERR_INVALID_JSON_SYNTAX detail=bad  [FAKE] line entry "
                        + System.lineSeparator());
    }

    @Test
    void logsFatalErrorSanitized() {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        DiagnosticLogger logger = new DiagnosticLogger(new PrintStream(buffer, true, StandardCharsets.UTF_8));

        logger.errorFatal(ErrorCode.IO_FAILURE, "Stream failed\nforged");

        String output = buffer.toString(StandardCharsets.UTF_8);
        assertThat(output)
                .isEqualTo("[ERROR] code=ERR_IO_FAILURE detail=Stream failed forged"
                        + System.lineSeparator());
    }
}
