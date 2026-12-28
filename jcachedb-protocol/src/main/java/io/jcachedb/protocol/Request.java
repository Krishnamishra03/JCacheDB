package io.jcachedb.protocol;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * Parsed, binary-safe client command request.
 */
public final class Request {

    private final String commandName;
    private final List<byte[]> args;

    public Request(String commandName, List<byte[]> args) {
        if (commandName == null || commandName.isBlank()) {
            throw new ProtocolException("Command name must not be null or blank");
        }
        this.commandName = commandName.toUpperCase(Locale.ROOT);
        this.args = args.stream().map(b -> Arrays.copyOf(b, b.length)).toList();
    }

    public String getCommandName() {
        return commandName;
    }

    /**
     * Returns defensive copies of binary-safe argument byte arrays.
     *
     * @return list of argument byte arrays
     */
    public List<byte[]> getArgs() {
        return args.stream().map(b -> Arrays.copyOf(b, b.length)).toList();
    }

    /**
     * Returns arguments decoded as UTF-8 strings.
     *
     * @return string argument list
     */
    public List<String> getArgsAsStrings() {
        return args.stream().map(b -> new String(b, StandardCharsets.UTF_8)).toList();
    }
}
