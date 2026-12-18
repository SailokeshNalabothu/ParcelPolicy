package com.parcelpolicy.app;

import com.parcelpolicy.config.ResourceLimits;
import com.parcelpolicy.errors.ErrorCode;
import com.parcelpolicy.errors.JsonParseException;
import com.parcelpolicy.errors.ResourceLimitException;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class BoundedLineReaderTest {

    @Test
    void returnsEmptyOnEmptyStream() throws Exception {
        BoundedLineReader reader = new BoundedLineReader(
                new ByteArrayInputStream(new byte[0]),
                ResourceLimits.defaults()
        );

        assertThat(reader.readNextLine()).isEmpty();
        assertThat(reader.readNextLine()).isEmpty();
    }

    @Test
    void handlesLfCrLfTrailingEofAndBareCrCorrectly() throws Exception {
        byte[] input = "{\"a\":1}\n{\"b\":2}\r\n\n{\"c\":3\r}\r\n{\"d\":4}"
                .getBytes(StandardCharsets.UTF_8);
        BoundedLineReader reader = new BoundedLineReader(
                new ByteArrayInputStream(input),
                ResourceLimits.defaults()
        );

        assertThat(reader.readNextLine()).contains(new LineInput.TextLine(1L, "{\"a\":1}"));
        assertThat(reader.readNextLine()).contains(new LineInput.TextLine(2L, "{\"b\":2}"));
        assertThat(reader.readNextLine()).contains(new LineInput.TextLine(3L, ""));
        assertThat(reader.readNextLine()).contains(new LineInput.TextLine(4L, "{\"c\":3\r}"));
        assertThat(reader.readNextLine()).contains(new LineInput.TextLine(5L, "{\"d\":4}"));
        assertThat(reader.readNextLine()).isEmpty();
    }

    @Test
    void decodesMultiByteUtf8AcrossLineBoundaries() throws Exception {
        String line1 = "{\"emoji\":\"\uD83D\uDE00\",\"txt\":\"caf\u00e9-\u4E2D\"}";
        String line2 = "{\"ok\":true}";
        byte[] bytes = (line1 + "\n" + line2 + "\n").getBytes(StandardCharsets.UTF_8);

        BoundedLineReader reader = new BoundedLineReader(
                new ByteArrayInputStream(bytes),
                ResourceLimits.defaults()
        );

        assertThat(reader.readNextLine()).contains(new LineInput.TextLine(1L, line1));
        assertThat(reader.readNextLine()).contains(new LineInput.TextLine(2L, line2));
        assertThat(reader.readNextLine()).isEmpty();
    }

    @Test
    void rejectsInvalidUtf8SequencesPerLineWithoutCorruptingSubsequentLines() throws Exception {
        byte[] prefix = "{\"k\":\"".getBytes(StandardCharsets.UTF_8);
        byte[] invalidUtf8 = new byte[]{(byte) 0xFF};
        byte[] overlong = new byte[]{(byte) 0xC0, (byte) 0xAF};
        byte[] utf8Surrogate = new byte[]{(byte) 0xED, (byte) 0xA0, (byte) 0x80};
        byte[] line2 = "{\"valid\":1}\n".getBytes(StandardCharsets.UTF_8);
        byte[] line3Prefix = "{\"x\":1}\n".getBytes(StandardCharsets.UTF_8);

        byte[] streamBytes = concat(
                prefix, invalidUtf8, "\"}\n".getBytes(StandardCharsets.UTF_8),
                line2,
                overlong, "\n".getBytes(StandardCharsets.UTF_8),
                utf8Surrogate, "\n".getBytes(StandardCharsets.UTF_8),
                line3Prefix
        );

        BoundedLineReader reader = new BoundedLineReader(
                new ByteArrayInputStream(streamBytes),
                ResourceLimits.defaults()
        );

        LineInput first = reader.readNextLine().orElseThrow();
        assertThat(first).isInstanceOf(LineInput.LineFailure.class);
        JsonParseException ex1 = (JsonParseException) ((LineInput.LineFailure) first).failure();
        assertThat(ex1.errorCode()).isEqualTo(ErrorCode.INVALID_UTF8);
        assertThat(ex1.position().line()).isEqualTo(1L);
        assertThat(ex1.position().charOffset()).isEqualTo(6);

        assertThat(reader.readNextLine()).contains(new LineInput.TextLine(2L, "{\"valid\":1}"));

        LineInput third = reader.readNextLine().orElseThrow();
        assertThat(((LineInput.LineFailure) third).failure().errorCode()).isEqualTo(ErrorCode.INVALID_UTF8);

        LineInput fourth = reader.readNextLine().orElseThrow();
        assertThat(((LineInput.LineFailure) fourth).failure().errorCode()).isEqualTo(ErrorCode.INVALID_UTF8);

        assertThat(reader.readNextLine()).contains(new LineInput.TextLine(5L, "{\"x\":1}"));
        assertThat(reader.readNextLine()).isEmpty();
    }

    @Test
    void enforcesExactMaxLineLengthBoundaryForLfCrLfAndEof() throws Exception {
        ResourceLimits limits = new ResourceLimits(4, 1024L, 10, 256, 16);
        byte[] input = "abcd\nefgh\r\nijkl".getBytes(StandardCharsets.UTF_8);

        BoundedLineReader reader = new BoundedLineReader(new ByteArrayInputStream(input), limits);

        assertThat(reader.readNextLine()).contains(new LineInput.TextLine(1L, "abcd"));
        assertThat(reader.readNextLine()).contains(new LineInput.TextLine(2L, "efgh"));
        assertThat(reader.readNextLine()).contains(new LineInput.TextLine(3L, "ijkl"));
        assertThat(reader.readNextLine()).isEmpty();
    }

    @Test
    void drainsOversizedLinesAndIsolatesSubsequentLines() throws Exception {
        ResourceLimits limits = new ResourceLimits(5, 10_000L, 10, 256, 16);
        byte[] input = ("123456789012345\n"
                + "ok1\n"
                + "12345\rx\n"
                + "ok2\r\n"
                + "12345\r")
                .getBytes(StandardCharsets.UTF_8);

        BoundedLineReader reader = new BoundedLineReader(new ByteArrayInputStream(input), limits);

        LineInput line1 = reader.readNextLine().orElseThrow();
        assertThat(line1).isInstanceOf(LineInput.LineFailure.class);
        ResourceLimitException ex1 = (ResourceLimitException) ((LineInput.LineFailure) line1).failure();
        assertThat(ex1.errorCode()).isEqualTo(ErrorCode.MAX_LINE_LENGTH_EXCEEDED);
        assertThat(ex1.configuredLimit()).isEqualTo(5L);
        assertThat(ex1.observedValue()).isEqualTo(15L);

        assertThat(reader.readNextLine()).contains(new LineInput.TextLine(2L, "ok1"));

        LineInput line3 = reader.readNextLine().orElseThrow();
        assertThat(((LineInput.LineFailure) line3).failure().errorCode())
                .isEqualTo(ErrorCode.MAX_LINE_LENGTH_EXCEEDED);

        assertThat(reader.readNextLine()).contains(new LineInput.TextLine(4L, "ok2"));

        LineInput line5 = reader.readNextLine().orElseThrow();
        assertThat(((LineInput.LineFailure) line5).failure().errorCode())
                .isEqualTo(ErrorCode.MAX_LINE_LENGTH_EXCEEDED);

        assertThat(reader.readNextLine()).isEmpty();
    }

    @Test
    void enforcesMaxInputSizeBytesIncludingDuringOversizedLineDrain() throws Exception {
        ResourceLimits exactFit = new ResourceLimits(64, 10L, 10, 256, 16);
        BoundedLineReader exactReader = new BoundedLineReader(
                new ByteArrayInputStream("1234\n5678\n".getBytes(StandardCharsets.UTF_8)),
                exactFit
        );
        assertThat(exactReader.readNextLine()).contains(new LineInput.TextLine(1L, "1234"));
        assertThat(exactReader.readNextLine()).contains(new LineInput.TextLine(2L, "5678"));
        assertThat(exactReader.readNextLine()).isEmpty();

        ResourceLimits tightStream = new ResourceLimits(5, 10L, 10, 256, 16);
        BoundedLineReader overflowingDrainReader = new BoundedLineReader(
                new ByteArrayInputStream("12345678901234567890\n".getBytes(StandardCharsets.UTF_8)),
                tightStream
        );
        assertThatThrownBy(overflowingDrainReader::readNextLine)
                .isInstanceOf(ResourceLimitException.class)
                .satisfies(ex -> assertThat(((ResourceLimitException) ex).errorCode())
                        .isEqualTo(ErrorCode.MAX_INPUT_SIZE_EXCEEDED));
    }

    @Test
    void handlesZeroLengthReadsAndTinyChunksFromCustomInputStream() throws Exception {
        byte[] payload = "{\"a\":1}\n{\"b\":2}".getBytes(StandardCharsets.UTF_8);
        InputStream choppyStream = new InputStream() {
            int pos = 0;
            int zeroCount = 0;

            @Override
            public int read() {
                return pos < payload.length ? (payload[pos++] & 0xFF) : -1;
            }

            @Override
            public int read(byte[] b, int off, int len) throws IOException {
                if (pos >= payload.length) {
                    return -1;
                }
                if (zeroCount++ % 2 == 0) {
                    return 0;
                }
                b[off] = payload[pos++];
                return 1;
            }
        };

        BoundedLineReader reader = new BoundedLineReader(choppyStream, ResourceLimits.defaults());
        assertThat(reader.readNextLine()).contains(new LineInput.TextLine(1L, "{\"a\":1}"));
        assertThat(reader.readNextLine()).contains(new LineInput.TextLine(2L, "{\"b\":2}"));
        assertThat(reader.readNextLine()).isEmpty();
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
