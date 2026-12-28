package io.jcachedb.server.command;

import io.jcachedb.core.exception.InvalidArgumentException;

import java.util.List;

/**
 * Validates command argument counts and numeric operands consistently.
 */
public final class CommandValidator {

    private CommandValidator() {
    }

    /**
     * Verifies that {@code args.size()} falls within the command's declared arity bounds.
     *
     * @param command command definition
     * @param args    command arguments excluding the command name
     * @throws InvalidArgumentException if argument count is invalid
     */
    public static void validateArity(Command command, List<String> args) {
        int count = args.size();
        if (count < command.minArgs() || (command.maxArgs() >= 0 && count > command.maxArgs())) {
            throw new InvalidArgumentException(
                    "wrong number of arguments for '" + command.name() + "' command (usage: " + command.usage() + ")"
            );
        }
    }

    /**
     * Parses a base-10 64-bit signed integer or throws a clear {@link InvalidArgumentException}.
     *
     * @param token string representation of the integer
     * @return parsed {@code long}
     */
    public static long parseLong(String token) {
        try {
            return Long.parseLong(token);
        } catch (NumberFormatException e) {
            throw new InvalidArgumentException("value is not an integer or out of range");
        }
    }
}
