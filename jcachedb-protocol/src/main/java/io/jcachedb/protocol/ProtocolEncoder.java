package io.jcachedb.protocol;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;

/**
 * Encodes {@link RespValue} and {@link Response} instances into binary-safe RESP2 wire format.
 */
public final class ProtocolEncoder {

    private static final byte[] NULL_BULK = "$-1\r\n".getBytes(StandardCharsets.US_ASCII);
    private static final byte[] NULL_ARRAY = "*-1\r\n".getBytes(StandardCharsets.US_ASCII);

    /**
     * Encodes a {@link Response} into a RESP2 byte array.
     *
     * @param response response wrapper
     * @return encoded RESP2 bytes
     */
    public byte[] encode(Response response) {
        return encode(response.value());
    }

    /**
     * Encodes a {@link RespValue} into a RESP2 byte array.
     *
     * @param value value to encode
     * @return encoded RESP2 bytes
     */
    public byte[] encode(RespValue value) {
        ByteArrayOutputStream out = new ByteArrayOutputStream(64);
        try {
            write(value, out);
        } catch (IOException e) {
            throw new ProtocolException("Failed to encode RESP2 value", e);
        }
        return out.toByteArray();
    }

    /**
     * Writes a RESP2-encoded {@link RespValue} directly to the provided stream.
     *
     * @param value value to write
     * @param out   destination output stream
     * @throws IOException if writing to {@code out} fails
     */
    public void write(RespValue value, OutputStream out) throws IOException {
        if (value == null) {
            throw new ProtocolException("Cannot encode null RespValue");
        }
        switch (value) {
            case RespValue.SimpleString s -> {
                out.write(ProtocolConstants.SIMPLE_STRING_PREFIX);
                out.write(s.value().getBytes(StandardCharsets.UTF_8));
                out.write(ProtocolConstants.CRLF);
            }
            case RespValue.Error e -> {
                out.write(ProtocolConstants.ERROR_PREFIX);
                out.write(e.message().getBytes(StandardCharsets.UTF_8));
                out.write(ProtocolConstants.CRLF);
            }
            case RespValue.Integer i -> {
                out.write(ProtocolConstants.INTEGER_PREFIX);
                out.write(Long.toString(i.value()).getBytes(StandardCharsets.US_ASCII));
                out.write(ProtocolConstants.CRLF);
            }
            case RespValue.BulkString b -> {
                byte[] bytes = b.bytes();
                out.write(ProtocolConstants.BULK_STRING_PREFIX);
                out.write(Integer.toString(bytes.length).getBytes(StandardCharsets.US_ASCII));
                out.write(ProtocolConstants.CRLF);
                out.write(bytes);
                out.write(ProtocolConstants.CRLF);
            }
            case RespValue.NullBulkString ignored -> out.write(NULL_BULK);
            case RespValue.Array a -> {
                out.write(ProtocolConstants.ARRAY_PREFIX);
                out.write(Integer.toString(a.elements().size()).getBytes(StandardCharsets.US_ASCII));
                out.write(ProtocolConstants.CRLF);
                for (RespValue elem : a.elements()) {
                    write(elem, out);
                }
            }
            case RespValue.NullArray ignored -> out.write(NULL_ARRAY);
        }
    }
}
