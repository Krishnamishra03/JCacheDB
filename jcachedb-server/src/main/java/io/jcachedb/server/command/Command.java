package io.jcachedb.server.command;

import java.util.List;

/**
 * Contract for a single executable JCacheDB command (Command Pattern).
 */
public interface Command {

    /**
     * Uppercase canonical command name (e.g. {@code SET}, {@code GET}).
     *
     * @return command name
     */
    String name();

    /**
     * Minimum number of arguments required (excluding the command name itself).
     *
     * @return minimum arity
     */
    int minArgs();

    /**
     * Maximum number of arguments allowed (excluding the command name),
     * or {@code -1} for variadic commands.
     *
     * @return maximum arity or {@code -1}
     */
    int maxArgs();

    /**
     * Short usage syntax for help and error messages.
     *
     * @return usage string
     */
    String usage();

    /**
     * One-line description of what this command does.
     *
     * @return description text
     */
    String description();

    /**
     * Executes the command against the given context.
     *
     * @param args    validated command arguments (excluding command name)
     * @param context execution context
     * @return typed command result
     */
    CommandResult execute(List<String> args, CommandContext context);
}
