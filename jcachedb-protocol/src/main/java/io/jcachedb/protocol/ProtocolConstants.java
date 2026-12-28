package io.jcachedb.protocol;

/**
 * RESP2 wire constants and defensive parser limits.
 */
public final class ProtocolConstants {

    public static final byte SIMPLE_STRING_PREFIX = '+';
    public static final byte ERROR_PREFIX = '-';
    public static final byte INTEGER_PREFIX = ':';
    public static final byte BULK_STRING_PREFIX = '$';
    public static final byte ARRAY_PREFIX = '*';

    public static final byte CR = '\r';
    public static final byte LF = '\n';
    public static final byte[] CRLF = new byte[]{CR, LF};

    /** Default maximum single bulk string payload size: 16 MB. */
    public static final int DEFAULT_MAX_BULK_STRING_BYTES = 16 * 1024 * 1024;
    /** Default maximum RESP2 array element count. */
    public static final int DEFAULT_MAX_ARRAY_LENGTH = 100_000;
    /** Default maximum line length for simple strings, errors, integers, and inline commands. */
    public static final int DEFAULT_MAX_LINE_BYTES = 64 * 1024;
    /** Default maximum nesting depth for RESP2 arrays. */
    public static final int DEFAULT_MAX_NESTING_DEPTH = 8;

    private ProtocolConstants() {
    }
}
