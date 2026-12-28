package io.jcachedb.protocol;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * Converts a decoded {@link RespValue} (RESP2 Array of Bulk Strings or inline command)
 * into a binary-safe {@link Request}.
 */
public final class CommandParser {

    private CommandParser() {
    }

    /**
     * Parses a decoded RESP2 frame into a {@link Request}.
     *
     * @param value decoded RESP2 frame
     * @return parsed command request
     */
    public static Request parse(RespValue value) {
        return switch (value) {
            case RespValue.Array array -> parseArray(array);
            case RespValue.SimpleString inline -> parseInline(inline.value());
            default -> throw new ProtocolException("Expected RESP2 Array or inline command, got: " + value.getClass().getSimpleName());
        };
    }

    private static Request parseArray(RespValue.Array array) {
        List<RespValue> elements = array.elements();
        if (elements.isEmpty()) {
            throw new ProtocolException("Empty RESP2 command array");
        }
        List<byte[]> parts = new ArrayList<>(elements.size());
        for (RespValue elem : elements) {
            if (!(elem instanceof RespValue.BulkString bulk)) {
                throw new ProtocolException("Command array elements must be bulk strings");
            }
            parts.add(bulk.bytes());
        }
        String commandName = new String(parts.getFirst(), StandardCharsets.UTF_8);
        return new Request(commandName, parts.subList(1, parts.size()));
    }

    private static Request parseInline(String line) {
        String trimmed = line.trim();
        if (trimmed.isEmpty()) {
            throw new ProtocolException("Empty inline command");
        }
        String[] tokens = trimmed.split("\\s+");
        List<byte[]> args = new ArrayList<>(tokens.length - 1);
        for (int i = 1; i < tokens.length; i++) {
            args.add(tokens[i].getBytes(StandardCharsets.UTF_8));
        }
        return new Request(tokens[0], args);
    }
}
