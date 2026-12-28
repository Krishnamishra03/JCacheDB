package io.jcachedb.server.command;

import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.Locale;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Thread-safe case-insensitive registry mapping command names to {@link Command} handlers.
 */
public final class CommandRegistry {

    private final ConcurrentHashMap<String, Command> commands = new ConcurrentHashMap<>();

    /**
     * Registers a command under its uppercase canonical name.
     *
     * @param command command implementation to register
     */
    public void register(Command command) {
        commands.put(command.name().toUpperCase(Locale.ROOT), command);
    }

    /**
     * Looks up a command by name (case-insensitive).
     *
     * @param name command name
     * @return matching command, or empty if unsupported
     */
    public Optional<Command> find(String name) {
        if (name == null || name.isBlank()) {
            return Optional.empty();
        }
        return Optional.ofNullable(commands.get(name.toUpperCase(Locale.ROOT)));
    }

    /**
     * Returns all registered commands sorted alphabetically by name.
     *
     * @return sorted unmodifiable command list
     */
    public Collection<Command> listAll() {
        return Collections.unmodifiableList(
                commands.values().stream()
                        .sorted(Comparator.comparing(Command::name))
                        .toList()
        );
    }
}
