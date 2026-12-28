package io.jcachedb.protocol;

import java.io.ByteArrayOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * Streaming binary-safe RESP2 decoder with defensive limits and inline command fallback.
 *
 * <p>Handles partial/fragmented TCP reads cleanly by reading exact byte lengths from
 * the underlying {@link InputStream}.
 */
public final class ProtocolDecoder {

    private final int maxBulkStringBytes;
    private final int maxArrayLength;
    private final int maxLineBytes;
    private final int maxNestingDepth;

    /**
     * Creates a decoder using default safety limits from {@link ProtocolConstants}.
     */
    public ProtocolDecoder() {
        this(
                ProtocolConstants.DEFAULT_MAX_BULK_STRING_BYTES,
                ProtocolConstants.DEFAULT_MAX_ARRAY_LENGTH,
                ProtocolConstants.DEFAULT_MAX_LINE_BYTES,
                ProtocolConstants.DEFAULT_MAX_NESTING_DEPTH
        );
    }

    /**
     * Creates a decoder with custom defensive limits.
     *
     * @param maxBulkStringBytes maximum allowed bulk string payload size
     * @param maxArrayLength     maximum allowed array element count
     * @param maxLineBytes       maximum allowed header/inline line length
     * @param maxNestingDepth    maximum allowed array nesting depth
     */
    public ProtocolDecoder(int maxBulkStringBytes, int maxArrayLength, int maxLineBytes, int maxNestingDepth) {
        this.maxBulkStringBytes = maxBulkStringBytes;
        this.maxArrayLength = maxArrayLength;
        this.maxLineBytes = maxLineBytes;
        this.maxNestingDepth = maxNestingDepth;
    }

    /**
     * Reads and decodes the next RESP2 value from {@code in}.
     *
     * @param in stream to read from
     * @return decoded {@link RespValue}, or {@code null} on clean EOF before any byte of a frame
     * @throws IOException       if an underlying I/O error occurs
     * @throws ProtocolException if the frame is malformed or exceeds configured limits
     */
    public RespValue decode(InputStream in) throws IOException {
        return decode(in, 0);
    }

    private RespValue decode(InputStream in, int depth) throws IOException {
        int prefix = in.read();
        if (prefix == -1) {
            return null;
        }
        return switch ((byte) prefix) {
            case ProtocolConstants.SIMPLE_STRING_PREFIX -> new RespValue.SimpleString(readLine(in));
            case ProtocolConstants.ERROR_PREFIX -> new RespValue.Error(readLine(in));
            case ProtocolConstants.INTEGER_PREFIX -> new RespValue.Integer(parseLong(readLine(in)));
            case ProtocolConstants.BULK_STRING_PREFIX -> decodeBulkString(in);
            case ProtocolConstants.ARRAY_PREFIX -> decodeArray(in, depth);
            default -> {
                if (depth > 0) {
                    throw new ProtocolException("Unknown RESP2 type prefix: " + (char) prefix);
                }
                // Human-readable inline command fallback (e.g. "PING\r\n" or "SET a 1\n")
                String rest = readInlineRest(in, (byte) prefix);
                yield new RespValue.SimpleString(rest);
            }
        };
    }

    private RespValue decodeBulkString(InputStream in) throws IOException {
        String lenLine = readLine(in);
        int length = parseInt(lenLine);
        if (length == -1) {
            return RespValue.NullBulkString.INSTANCE;
        }
        if (length < 0) {
            throw new ProtocolException("Invalid bulk string length: " + length);
        }
        if (length > maxBulkStringBytes) {
            throw new ProtocolException("Bulk string length " + length + " exceeds limit " + maxBulkStringBytes);
        }

        byte[] payload = readExactBytes(in, length);
        int cr = in.read();
        int lf = in.read();
        if (cr != ProtocolConstants.CR || lf != ProtocolConstants.LF) {
            throw new ProtocolException("Bulk string missing trailing CRLF");
        }
        return new RespValue.BulkString(payload);
    }

    private RespValue decodeArray(InputStream in, int depth) throws IOException {
        if (depth >= maxNestingDepth) {
            throw new ProtocolException("RESP2 array nesting depth exceeds limit " + maxNestingDepth);
        }
        String countLine = readLine(in);
        int count = parseInt(countLine);
        if (count == -1) {
            return RespValue.NullArray.INSTANCE;
        }
        if (count < 0) {
            throw new ProtocolException("Invalid array length: " + count);
        }
        if (count > maxArrayLength) {
            throw new ProtocolException("Array length " + count + " exceeds limit " + maxArrayLength);
        }

        List<RespValue> elements = new ArrayList<>(Math.min(count, 64));
        for (int i = 0; i < count; i++) {
            RespValue element = decode(in, depth + 1);
            if (element == null) {
                throw new ProtocolException("Unexpected EOF while reading RESP2 array element " + i);
            }
            elements.add(element);
        }
        return new RespValue.Array(elements);
    }

    private String readLine(InputStream in) throws IOException {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream(32);
        while (true) {
            int b = in.read();
            if (b == -1) {
                throw new EOFException("Unexpected EOF while reading RESP2 line");
            }
            if (b == ProtocolConstants.CR) {
                int lf = in.read();
                if (lf != ProtocolConstants.LF) {
                    throw new ProtocolException("Expected LF after CR in RESP2 line");
                }
                return buffer.toString(StandardCharsets.UTF_8);
            }
            if (b == ProtocolConstants.LF) {
                throw new ProtocolException("Unexpected bare LF in RESP2 line");
            }
            if (buffer.size() >= maxLineBytes) {
                throw new ProtocolException("RESP2 line exceeds limit " + maxLineBytes + " bytes");
            }
            buffer.write(b);
        }
    }

    private String readInlineRest(InputStream in, byte firstByte) throws IOException {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream(64);
        buffer.write(firstByte);
        while (true) {
            int b = in.read();
            if (b == -1 || b == ProtocolConstants.LF) {
                break;
            }
            if (b == ProtocolConstants.CR) {
                continue;
            }
            if (buffer.size() >= maxLineBytes) {
                throw new ProtocolException("Inline command exceeds limit " + maxLineBytes + " bytes");
            }
            buffer.write(b);
        }
        return buffer.toString(StandardCharsets.UTF_8);
    }

    private static byte[] readExactBytes(InputStream in, int length) throws IOException {
        byte[] data = new byte[length];
        int offset = 0;
        while (offset < length) {
            int read = in.read(data, offset, length - offset);
            if (read == -1) {
                throw new EOFException("Unexpected EOF while reading " + length + " bulk string bytes");
            }
            offset += read;
        }
        return data;
    }

    private static int parseInt(String text) {
        try {
            return Integer.parseInt(text);
        } catch (NumberFormatException e) {
            throw new ProtocolException("Invalid integer length: '" + text + "'", e);
        }
    }

    private static long parseLong(String text) {
        try {
            return Long.parseLong(text);
        } catch (NumberFormatException e) {
            throw new ProtocolException("Invalid integer value: '" + text + "'", e);
        }
    }
}
