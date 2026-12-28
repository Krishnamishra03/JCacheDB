package io.jcachedb.protocol;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;

/**
 * Sealed algebraic representation of all seven RESP2 data types.
 */
public sealed interface RespValue permits
        RespValue.SimpleString,
        RespValue.Error,
        RespValue.Integer,
        RespValue.BulkString,
        RespValue.NullBulkString,
        RespValue.Array,
        RespValue.NullArray {

    /** RESP2 Simple String ({@code +OK\r\n}). */
    record SimpleString(String value) implements RespValue {
        public SimpleString {
            if (value == null) {
                throw new ProtocolException("SimpleString value must not be null");
            }
            if (value.indexOf('\r') >= 0 || value.indexOf('\n') >= 0) {
                throw new ProtocolException("SimpleString must not contain CR or LF");
            }
        }
    }

    /** RESP2 Error ({@code -ERR message\r\n}). */
    record Error(String message) implements RespValue {
        public Error {
            if (message == null) {
                throw new ProtocolException("Error message must not be null");
            }
            if (message.indexOf('\r') >= 0 || message.indexOf('\n') >= 0) {
                throw new ProtocolException("Error message must not contain CR or LF");
            }
        }
    }

    /** RESP2 Integer ({@code :42\r\n}). */
    record Integer(long value) implements RespValue {
    }

    /** RESP2 binary-safe Bulk String ({@code $5\r\nhello\r\n}). */
    record BulkString(byte[] bytes) implements RespValue {
        public BulkString {
            if (bytes == null) {
                throw new ProtocolException("BulkString bytes must not be null; use NullBulkString");
            }
            bytes = Arrays.copyOf(bytes, bytes.length);
        }

        @Override
        public byte[] bytes() {
            return Arrays.copyOf(bytes, bytes.length);
        }

        public String asUtf8() {
            return new String(bytes, StandardCharsets.UTF_8);
        }

        @Override
        public boolean equals(Object o) {
            return o instanceof BulkString other && Arrays.equals(this.bytes, other.bytes);
        }

        @Override
        public int hashCode() {
            return Arrays.hashCode(bytes);
        }

        @Override
        public String toString() {
            return "BulkString[" + asUtf8() + "]";
        }
    }

    /** RESP2 Null Bulk String ({@code $-1\r\n}). */
    record NullBulkString() implements RespValue {
        public static final NullBulkString INSTANCE = new NullBulkString();
    }

    /** RESP2 Array ({@code *2\r\n$3\r\nGET\r\n$3\r\nkey\r\n}). */
    record Array(List<RespValue> elements) implements RespValue {
        public Array {
            if (elements == null) {
                throw new ProtocolException("Array elements must not be null; use NullArray");
            }
            elements = List.copyOf(elements);
        }
    }

    /** RESP2 Null Array ({@code *-1\r\n}). */
    record NullArray() implements RespValue {
        public static final NullArray INSTANCE = new NullArray();
    }
}
