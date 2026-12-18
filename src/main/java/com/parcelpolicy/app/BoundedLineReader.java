package com.parcelpolicy.app;

import com.parcelpolicy.config.ResourceLimits;
import com.parcelpolicy.errors.ErrorCode;
import com.parcelpolicy.errors.JsonParseException;
import com.parcelpolicy.errors.ResourceLimitException;
import com.parcelpolicy.errors.SourcePosition;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.CharBuffer;
import java.nio.charset.CharsetDecoder;
import java.nio.charset.CoderResult;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.Objects;
import java.util.Optional;

/**
 * Byte-bounded streaming UTF-8 line reader that enforces {@code maxLineLengthBytes} and
 * {@code maxInputSizeBytes} before allocating full line strings.
 *
 * <p>Uses {@link CodingErrorAction#REPORT} to reject invalid UTF-8 sequences as recoverable per-line
 * {@link JsonParseException}s, and drains oversized lines to the next newline so subsequent lines
 * remain strictly isolated.
 */
public final class BoundedLineReader {

    private static final int READ_BUFFER_SIZE = 8192;
    private static final int INITIAL_LINE_CAPACITY = 1024;

    private final InputStream inputStream;
    private final ResourceLimits limits;
    private final CharsetDecoder utf8Decoder;
    private final byte[] chunkBuffer = new byte[READ_BUFFER_SIZE];
    private final ExposedByteArrayOutputStream lineBuffer;

    private int chunkPos;
    private int chunkLimit;
    private long totalBytesRead;
    private long nextLineNumber = 1L;
    private boolean eofReached;

    public BoundedLineReader(InputStream inputStream, ResourceLimits limits) {
        this.inputStream = Objects.requireNonNull(inputStream, "inputStream must not be null");
        this.limits = Objects.requireNonNull(limits, "limits must not be null");
        this.utf8Decoder = StandardCharsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT);
        this.lineBuffer = new ExposedByteArrayOutputStream(
                Math.min(INITIAL_LINE_CAPACITY, limits.maxLineLengthBytes()));
    }

    /**
     * Reads the next line from the stream, or returns empty at EOF.
     *
     * @throws ResourceLimitException when total stream bytes exceed {@code maxInputSizeBytes}
     * @throws IOException            when the underlying {@link InputStream} fails
     */
    public Optional<LineInput> readNextLine() throws ResourceLimitException, IOException {
        if (eofReached) {
            return Optional.empty();
        }

        long currentLineNumber = nextLineNumber;
        lineBuffer.reset();
        boolean sawAnyByte = false;
        int lastByte = -1;
        int maxLineBytes = limits.maxLineLengthBytes();

        while (true) {
            int b = readNextByteBounded();
            if (b == -1) {
                eofReached = true;
                if (!sawAnyByte) {
                    return Optional.empty();
                }
                nextLineNumber++;
                if (lineBuffer.size() > maxLineBytes) {
                    return Optional.of(new LineInput.LineFailure(
                            currentLineNumber,
                            new ResourceLimitException(
                                    ErrorCode.MAX_LINE_LENGTH_EXCEEDED,
                                    "Input line exceeded configured maximum byte limit",
                                    "maxLineLengthBytes",
                                    maxLineBytes,
                                    lineBuffer.size()
                            )
                    ));
                }
                return Optional.of(decodeLine(currentLineNumber));
            }

            sawAnyByte = true;
            if (b == '\n') {
                if (lastByte == '\r' && lineBuffer.size() > 0) {
                    lineBuffer.dropLastByte();
                }
                nextLineNumber++;
                return Optional.of(decodeLine(currentLineNumber));
            }

            int currentSize = lineBuffer.size();
            if (currentSize < maxLineBytes) {
                lineBuffer.write(b);
                lastByte = b;
            } else if (currentSize == maxLineBytes && b == '\r') {
                // Allow a provisional CR byte at the boundary only if LF immediately follows.
                lineBuffer.write(b);
                lastByte = b;
            } else {
                long observedLineBytes = drainUntilNewlineOrEof((long) currentSize + 1L);
                nextLineNumber++;
                return Optional.of(new LineInput.LineFailure(
                        currentLineNumber,
                        new ResourceLimitException(
                                ErrorCode.MAX_LINE_LENGTH_EXCEEDED,
                                "Input line exceeded configured maximum byte limit",
                                "maxLineLengthBytes",
                                maxLineBytes,
                                observedLineBytes
                        )
                ));
            }
        }
    }

    private LineInput decodeLine(long lineNumber) {
        int byteLen = lineBuffer.size();
        if (byteLen == 0) {
            return new LineInput.TextLine(lineNumber, "");
        }

        utf8Decoder.reset();
        ByteBuffer in = ByteBuffer.wrap(lineBuffer.rawBuffer(), 0, byteLen);
        CharBuffer out = CharBuffer.allocate(byteLen);

        CoderResult decodeResult = utf8Decoder.decode(in, out, true);
        if (decodeResult.isError()) {
            return new LineInput.LineFailure(
                    lineNumber,
                    new JsonParseException(
                            ErrorCode.INVALID_UTF8,
                            "Input line contains malformed UTF-8 byte sequence",
                            SourcePosition.of(lineNumber, out.position() + 1, out.position())
                    )
            );
        }
        CoderResult flushResult = utf8Decoder.flush(out);
        if (flushResult.isError()) {
            return new LineInput.LineFailure(
                    lineNumber,
                    new JsonParseException(
                            ErrorCode.INVALID_UTF8,
                            "Input line ends with incomplete UTF-8 byte sequence",
                            SourcePosition.of(lineNumber, out.position() + 1, out.position())
                    )
            );
        }
        if (decodeResult.isOverflow() || flushResult.isOverflow()) {
            throw new IllegalStateException("Unexpected CharBuffer overflow during UTF-8 decode");
        }

        out.flip();
        return new LineInput.TextLine(lineNumber, out.toString());
    }

    private long drainUntilNewlineOrEof(long initialObservedBytes)
            throws ResourceLimitException, IOException {
        long observed = initialObservedBytes;
        while (true) {
            int b = readNextByteBounded();
            if (b == -1) {
                eofReached = true;
                return observed;
            }
            if (b == '\n') {
                return observed;
            }
            if (observed < Long.MAX_VALUE) {
                observed++;
            }
        }
    }

    private int readNextByteBounded() throws ResourceLimitException, IOException {
        if (chunkPos >= chunkLimit) {
            int maxToRead = chunkBuffer.length;
            if (limits.hasInputSizeLimit()) {
                long remainingAllowed = limits.maxInputSizeBytes() - totalBytesRead;
                if (remainingAllowed < 0L) {
                    throw inputSizeExceeded();
                }
                // Read at most remainingAllowed + 1 bytes so we detect overflow without over-reading.
                maxToRead = (int) Math.min(chunkBuffer.length, remainingAllowed + 1L);
            }

            int read;
            do {
                read = inputStream.read(chunkBuffer, 0, maxToRead);
            } while (read == 0);
            if (read == -1) {
                return -1;
            }
            chunkPos = 0;
            chunkLimit = read;
        }

        totalBytesRead++;
        if (limits.hasInputSizeLimit() && totalBytesRead > limits.maxInputSizeBytes()) {
            throw inputSizeExceeded();
        }
        return chunkBuffer[chunkPos++] & 0xFF;
    }

    private ResourceLimitException inputSizeExceeded() {
        return new ResourceLimitException(
                ErrorCode.MAX_INPUT_SIZE_EXCEEDED,
                "Input stream exceeded configured maximum byte limit",
                "maxInputSizeBytes",
                limits.maxInputSizeBytes(),
                totalBytesRead
        );
    }

    /**
     * Subclass exposing internal backing array and O(1) trailing-CR trim without extra array copies.
     */
    private static final class ExposedByteArrayOutputStream extends ByteArrayOutputStream {
        ExposedByteArrayOutputStream(int initialSize) {
            super(initialSize);
        }

        byte[] rawBuffer() {
            return buf;
        }

        void dropLastByte() {
            if (count > 0) {
                count--;
            }
        }
    }
}
