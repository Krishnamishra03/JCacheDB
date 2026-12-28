package io.jcachedb.server.command;

import io.jcachedb.core.exception.StorageException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * Tokenizes command lines, looks up handlers in {@link CommandRegistry}, validates arity,
 * and executes commands safely without a giant switch-case block.
 */
public final class CommandExecutor {

    private static final Logger log = LoggerFactory.getLogger(CommandExecutor.class);

    private final CommandRegistry registry;
    private final CommandContext context;

    /**
     * Creates a new command executor.
     *
     * @param registry command lookup registry
     * @param context  shared execution context
     */
    public CommandExecutor(CommandRegistry registry, CommandContext context) {
        this.registry = registry;
        this.context = context;
    }

    /**
     * Execution envelope pairing the normalized command name with its result.
     *
     * @param commandName uppercase command name (empty on blank input)
     * @param result      execution result
     */
    public record ExecutionOutcome(String commandName, CommandResult result) {
    }

    /**
     * Tokenizes and executes a raw line command (supporting double-quoted arguments).
     *
     * @param rawLine raw command line without trailing CR/LF
     * @return execution outcome
     */
    public ExecutionOutcome executeLine(String rawLine) {
        List<String> tokens;
        try {
            tokens = tokenize(rawLine);
        } catch (IllegalArgumentException e) {
            return new ExecutionOutcome("", CommandResult.error(e.getMessage()));
        }
        if (tokens.isEmpty()) {
            return new ExecutionOutcome("", CommandResult.error("empty command"));
        }
        String commandName = tokens.getFirst().toUpperCase(Locale.ROOT);
        List<String> args = tokens.subList(1, tokens.size());
        return executeTokens(commandName, args);
    }

    /**
     * Executes a pre-tokenized command name and argument list (used by binary RESP2 protocol).
     *
     * @param commandName command name
     * @param args        command arguments excluding command name
     * @return execution outcome
     */
    public ExecutionOutcome executeTokens(String commandName, List<String> args) {
        String normalized = commandName == null ? "" : commandName.toUpperCase(Locale.ROOT);
        Optional<Command> found = registry.find(normalized);
        if (found.isEmpty()) {
            return new ExecutionOutcome(normalized, CommandResult.error("unknown command '" + normalized + "'"));
        }

        Command command = found.get();
        try {
            CommandValidator.validateArity(command, args);
            CommandResult result = command.execute(args, context);
            return new ExecutionOutcome(command.name(), result);
        } catch (StorageException e) {
            return new ExecutionOutcome(command.name(), CommandResult.error(e.getMessage()));
        } catch (RuntimeException e) {
            log.error("Unexpected error executing command '{}'", command.name(), e);
            return new ExecutionOutcome(command.name(), CommandResult.error("internal server error"));
        }
    }

    /**
     * Splits a command line into tokens, supporting double-quoted strings and backslash escapes.
     *
     * @param rawLine input command line
     * @return parsed token list
     */
    public static List<String> tokenize(String rawLine) {
        List<String> tokens = new ArrayList<>();
        if (rawLine == null || rawLine.isBlank()) {
            return tokens;
        }

        StringBuilder current = new StringBuilder();
        boolean inQuotes = false;
        boolean tokenStarted = false;

        for (int i = 0; i < rawLine.length(); i++) {
            char c = rawLine.charAt(i);
            if (inQuotes) {
                if (c == '\\' && i + 1 < rawLine.length()) {
                    current.append(rawLine.charAt(++i));
                } else if (c == '"') {
                    inQuotes = false;
                } else {
                    current.append(c);
                }
            } else if (Character.isWhitespace(c)) {
                if (tokenStarted) {
                    tokens.add(current.toString());
                    current.setLength(0);
                    tokenStarted = false;
                }
            } else if (c == '"') {
                inQuotes = true;
                tokenStarted = true;
            } else {
                current.append(c);
                tokenStarted = true;
            }
        }

        if (inQuotes) {
            throw new IllegalArgumentException("unbalanced quotes in command");
        }
        if (tokenStarted) {
            tokens.add(current.toString());
        }
        return tokens;
    }

    public CommandRegistry getRegistry() {
        return registry;
    }
}
