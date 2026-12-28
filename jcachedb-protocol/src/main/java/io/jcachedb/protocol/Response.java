package io.jcachedb.protocol;

import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * Convenience factory wrapping a {@link RespValue} as a server response.
 */
public record Response(RespValue value) {

    public static Response ok() {
        return simpleString("OK");
    }

    public static Response simpleString(String s) {
        return new Response(new RespValue.SimpleString(s));
    }

    public static Response error(String message) {
        return new Response(new RespValue.Error(message));
    }

    public static Response integer(long v) {
        return new Response(new RespValue.Integer(v));
    }

    public static Response bulkString(byte[] bytes) {
        return new Response(bytes == null ? RespValue.NullBulkString.INSTANCE : new RespValue.BulkString(bytes));
    }

    public static Response bulkString(String s) {
        return s == null ? nullBulkString() : bulkString(s.getBytes(StandardCharsets.UTF_8));
    }

    public static Response nullBulkString() {
        return new Response(RespValue.NullBulkString.INSTANCE);
    }

    public static Response array(List<RespValue> elements) {
        return new Response(new RespValue.Array(elements));
    }

    public static Response nullArray() {
        return new Response(RespValue.NullArray.INSTANCE);
    }
}
