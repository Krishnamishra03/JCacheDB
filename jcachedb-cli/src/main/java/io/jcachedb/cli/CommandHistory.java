package io.jcachedb.cli;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * In-memory command history that refuses to store sensitive {@code AUTH} commands.
 */
public final class CommandHistory {

    private final int maxEntries;
    private final List<String> entries = new ArrayList<>();

    public CommandHistory(int maxEntries) {
        this.maxEntries = maxEntries;
    }

    /**
     * Records a command unless it is blank or starts with {@code AUTH}.
     *
     * @param command raw command line
     */
    public void record(String command) {
        if (command == null || command.isBlank()) {
            return;
        }
        String trimmed = command.trim();
        if (trimmed.toUpperCase(Locale.ROOT).startsWith("AUTH")) {
            return;
        }
        if (entries.size() >= maxEntries) {
            entries.removeFirst();
        }
        entries.add(trimmed);
    }

    public List<String> getEntries() {
        return Collections.unmodifiableList(entries);
    }
}
